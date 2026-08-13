package com.xy.lucky.framework.dubbo.gray;

import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GrayTagRoutingFilterTest {

    private final GrayTagRoutingFilter filter = new GrayTagRoutingFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** 消费方 MDC 带 grayTag → 写入 Dubbo 静态标签路由所需的 dubbo.tag attachment。 */
    @Test
    void setsDubboTagWhenGrayTagPresent() {
        MDC.put("grayTag", "gray");
        Invoker<?> invoker = mock(Invoker.class);
        Invocation invocation = mock(Invocation.class);
        Result result = mock(Result.class);
        when(invoker.invoke(invocation)).thenReturn(result);

        filter.invoke(invoker, invocation);

        verify(invocation).setAttachment(CommonConstants.TAG_KEY, "gray");
        verify(invoker).invoke(invocation);
    }

    /** 稳定链路 MDC 无 grayTag → 不打标,请求走无标签(稳定)provider。 */
    @Test
    void doesNotSetTagWhenNoGrayTag() {
        Invoker<?> invoker = mock(Invoker.class);
        Invocation invocation = mock(Invocation.class);
        Result result = mock(Result.class);
        when(invoker.invoke(invocation)).thenReturn(result);

        filter.invoke(invoker, invocation);

        verify(invocation, never()).setAttachment(eq(CommonConstants.TAG_KEY), anyString());
        verify(invoker).invoke(invocation);
    }

    /** 空字符串 grayTag 视同无标签。 */
    @Test
    void doesNotSetTagWhenGrayTagBlank() {
        MDC.put("grayTag", "");
        Invoker<?> invoker = mock(Invoker.class);
        Invocation invocation = mock(Invocation.class);
        when(invoker.invoke(any())).thenReturn(mock(Result.class));

        filter.invoke(invoker, invocation);

        verify(invocation, never()).setAttachment(anyString(), anyString());
    }
}
