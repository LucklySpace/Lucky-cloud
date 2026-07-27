package com.xy.lucky.auth.sms.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.auth.sms.SmsChannel;
import com.xy.lucky.auth.sms.SmsChannelProperties;
import com.xy.lucky.auth.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.aliyunPercentEncode;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.expect2xx;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.hmacSha1Base64;

/**
 * 阿里云短信（dysmsapi，SendSms 2017-05-25）。国内主流渠道。
 *
 * <p>RPC 风格 HMAC-SHA1 签名（阿里云公开规范）：参数按 key 排序 → percent-encode 拼
 * canonicalized query → {@code GET&%2F&encode(query)} 作 StringToSign → HMAC-SHA1(secret+"&")。
 * 签名纯函数抽出为 {@link #signedQuery} 供单测锁定。
 *
 * <p>模板参数固定 {@code {"code": 验证码}}——阿里云验证码模板的通用形态；有效期写在模板文案里。
 * 响应体 {@code Code=="OK"} 才算成功（HTTP 200 但业务码非 OK 属服务商拒绝，同样转下一渠道）。
 */
@Component
@RequiredArgsConstructor
public class AliyunSmsChannel implements SmsChannel {

    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile HttpClient client;

    @Override
    public String name() {
        return "aliyun";
    }

    @Override
    public boolean isConfigured() {
        SmsChannelProperties.Aliyun cfg = config.aliyun();
        return StringUtils.hasText(cfg.getAccessKeyId())
                && StringUtils.hasText(cfg.getAccessKeySecret())
                && StringUtils.hasText(cfg.getSignName())
                && StringUtils.hasText(cfg.getTemplateCode());
    }

    @Override
    public void send(SmsRequest request) throws SmsChannelException {
        SmsChannelProperties.Aliyun cfg = config.aliyun();
        Map<String, String> params = new TreeMap<>();
        params.put("Action", "SendSms");
        params.put("Version", "2017-05-25");
        params.put("Format", "JSON");
        params.put("RegionId", "cn-hangzhou");
        params.put("PhoneNumbers", request.nationalPhone());
        params.put("SignName", cfg.getSignName());
        params.put("TemplateCode", cfg.getTemplateCode());
        params.put("TemplateParam", "{\"code\":\"" + request.code() + "\"}");
        params.put("AccessKeyId", cfg.getAccessKeyId());
        params.put("SignatureMethod", "HMAC-SHA1");
        params.put("SignatureVersion", "1.0");
        params.put("SignatureNonce", UUID.randomUUID().toString());
        params.put("Timestamp", ZonedDateTime.now(ZoneOffset.UTC).format(ISO_UTC));

        String query = signedQuery(params, cfg.getAccessKeySecret());
        HttpRequest httpRequest = HttpSmsSupport
                .request(cfg.getEndpoint() + "/?" + query, config.readTimeout())
                .GET()
                .build();
        String body = expect2xx(client(), httpRequest, name());
        try {
            JsonNode node = objectMapper.readTree(body);
            String code = node.path("Code").asText();
            if (!"OK".equals(code)) {
                throw new SmsChannelException("aliyun 拒绝: " + code + " " + node.path("Message").asText());
            }
        } catch (SmsChannelException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsChannelException("aliyun 响应解析失败", e);
        }
    }

    /**
     * 生成带 Signature 的最终 query（阿里云 RPC 签名规范）。纯函数，供单测。
     *
     * @param sortedParams 已按 key 字典序排序的业务参数（TreeMap）
     */
    static String signedQuery(Map<String, String> sortedParams, String accessKeySecret) {
        String canonicalized = sortedParams.entrySet().stream()
                .map(e -> aliyunPercentEncode(e.getKey()) + "=" + aliyunPercentEncode(e.getValue()))
                .collect(Collectors.joining("&"));
        String stringToSign = "GET&" + aliyunPercentEncode("/") + "&" + aliyunPercentEncode(canonicalized);
        String signature = hmacSha1Base64(accessKeySecret + "&", stringToSign);
        return "Signature=" + aliyunPercentEncode(signature) + "&" + canonicalized;
    }

    private HttpClient client() {
        HttpClient c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    client = HttpSmsSupport.newClient(config.connectTimeout());
                }
                c = client;
            }
        }
        return c;
    }
}
