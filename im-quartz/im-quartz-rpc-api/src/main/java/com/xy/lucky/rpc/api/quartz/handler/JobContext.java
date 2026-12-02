package com.xy.lucky.rpc.api.quartz.handler;

import org.apache.dubbo.rpc.RpcContext;

/**
 * 执行器侧任务上下文(对标 xxl-job 的 {@code XxlJobHelper})：调度中心随每次调用经 Dubbo attachment 下发
 * 分片信息与任务身份，执行器在 {@link JobHandlerService#execute} 内用静态方法读取，无需改接口签名。
 *
 * <pre>
 * int index = JobContext.shardIndex();   // 0..total-1；非分片广播任务恒为 0
 * int total = JobContext.shardTotal();   // 分片总数；非分片广播任务恒为 1
 * // 典型用法：按主键取模只处理属于本分片的数据 —— where id % total = index
 * </pre>
 *
 * 只在调度中心发起的调用线程内有效(Dubbo 服务端 attachment 是请求作用域)。
 */
public final class JobContext {

    /** attachment 键(调度中心与执行器的线协议，勿改)。 */
    public static final String ATTACHMENT_SHARD_INDEX = "job.shardIndex";
    public static final String ATTACHMENT_SHARD_TOTAL = "job.shardTotal";
    public static final String ATTACHMENT_TASK_ID = "job.taskId";
    public static final String ATTACHMENT_LOG_ID = "job.logId";

    private JobContext() {
    }

    /** 当前分片序号(0 起)；非分片广播恒为 0。 */
    public static int shardIndex() {
        return intAttachment(ATTACHMENT_SHARD_INDEX, 0);
    }

    /** 分片总数；非分片广播恒为 1。 */
    public static int shardTotal() {
        return Math.max(1, intAttachment(ATTACHMENT_SHARD_TOTAL, 1));
    }

    /** 调度中心任务 ID(scheduler_task_info.id)；不可用时返回 null。 */
    public static Long taskId() {
        return longAttachment(ATTACHMENT_TASK_ID);
    }

    /** 本次执行的日志 ID(scheduler_task_log.id)；不可用时返回 null。 */
    public static Long logId() {
        return longAttachment(ATTACHMENT_LOG_ID);
    }

    private static int intAttachment(String key, int defaultValue) {
        String value = RpcContext.getServerAttachment().getAttachment(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static Long longAttachment(String key) {
        String value = RpcContext.getServerAttachment().getAttachment(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
