package com.xy.lucky.resilience;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.functions.CheckedSupplier;
import org.springframework.util.Assert;

/**
 * 第三方出口调用执行器：每个逻辑通道独立使用信号量隔离舱与熔断器。
 *
 * <p>这里刻意不组合 Retry 与 TimeLimiter。写调用发生超时时，对端可能已经受理；自动重试会制造
 * 重复短信、重复推送或重复 webhook。调用方应设置客户端连接/读取超时，并通过 Outbox、任务表或
 * 明确的幂等键完成跨进程重试。</p>
 */
public final class ResilientCallExecutor {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final BulkheadRegistry bulkheadRegistry;

    public ResilientCallExecutor(CircuitBreakerRegistry circuitBreakerRegistry,
                                 BulkheadRegistry bulkheadRegistry) {
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.bulkheadRegistry = bulkheadRegistry;
    }

    /**
     * 执行一次受保护调用。Bulkhead 位于最外层，拒绝事件不会污染熔断失败率。
     *
     * @param name     稳定、低基数的调用名称，例如 {@code sms-aliyun}
     * @param supplier 实际调用
     */
    public <T> T execute(String name, ThrowingSupplier<T> supplier) throws Exception {
        Assert.hasText(name, "resilience name must not be blank");
        Assert.notNull(supplier, "supplier must not be null");

        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(name);
        Bulkhead bulkhead = bulkheadRegistry.bulkhead(name);
        CheckedSupplier<T> guarded = CircuitBreaker.decorateCheckedSupplier(circuitBreaker, supplier::get);
        guarded = Bulkhead.decorateCheckedSupplier(bulkhead, guarded);
        try {
            return guarded.get();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Exception e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("resilient call failed with non-Exception throwable", e);
        }
    }
}
