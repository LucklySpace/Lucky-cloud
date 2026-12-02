package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProviderException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 内置 HTTP 服务商的公共支撑：带超时的 JDK HttpClient + 各服务商签名所需的原语
 * （percent-encode / HMAC / SHA-256）。集中在此避免每家重复且口径不一。
 *
 * <p>刻意不引各厂商 SDK：五家 SDK 的传递依赖体积与版本冲突远大于这几段标准签名代码；
 * 签名算法均为厂商公开规范，正确性由单测向量锁定。</p>
 */
public final class HttpSmsSupport {

    private HttpSmsSupport() {
    }

    /** 文本类服务商前置校验：正文为空是确定性失败（模板只给了变量没给正文,重试也不会有正文）。 */
    public static String requireText(SmsMessage message, String provider) throws SmsProviderException {
        if (message.text() == null || message.text().isBlank()) {
            throw new SmsProviderException(provider + " 正文为空(该模板未配置 SMS 正文)", null, true);
        }
        return message.text();
    }

    /** 构造带连接超时的 HttpClient（每服务商一个实例复用，连接池由 JDK 管理）。 */
    public static HttpClient newClient(Duration connectTimeout) {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
    }

    /** 懒建 HttpClient 的持有器（服务商各持一份，首用时按当时超时配置构建）。 */
    public static final class LazyClient {
        private final Supplier<Duration> connectTimeout;
        private volatile HttpClient client;

        public LazyClient(Supplier<Duration> connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public HttpClient get() {
            HttpClient c = client;
            if (c == null) {
                synchronized (this) {
                    if (client == null) {
                        client = newClient(connectTimeout.get());
                    }
                    c = client;
                }
            }
            return c;
        }
    }

    /**
     * 发送请求并要求 2xx；非 2xx 时抛异常，消息含状态码与截断的响应体（不含凭证）。
     *
     * <p>错误分类集中在此：4xx（除 429）意味着请求本身有问题（参数/模板/凭证），
     * 重试不会自愈，标记 permanent；429/5xx/网络异常为暂时性，保持可重试。</p>
     */
    public static String expect2xx(HttpClient client, HttpRequest request, String provider)
            throws SmsProviderException {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status / 100 != 2) {
                boolean permanent = status / 100 == 4 && status != 429;
                throw new SmsProviderException(provider + " HTTP " + status
                        + ": " + truncate(response.body()), null, permanent);
            }
            return response.body();
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // ConnectException 等 message 常为 null:退化为异常类名,日志/死信里才看得出是「连不上」还是「超时」
            String reason = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            throw new SmsProviderException(provider + " 请求失败: " + reason, e);
        }
    }

    /** application/x-www-form-urlencoded 编码。 */
    public static String formEncode(Map<String, String> form) {
        return form.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                        + "=" + URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    /**
     * 阿里云 RPC 签名要求的 percent-encode（RFC 3986）：在 URLEncoder 基础上
     * {@code + → %20}、{@code * → %2A}、{@code %7E → ~}。
     */
    public static String aliyunPercentEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    public static String hmacSha1Base64(String secret, String data) {
        return Base64.getEncoder().encodeToString(hmac("HmacSHA1",
                secret.getBytes(StandardCharsets.UTF_8), data));
    }

    public static byte[] hmacSha256(byte[] key, String data) {
        return hmac("HmacSHA256", key, data);
    }

    public static String sha256Hex(String data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(data.getBytes(StandardCharsets.UTF_8));
            return toHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    public static HttpRequest.Builder request(String url, Duration readTimeout) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(readTimeout);
    }

    private static byte[] hmac(String algorithm, byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(key, algorithm));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(algorithm + " 计算失败", e);
        }
    }

    private static String truncate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() <= 300 ? body : body.substring(0, 300) + "...";
    }
}
