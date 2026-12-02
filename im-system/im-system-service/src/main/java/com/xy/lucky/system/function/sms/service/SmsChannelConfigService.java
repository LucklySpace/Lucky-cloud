package com.xy.lucky.system.function.sms.service;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.service.ImConfigAdminService;
import com.xy.lucky.system.function.notify.NotificationAdminClient;
import com.xy.lucky.system.function.sms.dto.SmsChannelConfigDto;
import com.xy.lucky.system.function.sms.dto.SmsChannelConfigDto.Config;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 短信渠道结构化配置：把 im_config {@code sms.channels}（im-push 消费的 JSON）暴露成类型化读写，
 * 对齐主流短信控制台的「服务商/路由配置页」——后台不用手写 JSON。
 *
 * <p>安全：密钥只写不读（回显掩码；保存时留空/掩码 = 沿用已存值）。校验：路由链只能引用已知服务商，
 * console 只作兜底不得进链；国家码为数字。保存经 {@link ImConfigAdminService#update} 落库并发布 Redis 快照，
 * im-push 30s 内生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsChannelConfigService {

    static final String CONFIG_KEY = "sms.channels";
    /** 与 im-push SmsProvider.name() 一致；im-push 在线时以其实时注册表为准。 */
    static final List<String> KNOWN_PROVIDERS = List.of("aliyun", "tencent", "twilio", "vonage", "generic-http", "console");

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final ImConfigAdminService imConfigAdminService;
    private final NotificationAdminClient notificationAdminClient;

    public SmsChannelConfigDto.View view() {
        Config stored = load();
        var status = notificationAdminClient.smsStatus();
        List<String> known = status.map(s -> s.getProviders().stream().map(p -> p.getName()).toList())
                .filter(l -> !l.isEmpty()).orElse(KNOWN_PROVIDERS);
        return new SmsChannelConfigDto.View(mask(stored), status.orElse(null), status.isPresent(), known);
    }

    /** 保存：密钥留空/掩码沿用已存值；校验后整体写回并发布。 */
    public SmsChannelConfigDto.View save(Config incoming) {
        Config merged = incoming == null ? new Config() : incoming;
        Config stored = load();
        keepSecrets(merged, stored);
        validate(merged);
        String json = toJson(merged);
        imConfigAdminService.update(new ImConfigRequest(CONFIG_KEY, null, json, null, null, null));
        log.info("event=system.sms action=save-channels status=ok domestic={} international={}",
                merged.getRoutes() == null ? null : merged.getRoutes().getDomestic(),
                merged.getRoutes() == null ? null : merged.getRoutes().getInternational());
        return view();
    }

    // ==================== 读写 ====================

    private Config load() {
        Optional<ImConfigVo> row = imConfigAdminService.list().stream()
                .filter(c -> CONFIG_KEY.equals(c.configKey())).findFirst();
        String json = row.map(ImConfigVo::configValue).orElse(null);
        if (!StringUtils.hasText(json) || "{}".equals(json.trim())) {
            return new Config();
        }
        try {
            return MAPPER.readValue(json, Config.class);
        } catch (Exception e) {
            // 已存 JSON 形状不合当前契约（如旧版 templateCode 字段）：按空配置展示，保存即按新形状覆盖
            log.warn("event=system.sms action=load-channels status=unparsable err={}", e.getMessage());
            return new Config();
        }
    }

    private static String toJson(Config config) {
        try {
            return MAPPER.writeValueAsString(config);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配置序列化失败: " + e.getMessage());
        }
    }

    // ==================== 密钥 write-only ====================

    /** 回显：有密钥 → 掩码，无 → null。 */
    static Config mask(Config c) {
        if (c.getAliyun() != null) {
            c.getAliyun().setAccessKeySecret(maskOf(c.getAliyun().getAccessKeySecret()));
        }
        if (c.getTencent() != null) {
            c.getTencent().setSecretKey(maskOf(c.getTencent().getSecretKey()));
        }
        if (c.getTwilio() != null) {
            c.getTwilio().setAuthToken(maskOf(c.getTwilio().getAuthToken()));
        }
        if (c.getVonage() != null) {
            c.getVonage().setApiSecret(maskOf(c.getVonage().getApiSecret()));
        }
        if (c.getGenericHttp() != null) {
            c.getGenericHttp().setApiKey(maskOf(c.getGenericHttp().getApiKey()));
        }
        return c;
    }

    /** 保存：密钥留空或等于掩码 → 沿用已存值。 */
    static void keepSecrets(Config incoming, Config stored) {
        keep(incoming.getAliyun(), stored.getAliyun(),
                SmsChannelConfigDto.Aliyun::getAccessKeySecret, SmsChannelConfigDto.Aliyun::setAccessKeySecret);
        keep(incoming.getTencent(), stored.getTencent(),
                SmsChannelConfigDto.Tencent::getSecretKey, SmsChannelConfigDto.Tencent::setSecretKey);
        keep(incoming.getTwilio(), stored.getTwilio(),
                SmsChannelConfigDto.Twilio::getAuthToken, SmsChannelConfigDto.Twilio::setAuthToken);
        keep(incoming.getVonage(), stored.getVonage(),
                SmsChannelConfigDto.Vonage::getApiSecret, SmsChannelConfigDto.Vonage::setApiSecret);
        keep(incoming.getGenericHttp(), stored.getGenericHttp(),
                SmsChannelConfigDto.GenericHttp::getApiKey, SmsChannelConfigDto.GenericHttp::setApiKey);
    }

    private static <T> void keep(T incoming, T stored, Function<T, String> getter, java.util.function.BiConsumer<T, String> setter) {
        if (incoming == null) {
            return;
        }
        String value = getter.apply(incoming);
        if (!StringUtils.hasText(value) || SmsChannelConfigDto.SECRET_MASK.equals(value)) {
            setter.accept(incoming, stored == null ? null : getter.apply(stored));
        }
    }

    private static String maskOf(String secret) {
        return StringUtils.hasText(secret) ? SmsChannelConfigDto.SECRET_MASK : null;
    }

    // ==================== 校验 ====================

    static void validate(Config c) {
        if (StringUtils.hasText(c.getDefaultCountryCode()) && !c.getDefaultCountryCode().matches("\\d{1,4}")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "默认国家码须为 1-4 位数字: " + c.getDefaultCountryCode());
        }
        if (c.getRoutes() != null) {
            validateRoute("国内", c.getRoutes().getDomestic());
            validateRoute("国际", c.getRoutes().getInternational());
        }
        if (c.getTencent() != null && c.getTencent().getTemplates() != null) {
            c.getTencent().getTemplates().forEach((code, t) -> {
                if (t != null && StringUtils.hasText(t.getId()) && (t.getParams() == null || t.getParams().isEmpty())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR,
                            "腾讯云模板 " + code + " 须给出参数变量顺序 params（如 [code, minutes]）");
                }
            });
        }
    }

    private static void validateRoute(String lane, List<String> chain) {
        if (chain == null) {
            return;
        }
        Set<String> known = Set.copyOf(KNOWN_PROVIDERS);
        for (String name : chain) {
            if (!known.contains(name)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, lane + "链引用了未知服务商: " + name);
            }
            if ("console".equals(name)) {
                throw new BusinessException(ResultCode.PARAM_ERROR,
                        lane + "链不得包含 console（它只在真实服务商全不可用且显式开启时兜底）");
            }
        }
    }

    /** 供单测/其它模块复用：把校验器暴露为 Consumer。 */
    static Consumer<Config> validator() {
        return SmsChannelConfigService::validate;
    }
}
