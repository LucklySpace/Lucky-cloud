package com.xy.lucky.message.message;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.repository.MessageDataRepository;
import com.xy.lucky.domain.support.ImChatViewSupport;
import com.xy.lucky.domain.support.SessionMessageHead;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 会话视图合并刷写器：把短窗口内同一 (sessionId, ownerId) 的 N 次「未读 +1 / 摘要更新」
 * 合并为一次 delta 刷写 RPC，防止高吞吐下视图写放大（每条消息 2×N 次 update）拖垮 DB。
 *
 * <p>合并语义（与逐条执行的最终结果一致）：
 * <ul>
 *   <li>接收方：未读增量累加；摘要取 sequence 最大的一条；</li>
 *   <li>发送方视图（自己发消息）出现时：该 owner 未读清零、读游标推进；之后收到的消息从零重新累加；</li>
 *   <li>刷写用 {@code incrementChatViewBy}，视图不存在则走与单条路径相同的「创建 → 并发回退自增」。</li>
 * </ul>
 * 视图是最终一致衍生数据，进程崩溃丢失窗口内的增量只影响未读数展示，不影响消息可靠性。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatViewCoalescer {

    private final MessageDataRepository messageDataRepository;
    private final MessageRpcClients messageRpcClients;

    /** 合并刷写窗口（毫秒）；{@code <=0} 关闭合并，退化为立即单条刷写。 */
    @Value("${lucky.im.message.chat-view.coalesce-ms:50}")
    private long coalesceMs;

    /** 待刷写条目上限，超限立即触发一次刷写（防止低频 flusher 下无界增长）。 */
    @Value("${lucky.im.message.chat-view.coalesce-max-entries:8192}")
    private int maxEntries;

    private final ConcurrentHashMap<Key, Pending> pending = new ConcurrentHashMap<>();
    /** 定时刷写、容量触发刷写和关闭刷写必须串行，避免旧摘要在新摘要之后落库。 */
    private final ReentrantLock flushLock = new ReentrantLock();
    private ScheduledExecutorService flusher;

    private record Key(Long sessionId, Long ownerId) {
    }

    /** 累计状态：delta=最后一次清零后的未读增量；resetHead=最后一次发送事件；head=最大 sequence 的摘要。 */
    private static final class Pending {
        SessionMessageHead head;
        SessionMessageHead resetHead;
        int delta;
    }

    @PostConstruct
    void init() {
        if (coalesceMs > 0) {
            flusher = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "chat-view-coalescer");
                t.setDaemon(true);
                return t;
            });
            flusher.scheduleWithFixedDelay(this::flushAll, coalesceMs, coalesceMs, TimeUnit.MILLISECONDS);
        }
        log.info("会话视图合并刷写器: coalesceMs={}, maxEntries={}", coalesceMs, maxEntries);
    }

    @PreDestroy
    void shutdown() {
        if (flusher != null) {
            flusher.shutdown();
        }
        flushAll();
    }

    /** 记录一次视图变更（接收方 +1 或发送方已读推进）。 */
    public void enqueue(Long sessionId, Long ownerId, SessionMessageHead head, boolean senderView) {
        if (sessionId == null || ownerId == null || head == null) {
            return;
        }
        if (coalesceMs <= 0) {
            flushOne(sessionId, ownerId, head, senderView, senderView ? 0 : 1);
            return;
        }
        pending.compute(new Key(sessionId, ownerId), (k, cur) -> {
            if (cur == null) {
                cur = new Pending();
            }
            if (cur.head == null || safeSeq(head) >= safeSeq(cur.head)) {
                cur.head = head;
            }
            if (senderView) {
                // 自己发了消息 = 已读到最新，之前累计的未读增量作废；后续收到的消息再从 0 累加。
                cur.resetHead = head;
                cur.delta = 0;
            } else {
                cur.delta++;
            }
            return cur;
        });
        if (pending.size() > Math.max(64, maxEntries)) {
            flushAll();
        }
    }

    private static long safeSeq(SessionMessageHead head) {
        return head.sequence() == null ? 0L : head.sequence();
    }

    private void flushAll() {
        flushLock.lock();
        try {
            if (pending.isEmpty()) {
                return;
            }
            List<Map.Entry<Key, Pending>> drained = new ArrayList<>(pending.size());
            for (Key key : pending.keySet()) {
                Pending p = pending.remove(key);
                if (p != null) {
                    drained.add(Map.entry(key, p));
                }
            }
            for (Map.Entry<Key, Pending> e : drained) {
                try {
                    flushPending(e.getKey(), e.getValue());
                } catch (Exception ex) {
                    // 视图最终一致：本轮失败靠该会话下一条消息再刷
                    log.warn("会话视图合并刷写失败(忽略): session={}, owner={}, err={}",
                            e.getKey().sessionId(), e.getKey().ownerId(), ex.getMessage());
                }
            }
        } finally {
            flushLock.unlock();
        }
    }

    private void flushPending(Key key, Pending value) {
        if (value.resetHead != null) {
            // 不能把“清零后 +N”压成一次普通 +N，否则会在数据库旧未读数上累加。
            // 清零时必须使用发送事件自己的 sequence，不能用随后收到消息的 sequence 推进 read_seq。
            flushOne(key.sessionId(), key.ownerId(), value.resetHead, true, 0);
        }
        if (value.delta > 0) {
            flushOne(key.sessionId(), key.ownerId(), value.head, false, value.delta);
        }
    }

    /** 与单条路径 updateChatView 相同的「自增 → 创建 → 并发回退自增」语义，只是自增带 delta。 */
    private void flushOne(Long sessionId, Long ownerId, SessionMessageHead messageHead, boolean senderView, int delta) {
        ImChatPo head = ImChatViewSupport.buildInboundHead(sessionId, ownerId, messageHead);
        if (head == null) {
            return;
        }
        if (messageDataRepository.incrementChatViewBy(head, senderView, delta)) {
            return;
        }
        ImChatViewSupport.initNewView(head, senderView, () -> messageRpcClients.getBizIdService().nextChatId());
        if (!senderView && delta > 1) {
            head.setUnreadCount((long) delta);
        }
        if (messageDataRepository.createChatView(head)) {
            return;
        }
        if (!messageDataRepository.incrementChatViewBy(head, senderView, delta)) {
            log.warn("会话视图刷写失败: session={}, owner={}", sessionId, ownerId);
        }
    }
}
