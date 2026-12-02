package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsChannelProperties;
import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProvider;
import com.xy.lucky.push.notify.channel.sms.SmsProviderException;
import com.xy.lucky.push.notify.channel.sms.SmsRuntimeConfig;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpRequest;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.aliyunPercentEncode;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.expect2xx;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.hmacSha1Base64;

/**
 * 阿里云短信（dysmsapi，SendSms 2017-05-25）。国内主流服务商。
 *
 * <p>RPC 风格 HMAC-SHA1 签名（阿里云公开规范）：参数按 key 排序 → percent-encode 拼
 * canonicalized query → {@code GET&%2F&encode(query)} 作 StringToSign → HMAC-SHA1(secret+"&")。
 * 签名纯函数抽出为 {@link #signedQuery} 供单测锁定。
 *
 * <p>阿里云要求报备模板，正文不可自由发：通知模板 code 经 {@code aliyun.templates} 映射为阿里云模板 code，
 * {@code TemplateParam} = 通知变量的 JSON（{"code":"123456","minutes":"5"}）。缺映射视为本服务商对该模板
 * 的确定性失败（permanent，转链上下一家）。响应体 {@code Code=="OK"} 才算成功。</p>
 */
@Component
public class AliyunSmsProvider implements SmsProvider {

    public static final String NAME = "aliyun";

    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpSmsSupport.LazyClient client;

    public AliyunSmsProvider(SmsRuntimeConfig config) {
        this.config = config;
        this.client = new HttpSmsSupport.LazyClient(config::connectTimeout);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        SmsChannelProperties.Aliyun cfg = config.aliyun();
        return StringUtils.hasText(cfg.getAccessKeyId())
                && StringUtils.hasText(cfg.getAccessKeySecret())
                && StringUtils.hasText(cfg.getSignName())
                && cfg.getTemplates().values().stream().anyMatch(StringUtils::hasText);
    }

    @Override
    public void send(SmsMessage message) throws SmsProviderException {
        SmsChannelProperties.Aliyun cfg = config.aliyun();
        String templateCode = cfg.getTemplates().get(message.templateCode());
        if (!StringUtils.hasText(templateCode)) {
            throw new SmsProviderException("aliyun 未配置模板映射: " + message.templateCode(), null, true);
        }
        String templateParam;
        try {
            templateParam = objectMapper.writeValueAsString(message.variables());
        } catch (Exception e) {
            throw new SmsProviderException("aliyun 模板参数序列化失败", e, true);
        }
        Map<String, String> params = new TreeMap<>();
        params.put("Action", "SendSms");
        params.put("Version", "2017-05-25");
        params.put("Format", "JSON");
        params.put("RegionId", "cn-hangzhou");
        params.put("PhoneNumbers", message.nationalPhone());
        params.put("SignName", cfg.getSignName());
        params.put("TemplateCode", templateCode);
        params.put("TemplateParam", templateParam);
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
        String body = expect2xx(client.get(), httpRequest, name());
        try {
            JsonNode node = objectMapper.readTree(body);
            String code = node.path("Code").asText();
            if (!"OK".equals(code)) {
                throw new SmsProviderException("aliyun 拒绝: " + code + " " + node.path("Message").asText());
            }
        } catch (SmsProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsProviderException("aliyun 响应解析失败", e);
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
}
