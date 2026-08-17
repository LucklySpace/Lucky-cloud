package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.sms.SmsChannel.SmsChannelException;
import com.xy.lucky.auth.sms.SmsChannelRouter.Normalized;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 短信路由:号码归一化 / 泳道选择 / 未配置跳过 / 故障转移 / console 只兜底不抢链。
 */
class SmsChannelRouterTest {

    // ==================== 归一化 ====================

    @Test
    void normalizesBareDomesticNumber() {
        Normalized n = SmsChannelRouter.normalize("13800138000", "86");
        assertThat(n.e164()).isEqualTo("+8613800138000");
        assertThat(n.national()).isEqualTo("13800138000");
        assertThat(n.domestic()).isTrue();
    }

    @Test
    void normalizesPlusPrefixedDomestic() {
        Normalized n = SmsChannelRouter.normalize("+86 138-0013-8000", "86");
        assertThat(n.e164()).isEqualTo("+8613800138000");
        assertThat(n.national()).isEqualTo("13800138000");
        assertThat(n.domestic()).isTrue();
    }

    @Test
    void normalizesInternationalAndDoubleZero() {
        assertThat(SmsChannelRouter.normalize("+14155551234", "86").domestic()).isFalse();
        Normalized n = SmsChannelRouter.normalize("0014155551234", "86");
        assertThat(n.e164()).isEqualTo("+14155551234");
        assertThat(n.domestic()).isFalse();
    }

    // ==================== 路由 / 故障转移 ====================

