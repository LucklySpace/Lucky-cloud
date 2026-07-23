package com.xy.lucky.message.partition;

import com.xy.lucky.core.shard.PartitionAssignor;
import com.xy.lucky.core.shard.SessionPartitionResolver;
import com.xy.lucky.message.config.MessageRabbitConstants;
import com.xy.lucky.message.listener.ClientUpstreamMessageListener;
import com.xy.lucky.message.sequence.SessionSequenceAllocator;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 上行分区归属协调器：让每个上行分区队列在集群内被<b>恰好一个</b> im-message 实例消费（会话亲和），
 * 支撑序号本地化等有状态处理，并提供 rebalance（扩缩容）与故障转移。
 *
 * <h3>协调基座（无新基础设施）</h3>
 * <ol>
 *   <li><b>Nacos 成员发现</b>（{@link PartitionMembership}）——谁存活。</li>
 *   <li><b>HRW 确定性分配</b>（{@link PartitionAssignor}）——各实例从相同成员视图<b>本地</b>算出一致、互斥、
 *       全覆盖的归属，无需中心协调；成员增减只迁移约 1/M 分区（最小扰动）。</li>
 *   <li><b>Redisson 租约 fencing</b>——真正开始消费前必须抢到分区锁（看门狗自动续租），
 *       兜住「成员视图短暂不一致导致两实例都算自己拥有 p」的双主窗口；实例宕机后锁到期，他人接管（故障转移）。</li>
 * </ol>
 *
 * <h3>并发模型</h3>
 * reconcile 固定在<b>单线程</b>调度器上跑——归属计算、加锁、启停容器全部串行，无内部竞态；
 * Redisson {@link RLock} 的持有者是该单线程，{@code unlock} 与 {@code tryLock} 同线程，语义自洽。
 *
 * <p>仅在 {@code lucky.im.message.partition.affinity-enabled=true} 时装配（默认关=里程碑④竞争消费，零风险）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${lucky.im.mq.type:kafka}' == 'rabbitmq' && '${lucky.im.message.partition.affinity-enabled:false}' == 'true'")
public class UpstreamPartitionCoordinator {

    private final ConnectionFactory connectionFactory;
    private final RedissonClient redissonClient;
    private final PartitionMembership membership;
    private final ClientUpstreamMessageListener upstreamListener;
    private final SessionSequenceAllocator sequenceAllocator;

    @Value("${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    @Value("${lucky.im.message.upstream.partition-count:64}")
    private int partitionCount;

    @Value("${lucky.im.message.partition.reconcile-interval-ms:5000}")
    private long reconcileIntervalMs;

    @Value("${lucky.im.message.partition.consumer-concurrency:1}")
    private int consumerConcurrency;

    @Value("${lucky.im.message.partition.prefetch:64}")
    private int prefetch;

    @Value("${lucky.im.message.partition.lease-prefix:im:msg:upstream-partition:}")
    private String leasePrefix;

    /** 当前本实例已启动消费的分区容器（reconcile 单线程读写为主，暴露给关闭钩子故用并发容器）。 */
    private final ConcurrentMap<Integer, SimpleMessageListenerContainer> containers = new ConcurrentHashMap<>();
    /** 当前本实例持有的分区租约锁。 */
    private final ConcurrentMap<Integer, RLock> leases = new ConcurrentHashMap<>();

    private ScheduledExecutorService scheduler;

    @PostConstruct
    void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor(namedDaemon("upstream-partition-coordinator"));
        long delay = Math.max(1000L, reconcileIntervalMs);
        // 首次延迟一个周期，等注册中心/AMQP 连接就绪；之后固定间隔对账（幂等收敛）
        scheduler.scheduleWithFixedDelay(this::reconcileSafely, delay, delay, TimeUnit.MILLISECONDS);
        log.info("上行分区亲和已启用: partitionCount={}, reconcileIntervalMs={}", partitionCount, reconcileIntervalMs);
    }

