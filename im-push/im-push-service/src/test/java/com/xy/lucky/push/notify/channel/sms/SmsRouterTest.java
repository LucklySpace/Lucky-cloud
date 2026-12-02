package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 短信路由:泳道选择 / 未配置跳过 / 故障转移 / console 只兜底不抢链 / 熔断跳过 / permanent 聚合。
 */
class SmsRouterTest {

    private static final Map<String, String> VARS = Map.of("code", "123456", "minutes", "5");

    /** 可编程测试服务商。 */
    private static SmsProvider provider(String name, boolean configured, AtomicInteger sent, boolean fail) {
        return new SmsProvider() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean configured() {
                return configured;
            }

            @Override
            public void send(SmsMessage message) throws SmsProviderException {
                if (fail) {
                    throw new SmsProviderException(name + " down");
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

    private record ResilienceFixture(ResilientCallExecutor executor, CircuitBreakerRegistry circuitBreakers) {
    }

    private static ResilienceFixture resilienceFixture() {
        CircuitBreakerRegistry circuitBreakers = CircuitBreakerRegistry.ofDefaults();
        return new ResilienceFixture(
                new ResilientCallExecutor(circuitBreakers, BulkheadRegistry.ofDefaults()), circuitBreakers);
    }

    private static ResilientCallExecutor resilience() {
        return resilienceFixture().executor();
    }

    @Test
    void firstConfiguredProviderWinsAndMessageIsNormalized() throws Exception {
        AtomicInteger a = new AtomicInteger(), b = new AtomicInteger();
        AtomicReference<SmsMessage> seen = new AtomicReference<>();
        SmsProvider aliyun = new SmsProvider() {
            @Override public String name() { return "aliyun"; }
            @Override public boolean configured() { return true; }
            @Override public void send(SmsMessage message) { seen.set(message); a.incrementAndGet(); }
        };
        SmsRouter router = new SmsRouter(config(List.of("aliyun", "tencent"), List.of(), false), resilience(),
                List.of(aliyun, provider("tencent", true, b, false)));

        String used = router.send("138 0013 8000", "verify.code", "码 123456", VARS);

        assertThat(used).isEqualTo("aliyun");
        assertThat(a.get()).isEqualTo(1);
        assertThat(b.get()).isZero();
        assertThat(seen.get().e164Phone()).isEqualTo("+8613800138000");
        assertThat(seen.get().nationalPhone()).isEqualTo("13800138000");
        assertThat(seen.get().countryCode()).isEqualTo("86");
        assertThat(seen.get().templateCode()).isEqualTo("verify.code");
        assertThat(seen.get().text()).isEqualTo("码 123456");
        assertThat(seen.get().variables()).isEqualTo(VARS);
    }

    @Test
    void unconfiguredProviderSkippedAndFailoverWorks() throws Exception {
        AtomicInteger sent = new AtomicInteger();
        SmsRouter router = new SmsRouter(config(List.of("aliyun", "tencent", "twilio"), List.of(), false), resilience(),
                List.of(provider("aliyun", false, new AtomicInteger(), false),  // 未配置 → 跳过
                        provider("tencent", true, new AtomicInteger(), true),   // 失败 → 转下一
                        provider("twilio", true, sent, false)));

        assertThat(router.send("13800138000", "t", "x", VARS)).isEqualTo("twilio");
        assertThat(sent.get()).isEqualTo(1);
    }

    @Test
    void internationalNumberUsesInternationalLane() throws Exception {
        AtomicInteger domestic = new AtomicInteger(), intl = new AtomicInteger();
        SmsRouter router = new SmsRouter(config(List.of("aliyun"), List.of("twilio"), false), resilience(),
                List.of(provider("aliyun", true, domestic, false), provider("twilio", true, intl, false)));

        router.send("+14155551234", "t", "x", VARS);

        assertThat(intl.get()).isEqualTo(1);
        assertThat(domestic.get()).isZero();
    }

    @Test
    void allProvidersFailThrowsTransient() {
        SmsRouter router = new SmsRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(provider("aliyun", true, new AtomicInteger(), true)));

        assertThatThrownBy(() -> router.send("13800138000", "t", "x", VARS))
                .isInstanceOfSatisfying(SmsProviderException.class, e -> {
                    assertThat(e.getMessage()).contains("全部短信服务商失败");
                    assertThat(e.isPermanent()).isFalse();
                });
    }

    /** console 只在真实服务商全不可用时兜底;有真实服务商时绝不落到它。 */
    @Test
    void consoleOnlyAsLastResort() throws Exception {
        AtomicInteger real = new AtomicInteger(), console = new AtomicInteger();
        SmsRouter withReal = new SmsRouter(config(List.of("aliyun"), List.of(), true), resilience(),
                List.of(provider("aliyun", true, real, false), provider("console", true, console, false)));
        withReal.send("13800138000", "t", "x", VARS);
        assertThat(real.get()).isEqualTo(1);
        assertThat(console.get()).isZero();

        SmsRouter noReal = new SmsRouter(config(List.of("aliyun"), List.of(), true), resilience(),
                List.of(provider("aliyun", false, new AtomicInteger(), false), provider("console", true, console, false)));
        noReal.send("13800138000", "t", "x", VARS);
        assertThat(console.get()).isEqualTo(1);
    }

    /** 熔断打开的服务商被路由跳过,请求直落链上下一个。 */
    @Test
    void openBreakerProviderIsSkipped() throws Exception {
        ResilienceFixture resilience = resilienceFixture();
        resilience.circuitBreakers().circuitBreaker("sms-aliyun").transitionToOpenState();

        AtomicInteger a = new AtomicInteger(), b = new AtomicInteger();
        SmsRouter router = new SmsRouter(config(List.of("aliyun", "tencent"), List.of(), false), resilience.executor(),
                List.of(provider("aliyun", true, a, false), provider("tencent", true, b, false)));

        router.send("13800138000", "t", "x", VARS);

        assertThat(a.get()).isZero();
        assertThat(b.get()).isEqualTo(1);
    }

    /** 全链确定性失败(4xx / 缺模板映射)时聚合异常 permanent=true,后台不再安排重试。 */
    @Test
    void aggregateExceptionPermanentWhenAllCandidatesPermanent() {
        SmsProvider permanentFail = new SmsProvider() {
            @Override public String name() { return "aliyun"; }
            @Override public boolean configured() { return true; }
            @Override public void send(SmsMessage message) throws SmsProviderException {
                throw new SmsProviderException("HTTP 400: bad template", null, true);
            }
        };
        SmsRouter router = new SmsRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(permanentFail));

        assertThatThrownBy(() -> router.send("13800138000", "t", "x", VARS))
                .isInstanceOfSatisfying(SmsProviderException.class, e -> assertThat(e.isPermanent()).isTrue());
    }

    @Test
    void noProviderAvailableThrowsActionableError() {
        SmsRouter router = new SmsRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(provider("aliyun", false, new AtomicInteger(), false)));

        assertThat(router.anyProviderConfigured()).isFalse();
        assertThatThrownBy(() -> router.send("13800138000", "t", "x", VARS))
                .isInstanceOf(SmsProviderException.class)
                .hasMessageContaining("无可用短信服务商");
    }

    @Test
    void blankPhoneIsPermanentFailure() {
        SmsRouter router = new SmsRouter(config(List.of("aliyun"), List.of(), false), resilience(),
                List.of(provider("aliyun", true, new AtomicInteger(), false)));
        assertThatThrownBy(() -> router.send("  ", "t", "x", VARS))
                .isInstanceOfSatisfying(SmsProviderException.class, e -> assertThat(e.isPermanent()).isTrue());
    }
}
