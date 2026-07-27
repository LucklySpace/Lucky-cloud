package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.sms.SmsChannel.SmsChannelException;
import com.xy.lucky.auth.sms.SmsChannel.SmsRequest;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 短信渠道路由：号码归一化 → 泳道选择（国内/国际）→ 渠道链按序故障转移。
 *
 * <p><b>归一化</b>：接受 {@code 13800138000}（裸号，按 default-country-code 补 +86）、
 * {@code +8613800138000}、{@code 008613800138000} 三种输入，统一为 E.164；
 * 国家码 == default-country-code 走国内链，否则国际链。刻意不引 libphonenumber——
 * 泳道判定只需「是否本国号码」这一个比特，前缀匹配即足够严谨，无需 30MB 元数据库。
 *
 * <p><b>故障转移</b>：链上渠道依序尝试（未配置凭证的自动跳过），任一成功即返回；
 * 单渠道失败记告警继续下一个。真实渠道全部不可用时，若 console 渠道显式开启则兜底到它
 * （dev 便利），否则抛异常由上游转「发送失败」。渠道链与凭证支持 im-system 后台（DB）
 * 热管理，见 {@link SmsRuntimeConfig}。
 */
@Slf4j
@Component
public class SmsChannelRouter {

    private final SmsRuntimeConfig config;
    private final Map<String, SmsChannel> channelsByName;

    public SmsChannelRouter(SmsRuntimeConfig config, List<SmsChannel> channels) {
        this.config = config;
        this.channelsByName = channels.stream().collect(Collectors.toMap(
                SmsChannel::name, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @PostConstruct
    void logAvailableChannels() {
        String configured = channelsByName.values().stream()
                .filter(SmsChannel::isConfigured)
                .map(SmsChannel::name)
                .collect(Collectors.joining(","));
        log.info("短信渠道就绪: 已注册=[{}], 凭证可用=[{}], 国内链={}, 国际链={}",
                String.join(",", channelsByName.keySet()),
                configured, config.domesticRoute(), config.internationalRoute());
    }

    /**
     * 发送验证码（带故障转移）。
     *
     * @throws SmsChannelException 无可用渠道或全部渠道失败
     */
    public void send(String rawPhone, String code, long validMinutes) throws SmsChannelException {
        Normalized n = normalize(rawPhone, config.defaultCountryCode());
        List<String> chain = n.domestic() ? config.domesticRoute() : config.internationalRoute();
        SmsRequest request = new SmsRequest(n.e164(), n.national(), n.countryCode(), code, validMinutes);

        List<SmsChannel> candidates = new ArrayList<>();
        for (String name : chain) {
            SmsChannel channel = channelsByName.get(name);
            if (channel == null) {
                log.warn("路由链引用了未注册的短信渠道: {}", name);
            } else if (channel.isConfigured()) {
                candidates.add(channel);
            }
        }
        // console 兜底:仅当真实渠道全不可用且显式开启,避免生产误配时验证码只进日志
        if (candidates.isEmpty()) {
            SmsChannel console = channelsByName.get("console");
            if (console != null && console.isConfigured()) {
                candidates.add(console);
            }
        }
        if (candidates.isEmpty()) {
            throw new SmsChannelException("无可用短信渠道(泳道=" + (n.domestic() ? "domestic" : "international")
                    + ", 链=" + chain + "),请在 im-system 后台或 yml 配置渠道凭证");
        }

        SmsChannelException last = null;
        for (SmsChannel channel : candidates) {
            try {
                channel.send(request);
                log.info("短信已发出: channel={}, lane={}", channel.name(), n.domestic() ? "domestic" : "international");
                return;
            } catch (SmsChannelException e) {
                last = e;
                log.warn("短信渠道失败,转下一渠道: channel={}, reason={}", channel.name(), e.getMessage());
            }
        }
        throw new SmsChannelException("全部短信渠道失败(尝试 " + candidates.size() + " 个): "
                + (last != null ? last.getMessage() : ""), last);
    }

    /**
     * 号码归一化结果。
     *
     * @param e164        +国家码+号码
     * @param national    去国家码本地号
     * @param countryCode 国家码（不含 +）
     * @param domestic    是否本国泳道
     */
    record Normalized(String e164, String national, String countryCode, boolean domestic) {
    }

    /** 纯函数，供单测。非法字符仅剔除常见分隔（空格/横线/括号）。 */
    static Normalized normalize(String rawPhone, String defaultCountryCode) {
        String phone = rawPhone == null ? "" : rawPhone.replaceAll("[\\s\\-()]", "");
        if (!StringUtils.hasText(phone)) {
            throw new IllegalArgumentException("手机号为空");
        }
        if (phone.startsWith("00")) { // 国际长途前缀写法 → +
            phone = "+" + phone.substring(2);
        }
        if (phone.startsWith("+")) {
            String digits = phone.substring(1);
            if (digits.startsWith(defaultCountryCode)) {
                return new Normalized(phone, digits.substring(defaultCountryCode.length()), defaultCountryCode, true);
            }
            // 非本国:泳道判定只需「非本国」这一事实,国家码精确切分交给国际渠道(它们只用 E.164)
            return new Normalized(phone, digits, "", false);
        }
        // 裸号:按默认国家码归一(现网存量输入形态)
        return new Normalized("+" + defaultCountryCode + phone, phone, defaultCountryCode, true);
    }
}
