package com.xy.lucky.quartz.alarm;

import com.xy.lucky.quartz.domain.TaskInfoEntity;

import java.util.Map;

/**
 * 告警通知 SPI(调度中心侧)。
 *
 * <p>xxl-job 的失败/超时告警在这里落地:重试耗尽仍失败、或执行超时,由 {@code DispatchJob} 调本接口外呼。
 * 抽成 SPI 是为了通道可插拔——默认实现是 Webhook({@link WebhookAlarmNotifier}),
 * 将来接邮件/钉钉/飞书只需再加一个实现,调度核心零改动。
 *
 * <p><b>契约:任何实现都必须「吞掉」自身异常、绝不向调用方抛</b>——告警是旁路,不能因外呼失败
 * 影响任务执行与日志落库。
 */
public interface AlarmNotifier {

    /**
     * 任务重试耗尽仍失败时告警。
     *
     * @param task       任务定义
     * @param retryRound 最终失败时的重试轮次(0=首轮即最终)
     * @param cause      最后一次失败原因
     */
    void notifyTaskFailure(TaskInfoEntity task, int retryRound, Throwable cause);

    /**
     * 任务执行超时告警。
     *
     * @param task           任务定义
     * @param retryRound     发生超时的重试轮次
     * @param timeoutSeconds 配置的超时秒数
     */
    void notifyTaskTimeout(TaskInfoEntity task, int retryRound, long timeoutSeconds);

    /**
     * 通用告警投递(供 Dubbo 门面 {@code AlarmDubboServiceImpl} 复用同一通道)。
     *
     * @param payload 告警载荷(至少含 {@code type};其余字段随场景)
     * @return 是否已受理投递(通道未配置/关闭时返回 false;非「已送达」的强保证)
     */
    boolean send(Map<String, Object> payload);
}
