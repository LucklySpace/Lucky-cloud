package com.xy.lucky.quartz.core;

/**
 * 任务执行超时(超过任务定义的 timeout 秒)。
 *
 * <p>由 {@link DispatchJob} 的有界执行包装抛出:LOCAL 任务无原生超时、REMOTE 的 Dubbo 超时也统一收敛到这里,
 * 使「超时」成为可识别的独立失败结果(区别于业务异常),据此走独立的超时告警。
 */
public class JobTimeoutException extends RuntimeException {

    private final long timeoutSeconds;

    public JobTimeoutException(long timeoutSeconds) {
        super("任务执行超时(>" + timeoutSeconds + "s)");
        this.timeoutSeconds = timeoutSeconds;
    }

    public long getTimeoutSeconds() {
        return timeoutSeconds;
    }
}
