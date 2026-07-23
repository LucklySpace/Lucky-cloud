package com.xy.lucky.message.sensitive;

import com.xy.lucky.sensitive.SensitiveWordFilter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SensitiveWordRefreshSubscriberTest {

    /** 收到广播即刷新容器内全部过滤器（脱敏库 + 拦截库）。 */
    @Test
    void refreshesEveryFilterOnBroadcast() {
        SensitiveWordFilter mask = mock(SensitiveWordFilter.class);
        SensitiveWordFilter block = mock(SensitiveWordFilter.class);

        SensitiveWordRefreshSubscriber.onRefresh(List.of(mask, block));

        verify(mask).refresh();
        verify(block).refresh();
    }

    /** 单个过滤器刷新异常不得中断其余，也不得抛回监听容器。 */
    @Test
    void oneFilterFailureNeverStarvesOthersOrPropagates() {
        SensitiveWordFilter bad = mock(SensitiveWordFilter.class);
        SensitiveWordFilter good = mock(SensitiveWordFilter.class);
        doThrow(new RuntimeException("redis down")).when(bad).refresh();

        assertThatCode(() -> SensitiveWordRefreshSubscriber.onRefresh(List.of(bad, good)))
                .doesNotThrowAnyException();

        verify(bad).refresh();
        verify(good).refresh();
    }
}
