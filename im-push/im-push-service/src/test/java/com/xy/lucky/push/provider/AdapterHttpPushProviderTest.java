package com.xy.lucky.push.provider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.push.mapper.PushPreferenceMapper;
import com.xy.lucky.push.mapper.PushTemplateMapper;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushResultStatus;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 自建适配器通道的**契约与 HTTP 行为**。
 *
 * <p>用 MockWebServer 起真 HTTP：推送出错几乎都发生在「对端返回了什么」上，把 HTTP 打桩掉
 * 等于把最该验的东西验没了。</p>
 *
 * <p>这里验的是 {@link AdapterHttpPushProvider} 的共性契约——vivo/OPPO/魅族/荣耀/Web 五个通道
 * 都是它的零覆写子类，行为完全一致，故用一个具体子类代表全部。</p>
 */
class AdapterHttpPushProviderTest {

    private MockWebServer server;
    private PushProperties properties;
    private PushPayloadFactory payloadFactory;
    private VivoPushProvider provider;

    /** 改完配置要重建 provider：客户端超时配置在构造期确定。 */
    private void rebuild() {
        provider = new VivoPushProvider(properties, payloadFactory, RestClient.builder());
    }

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();

        // 载荷工厂要查模板/偏好表，这里不是本测试的关注点：给空结果，走「用 task 自带 title/body」的路径
        PushTemplateMapper templateMapper = mock(PushTemplateMapper.class);
        PushPreferenceMapper preferenceMapper = mock(PushPreferenceMapper.class);
        when(templateMapper.selectOne(any())).thenReturn(null);
        when(preferenceMapper.selectOne(any())).thenReturn(null);
        payloadFactory = new PushPayloadFactory(new ObjectMapper(), templateMapper, preferenceMapper);

        properties = new PushProperties();
        PushProperties.Provider vivo = properties.getVivo();
        vivo.setEnabled(true);
        vivo.setEndpoint(server.url("/push").toString());
        rebuild();
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private PushDevicePo device() {
        PushDevicePo d = new PushDevicePo();
        d.setId(1L);
        d.setDeviceId("dev-1");
        d.setChannel(PushChannel.VIVO.name());
        d.setToken("reg-id-123");
        return d;
    }

    private PushTaskPo task() {
        PushTaskPo t = new PushTaskPo();
        t.setTaskId("t1");
        t.setMessageId("m1");
        t.setTitle("标题");
        t.setBody("正文");
        return t;
    }

    // ==================== 契约 ====================

    @Test
    void 按适配器契约发出请求() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.SENT);

        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/push");
        assertThat(request.getHeader("Content-Type")).contains("application/json");

        JsonNode body = new ObjectMapper().readTree(request.getBody().readUtf8());
        // channel 是适配器路由的依据，缺了它适配器不知道该翻译成哪家协议
        assertThat(body.get("channel").asText()).isEqualTo("VIVO");
        assertThat(body.get("token").asText()).isEqualTo("reg-id-123");
        assertThat(body.get("title").asText()).isEqualTo("标题");
        assertThat(body.get("body").asText()).isEqualTo("正文");
        assertThat(body.has("silent")).isTrue();
        assertThat(body.has("highPriority")).isTrue();
        assertThat(body.has("ttlSeconds")).isTrue();
        assertThat(body.has("data")).isTrue();
    }

    @Test
    void 不下发厂商凭据_那是适配器的事() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        provider.send(device(), task());

        String body = server.takeRequest(2, TimeUnit.SECONDS).getBody().readUtf8();
        assertThat(body)
                .as("厂商凭据归适配器持有，本模块既不该知道也不该转发")
                .doesNotContain("appId", "appKey", "appSecret");
    }

    @Test
    void 配置了authorization时带上请求头() throws Exception {
        properties.getVivo().setAuthorization("Bearer my-gateway-token");
        rebuild();
        server.enqueue(new MockResponse().setResponseCode(200));

        provider.send(device(), task());

        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer my-gateway-token");
    }

    @Test
    void 未配置authorization时不带请求头() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        provider.send(device(), task());

        assertThat(server.takeRequest(2, TimeUnit.SECONDS).getHeader("Authorization")).isNull();
    }

    // ==================== 不发送的前置条件 ====================

    @Test
    void 通道未启用时跳过_不发请求() {
        properties.getVivo().setEnabled(false);
        rebuild();

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void 适配器地址未配置时跳过_不发请求() {
        properties.getVivo().setEndpoint("");
        rebuild();

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void dryRun时跳过_不发请求() {
        properties.getVivo().setDryRun(true);
        rebuild();

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    /** 空 token 是 INVALID_TOKEN 而非 FAILED：它不该被重试，该让上层把设备失效掉。 */
    @Test
    void 空token直接判为无效_不发请求也不重试() {
        PushDevicePo d = device();
        d.setToken("");

        ProviderPushResult result = provider.send(d, task());

        assertThat(result.status()).isEqualTo(PushResultStatus.INVALID_TOKEN);
        assertThat(server.getRequestCount()).isZero();
    }

    // ==================== 对端返回什么 ====================

    @ParameterizedTest
    @ValueSource(ints = {200, 201, 202, 204})
    void 任意2xx都算已受理(int code) {
        server.enqueue(new MockResponse().setResponseCode(code));

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SENT);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 429, 500, 503})
    void 非2xx按失败处理并带上状态码与响应体(int code) {
        server.enqueue(new MockResponse().setResponseCode(code).setBody("boom-" + code));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("VIVO_HTTP_" + code);
        assertThat(result.errorMessage()).as("响应体要带回来，否则排查时只能看到一个状态码")
                .contains("boom-" + code);
    }

    /**
     * 410 = 适配器说这个 token 已废。必须区别于普通失败：
     * 普通失败会被重试，而对一个已废的 token 重试是纯浪费，还掩盖了「该把设备下线」这件事。
     */
    @Test
    void 适配器返回410时判为token失效_而不是普通失败() {
        server.enqueue(new MockResponse().setResponseCode(410).setBody("token expired"));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status())
                .as("410 被当成普通失败会一直重试一个已经废掉的 token")
                .isEqualTo(PushResultStatus.INVALID_TOKEN);
        assertThat(result.errorCode()).isEqualTo("VIVO_TOKEN_GONE");
    }

    // ==================== 异常不冒泡 ====================

    /** 适配器挂了/网络断了不能把异常抛给编排层——那会让整个任务的状态机走进异常分支。 */
    @Test
    void 连接失败按失败处理_不抛异常() throws IOException {
        server.shutdown(); // 端口没人监听

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("VIVO_ERROR");
    }

    @Test
    void 读超时按失败处理_不抛异常() {
        properties.getVivo().setReadTimeoutMs(1000); // 下限就是 1000ms
        rebuild();
        server.enqueue(new MockResponse().setResponseCode(200).setBody("ok")
                .setBodyDelay(3, TimeUnit.SECONDS)); // 空 body 没东西可延迟，必须给 body

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("VIVO_ERROR");
    }

    // ==================== enabled() ====================

    @Test
    void 地址没配就整条通道不可用() {
        properties.getVivo().setEndpoint("");
        rebuild();

        assertThat(provider.enabled())
                .as("宁可整条通道不可用，也不要发送时才一条条失败")
                .isFalse();
    }

    @Test
    void 启用且配了地址才可用() {
        assertThat(provider.enabled()).isTrue();
    }

    @Test
    void channel与配置一一对应() {
        assertThat(provider.channel()).isEqualTo(PushChannel.VIVO);
    }
}
