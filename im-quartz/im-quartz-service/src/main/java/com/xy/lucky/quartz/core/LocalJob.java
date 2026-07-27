package com.xy.lucky.quartz.core;

/**
 * 本地任务接口(TriggerType=LOCAL):任务逻辑跑在调度中心进程内。
 * 任务定义的 {@code jobClass} = 实现类的 Spring Bean 名或类全限定名。
 * 失败请抛异常(与远程执行器同一成败语义)。
 */
public interface LocalJob {

    /**
     * @param params 任务参数(JSON 串)
     * @return 结果摘要(可空;入执行日志)
     */
    String execute(String params) throws Exception;
}
