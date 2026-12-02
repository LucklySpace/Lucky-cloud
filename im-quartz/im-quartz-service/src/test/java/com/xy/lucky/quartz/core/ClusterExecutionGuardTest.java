package com.xy.lucky.quartz.core;

import org.junit.jupiter.api.Test;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 集群级在途判定:只认「先于我」的触发(时间全序 + entry_id 兜底),排除自身;查询异常按无在途(fail-open)。
 */
class ClusterExecutionGuardTest {

    private static JobExecutionContext context(String myEntry, long myFired) throws Exception {
        JobExecutionContext ctx = mock(JobExecutionContext.class);
        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.getSchedulerName()).thenReturn("sched");
        when(ctx.getScheduler()).thenReturn(scheduler);
        JobDetail detail = JobBuilder.newJob(DispatchJob.class).withIdentity("j", "g").build();
        when(ctx.getJobDetail()).thenReturn(detail);
        when(ctx.getFireInstanceId()).thenReturn(myEntry);
        when(ctx.getFireTime()).thenReturn(new Date(myFired));
        return ctx;
    }

    private static JdbcTemplate rows(List<Map<String, Object>> rows) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(rows);
        return jdbc;
    }

    @Test
    void earlierInFlightBlocksLaterOne() throws Exception {
        JdbcTemplate jdbc = rows(List.of(
                Map.of("entry_id", "A", "instance_name", "node-1", "fired_time", 1000L),
                Map.of("entry_id", "ME", "instance_name", "node-2", "fired_time", 2000L)));
        assertThat(new ClusterExecutionGuard(jdbc).inFlightAhead(context("ME", 2000L))).isEqualTo("node-1");
    }

    @Test
    void laterInFlightDoesNotBlockEarlierOneAndSelfIsExcluded() throws Exception {
        JdbcTemplate jdbc = rows(List.of(
                Map.of("entry_id", "ME", "instance_name", "node-2", "fired_time", 1000L),
                Map.of("entry_id", "B", "instance_name", "node-3", "fired_time", 2000L)));
        assertThat(new ClusterExecutionGuard(jdbc).inFlightAhead(context("ME", 1000L))).isNull();
    }

    @Test
    void sameMillisBreaksTieByEntryIdSoExactlyOneYields() throws Exception {
        List<Map<String, Object>> both = List.of(
                Map.of("entry_id", "A", "instance_name", "node-1", "fired_time", 5000L),
                Map.of("entry_id", "B", "instance_name", "node-2", "fired_time", 5000L));
        assertThat(new ClusterExecutionGuard(rows(both)).inFlightAhead(context("B", 5000L))).isEqualTo("node-1");
        assertThat(new ClusterExecutionGuard(rows(both)).inFlightAhead(context("A", 5000L))).isNull();
    }

    @Test
    void queryFailureIsFailOpen() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenThrow(new RuntimeException("db down"));
        assertThat(new ClusterExecutionGuard(jdbc).inFlightAhead(context("ME", 1L))).isNull();
    }
}