    @PreDestroy
    void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        // 优雅下线：停消费 + 释放全部租约，让分区尽快被其它实例接管（forceUnlock 不受持有线程限制）
        for (Integer p : new ArrayList<>(containers.keySet())) {
            release(p, true);
        }
        log.info("上行分区协调器已停止，释放全部分区归属");
    }

    private void reconcileSafely() {
        try {
            reconcile();
        } catch (Exception e) {
            // 单次对账失败不影响下轮；已持有的容器/租约保持，避免抖动
            log.warn("分区对账失败，保留现有归属，下轮重试: {}", e.getMessage());
        }
    }

    /** 一轮对账：按当前成员视图算出应拥有的分区，认领新增、释放不再归属的。 */
    private void reconcile() {
        int n = Math.max(1, partitionCount);
        String self = membership.selfId();
        List<String> members = membership.members();
        SortedSet<Integer> desired = PartitionAssignor.assign(n, self, members);

        // 认领新增归属（需抢到租约）
        for (Integer p : desired) {
            if (!containers.containsKey(p)) {
                tryOwn(p);
            }
        }
        // 释放不再归属的分区
        for (Integer p : new ArrayList<>(containers.keySet())) {
            if (!desired.contains(p)) {
                release(p, false);
            }
        }
        if (log.isDebugEnabled()) {
            log.debug("分区对账完成: self={}, members={}, desired={}, owned={}", self, members.size(), desired, containers.keySet());
        }
    }

    private void tryOwn(int partition) {
        RLock lock = redissonClient.getLock(leasePrefix + partition);
        boolean acquired = false;
        try {
            // waitTime=0 非阻塞；leaseTime=-1 启用看门狗自动续租（实例存活即持有，宕机后约 watchdog 超时到期）
            acquired = lock.tryLock(0, -1, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            // 归属计算认为该是我，但租约在他人手上——视图短暂不一致，下轮再试
            log.debug("分区 {} 租约暂被他人持有，等待下轮对账", partition);
            return;
        }
        try {
            SimpleMessageListenerContainer container = buildContainer(partition);
            container.start();
            containers.put(partition, container);
            leases.put(partition, lock);
            log.info("获得分区 {} 归属并开始独占消费", partition);
        } catch (Exception e) {
            log.error("启动分区 {} 消费失败，释放租约", partition, e);
            safeUnlock(lock, false);
        }
    }

    /**
     * 释放一个分区的归属：停消费 → 作废发号段 → 放租约。三步的<b>顺序是语义的一部分</b>。
     *
     * <p>作废发号段必须在 {@code shutdown()} 之后：{@link SessionSequenceAllocator} 的缓存段只在
     * 「本实例持续拥有该会话」期间有效，归属交出后接管实例会预留更高的块；本实例若在归属回来时复用旧段，
     * 会发出比已发出的更小的序号——序号倒退是不可恢复的永久乱序（客户端游标已越过，补拉也拿不回）。
     * {@code shutdown()} 已等待在途消息处理完毕，其后不会再有 handler 回填旧段；即便极端超时下有残留回填，
     * 它也只会重新预留<b>更高</b>的块，最坏产生空洞而不会倒退。</p>
     */
    private void release(int partition, boolean force) {
        SimpleMessageListenerContainer container = containers.remove(partition);
        if (container != null) {
            try {
                container.shutdown();
            } catch (Exception e) {
                log.warn("停止分区 {} 消费容器异常: {}", partition, e.getMessage());
            }
        }
        sequenceAllocator.evictAll();
        RLock lock = leases.remove(partition);
        if (lock != null) {
            safeUnlock(lock, force);
        }
        log.info("释放分区 {} 归属", partition);
    }

    private void safeUnlock(RLock lock, boolean force) {
        try {
            if (force) {
                // 关闭路径可能不在持锁线程，强制释放让接管更快
                lock.forceUnlock();
            } else if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            log.warn("释放分区租约异常: {}", e.getMessage());
        }
    }

    private SimpleMessageListenerContainer buildContainer(int partition) {
        SimpleMessageListenerContainer container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(SessionPartitionResolver.partitionedName(upstreamQueueName, partition));
        container.setConcurrentConsumers(Math.max(1, consumerConcurrency));
        container.setPrefetchCount(Math.max(1, prefetch));
        // 与现有 @RabbitListener 一致：处理失败不 requeue（避免毒消息打转），可靠性交 outbox/SEND_FAILED 回推
        container.setDefaultRequeueRejected(false);
        container.setMessageListener(message ->
                upstreamListener.handle(new String(message.getBody(), StandardCharsets.UTF_8)));
        return container;
    }

    private static ThreadFactory namedDaemon(String name) {
        AtomicInteger seq = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, name + "-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
