package com.xy.lucky.framework.dubbo.trace;

import org.apache.dubbo.rpc.Invocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TraceContextFilterTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** 消费方：本地 MDC 的上下文写入 attachment；缺失的键不写。 */
    @Test
    void exportsPresentMdcContextToAttachments() {
        MDC.put("traceId", "t1");
        MDC.put("userId", "u1");
        MDC.put("grayTag", "gray");
        Invocation invocation = mock(Invocation.class);

        TraceContextFilter.exportToAttachments(invocation);

        verify(invocation).setAttachment("traceId", "t1");
        verify(invocation).setAttachment("userId", "u1");
        // 灰度标签随 RPC 透传:provider 侧回填 MDC 后，多跳 RPC 由 GrayTagRoutingFilter 继续标签路由
        verify(invocation).setAttachment("grayTag", "gray");
        verify(invocation, never()).setAttachment(eq("spanId"), any());
    }

    /** 提供方：attachment 的上下文回填 MDC，调用后还原（原本没有则移除）。 */
    @Test
    void importsAttachmentsIntoMdcThenRestores() {
        Invocation invocation = mock(Invocation.class);
        when(invocation.getAttachment("traceId")).thenReturn("t2");

        Map<String, String> previous = TraceContextFilter.importFromAttachments(invocation);
        assertThat(MDC.get("traceId")).isEqualTo("t2");

        TraceContextFilter.restore(previous);
        assertThat(MDC.get("traceId")).isNull();
    }
}
