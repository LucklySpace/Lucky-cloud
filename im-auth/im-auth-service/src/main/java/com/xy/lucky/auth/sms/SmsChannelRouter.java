package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.sms.SmsChannel.SmsChannelException;
import com.xy.lucky.auth.sms.SmsChannel.SmsRequest;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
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
    private final ResilientCallExecutor resilientCallExecutor;
    private final Map<String, SmsChannel> channelsByName;

    public SmsChannelRouter(SmsRuntimeConfig config,
                            ResilientCallExecutor resilientCallExecutor,
                            List<SmsChannel> channels) {
        this.config = config;
        this.resilientCallExecutor = resilientCallExecutor;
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
     * 发送验证码（带故障转移、隔离舱与熔断跳过）。
     *
     * <p>熔断中的渠道直接跳过；若配置齐全的渠道全部处于熔断或隔离舱已满，抛暂时性异常
     * 交由后台投递退避重试。半开探测及指标由 Resilience4j 统一管理。
     *
     * @return 成功发出的渠道名（供审计记录「哪个渠道发的」）
     * @throws SmsChannelException 无可用渠道或全部渠道失败；{@code isPermanent()} 为 true
     *                             表示所有尝试均为确定性失败（重试同链无意义）
     */
    public String send(String rawPhone, String code, long validMinutes) throws SmsChannelException {
        Normalized n = normalize(rawPhone, config.defaultCountryCode());
        List<String> chain = n.domestic() ? config.domesticRoute() : config.internationalRoute();
        SmsRequest request = new SmsRequest(n.e164(), n.national(), n.countryCode(), code, validMinutes);

        List<SmsChannel> configured = new ArrayList<>();
        for (String name : chain) {
            SmsChannel channel = channelsByName.get(name);
            if (channel == null) {
                log.warn("路由链引用了未注册的短信渠道: {}", name);
            } else if (channel.isConfigured()) {
                configured.add(channel);
            }
        }
        // console 兜底:仅当真实渠道全不可用且显式开启,避免生产误配时验证码只进日志
        if (configured.isEmpty()) {
            SmsChannel console = channelsByName.get("console");
            if (console != null && console.isConfigured()) {
                configured.add(console);
            }
        }
        if (configured.isEmpty()) {
            throw new SmsChannelException("无可用短信渠道(泳道=" + (n.domestic() ? "domestic" : "international")
                    + ", 链=" + chain + "),请在 im-system 后台或 yml 配置渠道凭证");
        }

        SmsChannelException last = null;
        boolean allPermanent = true;
        for (SmsChannel channel : configured) {
            try {
                resilientCallExecutor.execute(resilienceName(channel), () -> {
                    channel.send(request);
                    return null;
                });
                log.info("短信已发出: channel={}, lane={}", channel.name(), n.domestic() ? "domestic" : "international");
                return channel.name();
            } catch (SmsChannelException e) {
                last = e;
                allPermanent &= e.isPermanent();
                log.warn("短信渠道失败,转下一渠道: channel={}, permanent={}, reason={}",
                        channel.name(), e.isPermanent(), e.getMessage());
            } catch (CallNotPermittedException | BulkheadFullException e) {
                last = new SmsChannelException(channel.name() + " 暂时不可用: " + e.getClass().getSimpleName(), e);
                allPermanent = false;
                log.warn("短信渠道被韧性策略拒绝,转下一渠道: channel={}, reason={}",
                        channel.name(), e.getClass().getSimpleName());
            } catch (Exception e) {
                last = new SmsChannelException(channel.name() + " 调用异常: " + e.getMessage(), e);
                allPermanent = false;
                log.warn("短信渠道未预期异常,转下一渠道: channel={}, reason={}", channel.name(), e.getMessage());
            }
        }
        throw new SmsChannelException("全部短信渠道失败(尝试 " + configured.size() + " 个): "
                + (last != null ? last.getMessage() : ""), last, allPermanent);
    }

    private static String resilienceName(SmsChannel channel) {
        return "sms-" + channel.name();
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
