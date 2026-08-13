package com.xy.lucky.push.provider;

import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 经**自建适配器网关**投递的通道（vivo / OPPO / 魅族 / 荣耀 / Web Push）。
 *
 * <h3>这不是厂商直连</h3>
 *
 * 本类<b>不实现任何厂商协议</b>，它只做一件事：把统一格式的推送 POST 给你配置的
 * {@code endpoint}，由**你自己的适配器**去翻译成对应厂商的协议。
 *
 * <p>之所以不直连：这些厂商各说各话，且都不是"填个 URL 和 Authorization 就能发"——
 * vivo 要先用 appId/appKey/appSecret 签名换 {@code authToken}、body 用 {@code regId}/{@code notifyType}；
 * OPPO 走 {@code auth_token} 头；Web Push 根本不是 JSON-over-HTTP，而是 VAPID + 加密载荷。
 * 与其在这里塞五套半吊子协议，不如把边界划清楚：**协议差异归适配器，本模块只管统一契约**。
 *
 * <h3>适配器契约（你要实现的就是这个）</h3>
 *
 * {@code POST {endpoint}}，{@code Content-Type: application/json}；
 * 若配了 {@code authorization} 则原样带上 {@code Authorization} 头（用于你自己网关的鉴权，
 * <b>不是</b>厂商的鉴权）。请求体：
 *
 * <pre>{@code
 * {
 *   "channel":      "VIVO",        // 目标厂商，适配器据此路由
 *   "token":        "...",         // 设备 token（厂商的 regId / endpoint 等）
 *   "title":        "...",
 *   "body":         "...",
 *   "silent":       false,         // true = 静默消息，不弹通知
 *   "highPriority": true,
 *   "ttlSeconds":   3600,
 *   "collapseKey":  "...",         // 同 key 的消息可被覆盖
 *   "data":         { ... }        // 业务透传字段
 * }
 * }</pre>
 *
 * 响应：<b>2xx 视为已受理</b>；其余状态码一律按失败处理，响应体进 {@code errorMessage} 便于排查。
 * 适配器若判定 token 已失效，应返回 {@code 410 Gone}——本模块据此把设备置为失效、不再重推
 * （见 {@link #send}）。
 */
@Slf4j
public abstract class AdapterHttpPushProvider implements PushProvider {

    /** 适配器用来表达「这个 token 已经废了，别再推」的状态码。 */
    private static final int TOKEN_GONE = 410;

    private final PushChannel channel;
    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private final RestClient restClient;

    protected AdapterHttpPushProvider(PushChannel channel,
                                      PushProperties.Provider properties,
                                      PushPayloadFactory payloadFactory,
                                      RestClient.Builder restClientBuilder) {
        this.channel = channel;
        this.properties = properties;
        this.payloadFactory = payloadFactory;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(Duration.ofMillis(Math.max(1000, properties.getConnectTimeoutMs())))
                .withReadTimeout(Duration.ofMillis(Math.max(1000, properties.getReadTimeoutMs())));
        this.restClient = restClientBuilder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public PushChannel channel() {
        return channel;
    }

    /** 适配器地址没配就等于没接：宁可整条通道不可用，也不要在发送时才一条条失败。 */
    @Override
    public boolean enabled() {
        return properties.isEnabled() && StringUtils.hasText(properties.getEndpoint());
    }

    @Override
    public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
        if (!properties.isEnabled()) {
            return ProviderPushResult.skipped(channel + " 未启用");
        }
        if (!StringUtils.hasText(properties.getEndpoint())) {
            return ProviderPushResult.skipped(channel + " 适配器 endpoint 未配置");
        }
        if (!StringUtils.hasText(device.getToken())) {
            return ProviderPushResult.invalidToken("EMPTY_TOKEN", channel + " token is empty");
        }
        if (properties.isDryRun()) {
            return ProviderPushResult.skipped(channel + " dry-run enabled");
        }
        try {
            PushMessagePayload payload = payloadFactory.build(task, device);
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(properties.getEndpoint())
                    .contentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(properties.getAuthorization())) {
                request.header("Authorization", properties.getAuthorization());
            }
            try {
                request.body(buildBody(device, payload))
                        .retrieve()
                        .body(byte[].class);
                return ProviderPushResult.sent(null);
            } catch (RestClientResponseException e) {
                String body = e.getResponseBodyAsString();
                // 410 = 适配器告诉我们 token 已废。必须区别于普通失败：普通失败会重试，
                // 而对一个已废的 token 重试是纯浪费，且掩盖了「该把设备下线」这件事。
                if (e.getStatusCode().value() == TOKEN_GONE) {
                    return ProviderPushResult.invalidToken(channel + "_TOKEN_GONE", body);
                }
                return ProviderPushResult.failed(channel + "_HTTP_" + e.getStatusCode().value(), body);
            }
        } catch (Exception e) {
            log.warn("{} 适配器推送失败: taskId={}, deviceId={}, err={}",
                    channel, task.getTaskId(), device.getDeviceId(), e.getMessage());
            return ProviderPushResult.failed(channel + "_ERROR", e.getMessage());
        }
    }

    /**
     * 构造适配器契约的请求体（见类注释）。
     *
     * <p>不再下发 appId/appKey：厂商凭据属于**适配器**，本模块既不该知道也不该转发它们——
     * 早先的版本把它们塞进 body，既没有哪个厂商认，也让人误以为这里是直连。</p>
     */
    protected Map<String, Object> buildBody(PushDevicePo device, PushMessagePayload payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channel", channel.name());
        body.put("token", device.getToken());
        body.put("title", payload.title());
        body.put("body", payload.body());
        body.put("silent", payload.silent());
        body.put("highPriority", payload.highPriority());
        body.put("ttlSeconds", payload.ttlSeconds());
        body.put("collapseKey", payload.collapseKey());
        body.put("data", payload.data());
        return body;
    }
}