    /** 可编程测试渠道。 */
    private static SmsChannel channel(String name, boolean configured, AtomicInteger sent, boolean fail) {
        return new SmsChannel() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean isConfigured() {
                return configured;
            }

            @Override
            public void send(SmsRequest request) throws SmsChannelException {
                if (fail) {
                    throw new SmsChannelException(name + " down");
                }
                sent.incrementAndGet();
            }
        };
    }

    private SmsRuntimeConfig config(List<String> domestic, List<String> international, boolean consoleEnabled) {
        SmsChannelProperties props = new SmsChannelProperties();
        props.getRoutes().setDomestic(domestic);
        props.getRoutes().setInternational(international);
        props.getConsole().setEnabled(consoleEnabled);
        // Redis mock 永远返回 null → 无 DB 覆盖,纯 yml(本测试聚焦路由语义)
        StringRedisTemplate redis = Mockito.mock(StringRedisTemplate.class, Mockito.RETURNS_DEEP_STUBS);
        return new SmsRuntimeConfig(props, redis);
    }

    private static ResilienceFixture resilienceFixture() {
        CircuitBreakerRegistry circuitBreakers = CircuitBreakerRegistry.ofDefaults();
        return new ResilienceFixture(
                new ResilientCallExecutor(circuitBreakers, BulkheadRegistry.ofDefaults()),
                circuitBreakers);
    }

    private static ResilientCallExecutor resilience() {
        return resilienceFixture().executor();
    }

    @Test
    void firstConfiguredChannelWins() throws Exception {
        AtomicInteger a = new AtomicInteger(), b = new AtomicInteger();
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun", "tencent"), List.of(), false), resilience(),
                List.of(channel("aliyun", true, a, false), channel("tencent", true, b, false)));

        router.send("13800138000", "123456", 5);

        assertThat(a.get()).isEqualTo(1);
        assertThat(b.get()).isZero();
    }

    @Test
    void unconfiguredChannelSkippedAndFailoverWorks() throws Exception {
        AtomicInteger sent = new AtomicInteger();
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun", "tencent", "twilio"), List.of(), false), resilience(),
                List.of(channel("aliyun", false, new AtomicInteger(), false),  // 未配置 → 跳过
                        channel("tencent", true, new AtomicInteger(), true),   // 失败 → 转下一
                        channel("twilio", true, sent, false)));

        router.send("13800138000", "123456", 5);

        assertThat(sent.get()).isEqualTo(1);
    }

    @Test
    void internationalNumberUsesInternationalLane() throws Exception {
        AtomicInteger domestic = new AtomicInteger(), intl = new AtomicInteger();
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun"), List.of("twilio"), false), resilience(),
                List.of(channel("aliyun", true, domestic, false), channel("twilio", true, intl, false)));

        router.send("+14155551234", "123456", 5);

        assertThat(intl.get()).isEqualTo(1);
        assertThat(domestic.get()).isZero();
    }

    @Test
    void allChannelsFailThrows() {
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(channel("aliyun", true, new AtomicInteger(), true)));

        assertThatThrownBy(() -> router.send("13800138000", "123456", 5))
                .isInstanceOf(SmsChannelException.class)
                .hasMessageContaining("全部短信渠道失败");
    }

    /** console 只在真实渠道全不可用时兜底;有真实渠道时绝不落到它。 */
    @Test
    void consoleOnlyAsLastResort() throws Exception {
        AtomicInteger real = new AtomicInteger(), console = new AtomicInteger();
        SmsChannelRouter withReal = new SmsChannelRouter(config(List.of("aliyun"), List.of(), true), resilience(),
                List.of(channel("aliyun", true, real, false), channel("console", true, console, false)));
        withReal.send("13800138000", "123456", 5);
        assertThat(real.get()).isEqualTo(1);
        assertThat(console.get()).isZero();

        SmsChannelRouter noReal = new SmsChannelRouter(config(List.of("aliyun"), List.of(), true), resilience(),
                List.of(channel("aliyun", false, new AtomicInteger(), false), channel("console", true, console, false)));
        noReal.send("13800138000", "123456", 5);
        assertThat(console.get()).isEqualTo(1);
    }

    // ==================== 熔断 / 错误分类 ====================

    /** 熔断打开的渠道被路由跳过,请求直落链上下一个。 */
    @Test
    void openBreakerChannelIsSkipped() throws Exception {
        ResilienceFixture resilience = resilienceFixture();
        resilience.circuitBreakers().circuitBreaker("sms-aliyun").transitionToOpenState();

        AtomicInteger a = new AtomicInteger(), b = new AtomicInteger();
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun", "tencent"), List.of(), false), resilience.executor(),
                List.of(channel("aliyun", true, a, false), channel("tencent", true, b, false)));

        router.send("13800138000", "123456", 5);

        assertThat(a.get()).isZero();
        assertThat(b.get()).isEqualTo(1);
    }

    /** 全链确定性失败(4xx 类)时聚合异常 permanent=true,后台不再安排重试。 */
    @Test
    void aggregateExceptionPermanentWhenAllCandidatesPermanent() {
        SmsChannel permanentFail = new SmsChannel() {
            @Override
            public String name() {
                return "aliyun";
            }

            @Override
            public boolean isConfigured() {
                return true;
            }

            @Override
            public void send(SmsRequest request) throws SmsChannelException {
                throw new SmsChannelException("HTTP 400: bad template", null, true);
            }
        };
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(permanentFail));

        assertThatThrownBy(() -> router.send("13800138000", "123456", 5))
                .isInstanceOfSatisfying(SmsChannelException.class,
                        e -> assertThat(e.isPermanent()).isTrue());
    }

    /** 混有暂时性失败时聚合为 transient(值得重试)。 */
    @Test
    void aggregateExceptionTransientWhenAnyCandidateTransient() {
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(channel("aliyun", true, new AtomicInteger(), true))); // 默认 transient 失败

        assertThatThrownBy(() -> router.send("13800138000", "123456", 5))
                .isInstanceOfSatisfying(SmsChannelException.class,
                        e -> assertThat(e.isPermanent()).isFalse());
    }

    @Test
    void noChannelAvailableThrowsActionableError() {
        SmsChannelRouter router = new SmsChannelRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(channel("aliyun", false, new AtomicInteger(), false)));

        assertThatThrownBy(() -> router.send("13800138000", "123456", 5))
                .isInstanceOf(SmsChannelException.class)
                .hasMessageContaining("无可用短信渠道");
    }

    private record ResilienceFixture(ResilientCallExecutor executor,
                                     CircuitBreakerRegistry circuitBreakers) {
    }
}
