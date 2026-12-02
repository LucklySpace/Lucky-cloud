package com.xy.lucky.quartz.core;

import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.handler.JobContext;
import com.xy.lucky.rpc.api.quartz.handler.JobHandlerService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.common.URL;
import org.apache.dubbo.common.constants.LoadbalanceRules;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.registry.client.migration.MigrationInvoker;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.cluster.ClusterInvoker;
import org.apache.dubbo.rpc.service.GenericService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 远程执行器调用(TriggerType=REMOTE):Dubbo 泛化调用业务服务的 {@link JobHandlerService}。
 *
 * <p>执行器以自身应用名作 group 暴露该接口;此处按 {@code appName+timeout+loadbalance} 缓存
 * ReferenceConfig(Reference 创建有代价且持有连接,xxl-job 的执行器地址簿在这里就是 Dubbo 注册中心本身)。
 * 泛化(而非强类型引用)是刻意的:调度中心不需要依赖每个执行器的实现,也永远不会因
 * 执行器升级接口而需要重编译——与 xxl-job「调度中心不依赖业务 jar」的边界一致。
 *
 * <p><b>路由</b>:同 appName 的多执行器实例间如何选点,由任务的 {@link RouteStrategy} 决定,
 * 映射到 Dubbo 的 {@code loadbalance}——把「路由策略」这件 xxl-job 的事交给 Dubbo 集群做,
 * 既复用其成熟的负载均衡/故障转移,又不必在调度中心自建执行器地址簿与健康探测。
 * (注:CONSISTENT_HASH 在泛化调用下按 {@code $invoke} 的入参做哈希,粒度较粗,仍提供实例粘性。)
 *
 * <p><b>分片广播</b>({@link RouteStrategy#SHARDING_BROADCAST}):实例列表取自注册中心引用的 Dubbo 目录
 * ({@link #listProviderAddresses}),再对每个实例建<b>直连</b>引用({@code dubbo://host:port},按地址缓存)逐一
 * 定向调用,分片序号/总数经 Dubbo attachment 下发(执行器用 {@link JobContext} 读)。走标准代理链,
 * 超时/链路追踪/过滤器与普通调用一致。
 *
 * <p>失败语义:Dubbo 异常/业务异常均向上抛,由 {@link DispatchJob} 统一记日志、超时判定与重试。
 */
@Slf4j
@Component
public class RemoteJobExecutor {

    private static final String INTERFACE_NAME = JobHandlerService.class.getName();

    /** 注册中心引用:appName|timeout|loadbalance → reference。 */
    private final Map<String, ReferenceConfig<GenericService>> references = new ConcurrentHashMap<>();
    /** 直连引用(分片广播定向调用):appName|timeout|host:port → reference。 */
    private final Map<String, ReferenceConfig<GenericService>> directReferences = new ConcurrentHashMap<>();

    /**
     * 单点调用(路由策略经 Dubbo loadbalance 选实例)。
     *
     * @param appName       执行器应用名(= 执行器侧 @DubboService 的 group)
     * @param handlerName   处理器名
     * @param params        任务参数(JSON 串)
     * @param timeoutSec    任务超时(秒);0=用 Dubbo 默认
     * @param routeStrategy 路由策略(null 视为轮询;SHARDING_BROADCAST 由调用方走 {@link #executeAt})
     * @param context       随调用下发的上下文(taskId/logId/分片),可空
     * @return 结果摘要
     */
    public String execute(String appName, String handlerName, String params, int timeoutSec,
                          RouteStrategy routeStrategy, JobCallContext context) {
        GenericService service = referenceFor(appName, timeoutSec, routeStrategy).get();
        return invoke(service, handlerName, params, context);
    }

    /** 定向调用某个执行器实例(分片广播用;address 形如 host:port,须来自 {@link #listProviderAddresses})。 */
    public String executeAt(String appName, String address, String handlerName, String params, int timeoutSec,
                            JobCallContext context) {
        GenericService service = directReferenceFor(appName, address, timeoutSec).get();
        return invoke(service, handlerName, params, context);
    }

    /**
     * 该 appName 当前在线的执行器实例地址(host:port,已排序去重)。
     *
     * <p>来自注册中心引用底层的 Dubbo 目录(RegistryDirectory),即 xxl-job「执行器在线机器地址」的等价物;
     * 目录未就绪/无 provider 时返回空列表(调用方据此判定「无在线执行器」)。</p>
     */
    public List<String> listProviderAddresses(String appName) {
        ReferenceConfig<GenericService> reference = referenceFor(appName, 0, RouteStrategy.ROUND_ROBIN);
        reference.get(); // 确保已订阅注册中心
        Invoker<?> invoker = reference.getInvoker();
        Invoker<?> cluster = invoker instanceof MigrationInvoker<?> migration
                ? migration.getCurrentAvailableInvoker() : invoker;
        if (!(cluster instanceof ClusterInvoker<?> clusterInvoker) || clusterInvoker.getDirectory() == null) {
            return List.of();
        }
        List<? extends Invoker<?>> all = clusterInvoker.getDirectory().getAllInvokers();
        if (all == null) {
            return List.of();
        }
        TreeSet<String> addresses = new TreeSet<>();
        for (Invoker<?> provider : all) {
            if (!provider.isAvailable()) {
                continue;
            }
            URL url = provider.getUrl();
            if (url != null && url.getHost() != null && url.getPort() > 0) {
                addresses.add(url.getHost() + ":" + url.getPort());
            }
        }
        return new ArrayList<>(addresses);
    }

    /** 已缓存直连引用中不再在线的地址,销毁释放连接(分片广播每轮列表后顺手清理)。 */
    public void evictStaleDirectReferences(String appName, List<String> liveAddresses) {
        String prefix = appName + "|";
        directReferences.keySet().removeIf(key -> {
            if (!key.startsWith(prefix)) {
                return false;
            }
            String address = key.substring(key.lastIndexOf('|') + 1);
            if (liveAddresses.contains(address)) {
                return false;
            }
            ReferenceConfig<GenericService> stale = directReferences.get(key);
            if (stale != null) {
                try {
                    stale.destroy();
                } catch (Exception e) {
                    log.debug("销毁过期直连引用失败: {}", key, e);
                }
            }
            return true;
        });
    }

    private String invoke(GenericService service, String handlerName, String params, JobCallContext context) {
        if (context != null) {
            RpcContext.getClientAttachment().setAttachment(JobContext.ATTACHMENT_TASK_ID, String.valueOf(context.taskId()));
            RpcContext.getClientAttachment().setAttachment(JobContext.ATTACHMENT_LOG_ID, String.valueOf(context.logId()));
            RpcContext.getClientAttachment().setAttachment(JobContext.ATTACHMENT_SHARD_INDEX, String.valueOf(context.shardIndex()));
            RpcContext.getClientAttachment().setAttachment(JobContext.ATTACHMENT_SHARD_TOTAL, String.valueOf(context.shardTotal()));
        }
        Object result = service.$invoke(
                "execute",
                new String[]{"java.lang.String", "java.lang.String"},
                new Object[]{handlerName, params});
        return result == null ? null : String.valueOf(result);
    }

    private ReferenceConfig<GenericService> referenceFor(String appName, int timeoutSec, RouteStrategy routeStrategy) {
        String loadbalance = loadbalanceOf(routeStrategy);
        String key = appName + "|" + timeoutSec + "|" + loadbalance;
        return references.computeIfAbsent(key, k -> {
            ReferenceConfig<GenericService> reference = baseReference(appName, timeoutSec);
            reference.setLoadbalance(loadbalance);
            return reference;
        });
    }

    private ReferenceConfig<GenericService> directReferenceFor(String appName, String address, int timeoutSec) {
        String key = appName + "|" + timeoutSec + "|" + address;
        return directReferences.computeIfAbsent(key, k -> {
            ReferenceConfig<GenericService> reference = baseReference(appName, timeoutSec);
            // 直连:绕过注册中心选点,精确打到该实例;group 仍须匹配执行器暴露的 group
            reference.setUrl("dubbo://" + address + "?group=" + appName);
            return reference;
        });
    }

    private static ReferenceConfig<GenericService> baseReference(String appName, int timeoutSec) {
        ReferenceConfig<GenericService> reference = new ReferenceConfig<>();
        reference.setInterface(INTERFACE_NAME);
        reference.setGroup(appName);
        reference.setGeneric("true");
        reference.setCheck(false);   // 执行器可后启动:引用创建不校验 provider 存在,调用时再失败
        reference.setRetries(0);     // 任务重试由调度中心按任务定义控制,不叠加 Dubbo 层重试
        if (timeoutSec > 0) {
            reference.setTimeout(timeoutSec * 1000);
        }
        return reference;
    }

    /** 路由策略 → Dubbo loadbalance 规则名(null/未知/分片广播 → 轮询;广播本身不经 LB 选点)。 */
    static String loadbalanceOf(RouteStrategy routeStrategy) {
        RouteStrategy strategy = routeStrategy == null ? RouteStrategy.ROUND_ROBIN : routeStrategy;
        return switch (strategy) {
            case RANDOM -> LoadbalanceRules.RANDOM;
            case LEAST_ACTIVE -> LoadbalanceRules.LEAST_ACTIVE;
            case CONSISTENT_HASH -> LoadbalanceRules.CONSISTENT_HASH;
            case ROUND_ROBIN, SHARDING_BROADCAST -> LoadbalanceRules.ROUND_ROBIN;
        };
    }

    /**
     * 随调用下发给执行器的上下文(经 Dubbo attachment,执行器用 {@link JobContext} 读取)。
     *
     * @param shardIndex 分片序号(0 起);非分片广播为 0
     * @param shardTotal 分片总数;非分片广播为 1
     */
    public record JobCallContext(long taskId, long logId, int shardIndex, int shardTotal) {
        public static JobCallContext single(long taskId, long logId) {
            return new JobCallContext(taskId, logId, 0, 1);
        }
    }
}
