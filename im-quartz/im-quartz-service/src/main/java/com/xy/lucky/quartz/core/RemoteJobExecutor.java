package com.xy.lucky.quartz.core;

import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.handler.JobHandlerService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.common.constants.LoadbalanceRules;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.rpc.service.GenericService;
import org.springframework.stereotype.Component;

import java.util.Map;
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
 * <p>失败语义:Dubbo 异常/业务异常均向上抛,由 {@link DispatchJob} 统一记日志、超时判定与重试。
 */
@Slf4j
@Component
public class RemoteJobExecutor {

    private static final String INTERFACE_NAME = JobHandlerService.class.getName();

    private final Map<String, ReferenceConfig<GenericService>> references = new ConcurrentHashMap<>();

    /**
     * @param appName     执行器应用名(= 执行器侧 @DubboService 的 group)
     * @param handlerName 处理器名
     * @param params      任务参数(JSON 串)
     * @param timeoutSec  任务超时(秒);0=用 Dubbo 默认
     * @param routeStrategy 路由策略(null 视为轮询)
     * @return 结果摘要
     */
    public String execute(String appName, String handlerName, String params, int timeoutSec, RouteStrategy routeStrategy) {
        GenericService service = referenceFor(appName, timeoutSec, routeStrategy).get();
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
            ReferenceConfig<GenericService> reference = new ReferenceConfig<>();
            reference.setInterface(INTERFACE_NAME);
            reference.setGroup(appName);
            reference.setGeneric("true");
            reference.setCheck(false);   // 执行器可后启动:引用创建不校验 provider 存在,调用时再失败
            reference.setRetries(0);     // 任务重试由调度中心按任务定义控制,不叠加 Dubbo 层重试
            reference.setLoadbalance(loadbalance);
            if (timeoutSec > 0) {
                reference.setTimeout(timeoutSec * 1000);
            }
            return reference;
        });
    }

    /** 路由策略 → Dubbo loadbalance 规则名(null/未知 → 轮询)。 */
    static String loadbalanceOf(RouteStrategy routeStrategy) {
        RouteStrategy strategy = routeStrategy == null ? RouteStrategy.ROUND_ROBIN : routeStrategy;
        return switch (strategy) {
            case RANDOM -> LoadbalanceRules.RANDOM;
            case LEAST_ACTIVE -> LoadbalanceRules.LEAST_ACTIVE;
            case CONSISTENT_HASH -> LoadbalanceRules.CONSISTENT_HASH;
            case ROUND_ROBIN -> LoadbalanceRules.ROUND_ROBIN;
        };
    }
}
