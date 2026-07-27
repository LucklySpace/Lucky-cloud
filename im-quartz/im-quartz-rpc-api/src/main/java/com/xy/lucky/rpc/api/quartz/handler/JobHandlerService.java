package com.xy.lucky.rpc.api.quartz.handler;

/**
 * 分布式任务执行器 SPI(对标 xxl-job 的 executor,Dubbo 化)。
 *
 * <p>业务服务成为「执行器」的方式:实现本接口并以自身应用名作 Dubbo group 暴露——
 * <pre>
 * &#64;DubboService(interfaceClass = JobHandlerService.class, group = "im-message")
 * public class MessageJobHandlerService implements JobHandlerService { ... }
 * </pre>
 * 调度中心(im-quartz)按任务的 {@code appName} 动态构造同 group 的引用发起调用,
 * 负载均衡/故障转移由 Dubbo cluster 天然提供(等价 xxl-job 的路由策略);
 * {@code handlerName} 在执行器内部分发到具体处理逻辑(等价 xxl-job 的 @XxlJob 注册表)。
 *
 * <p>约定:执行成功返回结果摘要(入 task_log.resultMsg,可空);业务失败请<b>抛异常</b>——
 * 调度中心据此判定失败并走重试/告警,靠返回串区分成败是不可靠的。
 */
public interface JobHandlerService {

    /**
     * 执行任务。
     *
     * @param handlerName 处理器名(执行器内注册表键)
     * @param params      任务参数(JSON 串,来自任务定义 jobData)
     * @return 结果摘要(可空;入执行日志)
     */
    String execute(String handlerName, String params);
}
