package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * APNs 通道的请求构造与响应处理。
 *
 * <p>用 MockWebServer 起真 HTTP 并**当场生成一把 EC P-256 私钥**签 JWT——APNs 的鉴权就是
 * ES256 签名的 provider token，把它打桩掉就等于没验鉴权这条最容易错的路径。</p>
 */
class ApnsPushProviderTest {

    private MockWebServer server;
    private PushProperties properties;
    private PushPayloadFactory payloadFactory;
    private ApnsPushProvider provider;

    /** 现造一把 P-256 私钥（APNs 要求 ES256），转成 PKCS#8 PEM 喂给 authKeyContent。 */
    private static String generateEcPrivateKeyPem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        String base64 = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----";
    }

    private void rebuild() {
        provider = new ApnsPushProvider(properties, payloadFactory, new ObjectMapper());
    }

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();

        PushTemplateMapper templateMapper = mock(PushTemplateMapper.class);
        PushPreferenceMapper preferenceMapper = mock(PushPreferenceMapper.class);
        when(templateMapper.selectOne(any())).thenReturn(null);
        when(preferenceMapper.selectOne(any())).thenReturn(null);
        payloadFactory = new PushPayloadFactory(new ObjectMapper(), templateMapper, preferenceMapper);

        properties = new PushProperties();
        PushProperties.Provider apns = properties.getApns();
        apns.setEnabled(true);
        apns.setTeamId("TEAM123456");
        apns.setKeyId("KEY1234567");
        apns.setBundleId("com.lucky.im");
        apns.setAuthKeyContent(generateEcPrivateKeyPem());
        // endpoint 一配就顶掉 production/sandbox 的默认地址，把请求引到 MockWebServer
        apns.setEndpoint(server.url("").toString().replaceAll("/$", ""));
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
        d.setChannel(PushChannel.APNS.name());
        d.setToken("0123456789abcdef0123456789abcdef");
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

    /** APNs 用 problem+json 表达错误：{"reason":"..."}。 */
    private static MockResponse apnsError(int code, String reason) {
        return new MockResponse().setResponseCode(code).setBody("{\"reason\":\"" + reason + "\"}");
    }

    // ==================== 请求构造 ====================

    @Test
    void 请求打到设备token对应的路径并带齐APNs头() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("apns-id", "apns-123"));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.SENT);
        assertThat(result.providerMessageId()).isEqualTo("apns-123");

        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/3/device/0123456789abcdef0123456789abcdef");
        assertThat(request.getHeader("apns-topic")).isEqualTo("com.lucky.im");
        assertThat(request.getHeader("apns-push-type")).isEqualTo("alert");
        assertThat(request.getHeader("apns-expiration")).isNotNull();
        // provider token 必须是 ES256 签的 JWT（三段）
        String auth = request.getHeader("authorization");
        assertThat(auth).startsWith("bearer ");
        assertThat(auth.substring("bearer ".length()).split("\\.")).hasSize(3);
    }

    @Test
    void 普通消息按alert结构发_并带上sound() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        provider.send(device(), task());

        JsonNode body = new ObjectMapper()
                .readTree(server.takeRequest(2, TimeUnit.SECONDS).getBody().readUtf8());
        JsonNode aps = body.get("aps");
        assertThat(aps.get("alert").get("title").asText()).isEqualTo("标题");
        assertThat(aps.get("alert").get("body").asText()).isEqualTo("正文");
        assertThat(aps.get("sound").asText()).isEqualTo("default");
        assertThat(body.has("lucky")).as("业务透传字段").isTrue();
    }

    @Test
    void 高优先级消息的apns_priority为10() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        provider.send(device(), task());

        assertThat(server.takeRequest(2, TimeUnit.SECONDS).getHeader("apns-priority"))
                .isEqualTo("10");
    }

    /** endpoint 没配时才按 production 开关选苹果的正式/沙箱地址。 */
    @Test
    void 未配endpoint时按production开关选择苹果地址() {
        properties.getApns().setEndpoint("");
        properties.getApns().setProduction(true);
        rebuild();

        // 打不通真实苹果地址，但至少证明它没有把请求发到 MockWebServer
        provider.send(device(), task());
        assertThat(server.getRequestCount()).isZero();
    }

    // ==================== 不发送的前置条件 ====================

    @Test
    void 凭证不完整时跳过_不发请求() {
        properties.getApns().setTeamId("");
        rebuild();

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void 缺topic时跳过_不发请求() {
        properties.getApns().setBundleId("");
        properties.getApns().setTopic("");
        rebuild();

        assertThat(provider.enabled()).isFalse();
        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void dryRun时跳过_不发请求() {
        properties.getApns().setDryRun(true);
        rebuild();

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.SKIPPED);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void 空token判为无效_不发请求() {
        PushDevicePo d = device();
        d.setToken("");

        assertThat(provider.send(d, task()).status()).isEqualTo(PushResultStatus.INVALID_TOKEN);
        assertThat(server.getRequestCount()).isZero();
    }

    // ==================== 苹果返回什么 ====================

    /** 苹果文档明确要求：收到这些就别再往这个 token 发了。 */
    @ParameterizedTest
    @ValueSource(strings = {"BadDeviceToken", "Unregistered"})
    void 苹果文档化的失效原因判为token失效(String reason) {
        server.enqueue(apnsError(400, reason));

        assertThat(provider.send(device(), task()).status())
                .isEqualTo(PushResultStatus.INVALID_TOKEN);
    }

    @Test
    void 状态码410判为token失效() {
        server.enqueue(apnsError(410, "Unregistered"));

        assertThat(provider.send(device(), task()).status())
                .isEqualTo(PushResultStatus.INVALID_TOKEN);
    }

    /**
     * {@code DeviceTokenNotForTopic} = token 与 apns-topic 不匹配。
     *
     * <p><b>这大概率是我们自己 bundleId 配错了</b>，不是用户的 token 坏了。判失效就意味着：
     * 一个配置笔误 → 所有设备统统命中 → <b>整个装机量被永久禁死</b>，只能等用户重装重新注册。</p>
     *
     * <p>苹果自己的「Handling Notification Responses」也只把 BadDeviceToken / Unregistered
     * 列为「停止发送」，并不包含它。判成普通失败的话：配置错了就是全量重试失败，
     * 看监控就能发现、改回来即可——代价天差地别。</p>
     */
    @Test
    void topic不匹配按普通失败处理_不能把设备永久禁死() {
        server.enqueue(apnsError(400, "DeviceTokenNotForTopic"));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status())
                .as("这多半是 bundleId 配错；判失效会让一个笔误永久禁死全部设备")
                .isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("DeviceTokenNotForTopic");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "PayloadTooLarge",       // 我们的问题
            "TooManyRequests",       // 限流，重试即可
            "InternalServerError",   // 苹果抖动
            "ExpiredProviderToken",  // 我们的 JWT 过期，与设备无关
            "InvalidProviderToken",  // 我们的凭证问题
            "BadTopic",              // 我们的配置问题
    })
    void 其它原因按普通失败处理(String reason) {
        server.enqueue(apnsError(400, reason));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status())
                .as("「%s」不是用户 token 的问题，禁用设备属于误伤", reason)
                .isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo(reason);
    }

    @Test
    void 响应体不是json时不炸() {
        server.enqueue(new MockResponse().setResponseCode(503).setBody("<html>gateway</html>"));

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("APNS_HTTP_ERROR");
    }

    // ==================== 异常不冒泡 ====================

    @Test
    void 连接失败按失败处理_不抛异常() throws IOException {
        server.shutdown();

        ProviderPushResult result = provider.send(device(), task());

        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo("APNS_ERROR");
    }

    @Test
    void 私钥非法时按失败处理_不抛异常() {
        properties.getApns().setAuthKeyContent("-----BEGIN PRIVATE KEY-----\nbm90LWEta2V5\n-----END PRIVATE KEY-----");
        rebuild();
        server.enqueue(new MockResponse().setResponseCode(200));

        assertThat(provider.send(device(), task()).status()).isEqualTo(PushResultStatus.FAILED);
    }

    // ==================== VoIP ====================

    @Test
    void voip通道自动补topic后缀并用voip推送类型() throws Exception {
        PushProperties.Provider voip = properties.getApnsVoip();
        voip.setEnabled(true);
        voip.setTeamId("TEAM123456");
        voip.setKeyId("KEY1234567");
        voip.setBundleId("com.lucky.im");
        voip.setAuthKeyContent(properties.getApns().getAuthKeyContent());
        voip.setEndpoint(server.url("").toString().replaceAll("/$", ""));
        ApnsVoipPushProvider voipProvider =
                new ApnsVoipPushProvider(properties, payloadFactory, new ObjectMapper());
        server.enqueue(new MockResponse().setResponseCode(200));

        PushDevicePo d = device();
        d.setChannel(PushChannel.APNS_VOIP.name());
        voipProvider.send(d, task());

        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request.getHeader("apns-topic"))
                .as("VoIP 的 topic 必须是 bundleId.voip")
                .isEqualTo("com.lucky.im.voip");
        assertThat(request.getHeader("apns-push-type")).isEqualTo("voip");
    }
}
