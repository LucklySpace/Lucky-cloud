package com.xy.lucky.quartz.core;

import org.quartz.DisallowConcurrentExecution;
import org.quartz.PersistJobDataAfterExecution;

/**
 * 串行分发 Job(ConcurrencyStrategy=SERIAL):{@link DisallowConcurrentExecution} 使同一 JobKey
 * 上一轮未结束时不并发触发(集群范围内生效,Quartz 依 JobDetail 持久化标记)——
 * 等价 xxl-job 的「单机串行」阻塞处理策略。
 */
@DisallowConcurrentExecution
@PersistJobDataAfterExecution
public class SerialDispatchJob extends DispatchJob {
}
