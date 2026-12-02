package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.notify.channel.sms.PhoneNumbers.Normalized;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 短信服务商路由：号码归一化 → 泳道选择（国内/国际）→ 服务商链按序故障转移。
 *
 * <p><b>故障转移</b>：链上服务商依序尝试（未配置凭证的自动跳过），任一成功即返回；
 * 单家失败记告警继续下一家。真实服务商全部不可用时，若 console 显式开启则兜底到它（dev 便利），
 * 否则抛异常由后台投递退避重试。熔断中的服务商直接跳过；若配置齐全的服务商全部处于熔断或隔离舱已满，
 * 抛暂时性异常。半开探测及指标由 Resilience4j 统一管理（实例名 {@code sms-<provider>}）。
 * 服务商链与凭证支持 im-system 后台热管理，见 {@link SmsRuntimeConfig}。
 */
@Slf4j
@Component
public class SmsRouter {

    static final String CONSOLE = "console";

    private final SmsRuntimeConfig config;
    private final ResilientCallExecutor resilientCallExecutor;
    private final Map<String, SmsProvider> providersByName;

    public SmsRouter(SmsRuntimeConfig config,
                     ResilientCallExecutor resilientCallExecutor,
                     List<SmsProvider> providers) {
        this.config = config;
        this.resilientCallExecutor = resilientCallExecutor;
        this.providersByName = providers.stream().collect(Collectors.toMap(
                SmsProvider::name, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @PostConstruct
    void logAvailableProviders() {
        String configured = providersByName.values().stream()
                .filter(SmsProvider::configured)
                .map(SmsProvider::name)
                .collect(Collectors.joining(","));
        log.info("event=notify.sms.router action=init registered=[{}] configured=[{}] domestic={} international={}",
                String.join(",", providersByName.keySet()),
                configured, config.domesticRoute(), config.internationalRoute());
    }

    /** 是否至少有一家服务商（含显式开启的 console）凭证齐全——渠道 enabled 判定用。 */
    public boolean anyProviderConfigured() {
        return providersByName.values().stream().anyMatch(SmsProvider::configured);
    }

    /** 号码归一化（供受理侧校验/审计泳道用）；空号返回 null。 */
    public Normalized normalize(String rawPhone) {
        return PhoneNumbers.parse(rawPhone, config.defaultCountryCode());
    }

    /**
     * 发送（带故障转移、隔离舱与熔断跳过）。
     *
     * @return 成功发出的服务商名（供审计记录「哪家发的」）
     * @throws SmsProviderException 无可用服务商或全部失败；{@code isPermanent()} 为 true
     *                              表示所有尝试均为确定性失败（重试同链无意义）
     */
    public String send(String rawPhone, String templateCode, String text, Map<String, String> variables)
            throws SmsProviderException {
        Normalized n = normalize(rawPhone);
        if (n == null) {
            throw new SmsProviderException("手机号为空或无数字", null, true);
        }
        String lane = n.domestic() ? "domestic" : "international";
        List<String> chain = n.domestic() ? config.domesticRoute() : config.internationalRoute();
        SmsMessage message = new SmsMessage(n.e164(), n.national(), n.countryCode(), templateCode, text, variables);

        List<SmsProvider> candidates = new ArrayList<>();
        for (String name : chain) {
            SmsProvider provider = providersByName.get(name);
            if (provider == null) {
                log.warn("event=notify.sms.router action=resolve status=unknown-provider name={}", name);
            } else if (provider.configured()) {
                candidates.add(provider);
            }
        }
        // console 兜底:仅当真实服务商全不可用且显式开启,避免生产误配时正文只进日志
        if (candidates.isEmpty()) {
            SmsProvider console = providersByName.get(CONSOLE);
            if (console != null && console.configured()) {
                candidates.add(console);
            }
        }
        if (candidates.isEmpty()) {
            throw new SmsProviderException("无可用短信服务商(泳道=" + lane + ", 链=" + chain
                    + "),请在 im-system 后台或 im-push yml 配置服务商凭证");
        }

        SmsProviderException last = null;
        boolean allPermanent = true;
        for (SmsProvider provider : candidates) {
            try {
                resilientCallExecutor.execute(resilienceName(provider), () -> {
                    provider.send(message);
                    return null;
                });
                log.info("event=notify.sms.router action=send status=sent provider={} lane={}", provider.name(), lane);
                return provider.name();
            } catch (SmsProviderException e) {
                last = e;
                allPermanent &= e.isPermanent();
                log.warn("event=notify.sms.router action=send status=failover provider={} permanent={} reason={}",
                        provider.name(), e.isPermanent(), e.getMessage());
            } catch (CallNotPermittedException | BulkheadFullException e) {
                last = new SmsProviderException(provider.name() + " 暂时不可用: " + e.getClass().getSimpleName(), e);
                allPermanent = false;
                log.warn("event=notify.sms.router action=send status=rejected provider={} reason={}",
                        provider.name(), e.getClass().getSimpleName());
            } catch (Exception e) {
                last = new SmsProviderException(provider.name() + " 调用异常: " + e.getMessage(), e);
                allPermanent = false;
                log.warn("event=notify.sms.router action=send status=error provider={} reason={}",
                        provider.name(), e.getMessage());
            }
        }
        throw new SmsProviderException("全部短信服务商失败(尝试 " + candidates.size() + " 家): "
                + (last != null ? last.getMessage() : ""), last, allPermanent);
    }

    private static String resilienceName(SmsProvider provider) {
        return "sms-" + provider.name();
    }
}
