package com.xy.lucky.translation.provider;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TranslationProviderFactoryTest {

    @Test
    void choosesNamedCustomAdapterWhenMultipleAdaptersExist() {
        TranslationProperties properties = new TranslationProperties();
        TranslationProperties.Provider internal = new TranslationProperties.Provider();
        internal.setEnabled(true);
        internal.setEndpoint("http://internal-translation/translate");
        TranslationProperties.Provider global = new TranslationProperties.Provider();
        global.setEnabled(true);
        global.setEndpoint("http://global-edge/translate");
        properties.getAdapters().put("internal-ai", internal);
        properties.getAdapters().put("global-edge", global);

        TranslationProviderFactory factory = new TranslationProviderFactory(
                properties,
                new ObjectMapper(),
                RestClient.builder(),
                List.of(new NoopTranslationProvider()));

        TranslationProvider provider = factory.choose(TranslationProviderType.CUSTOM_HTTP, "global-edge");

        assertThat(provider.type()).isEqualTo(TranslationProviderType.CUSTOM_HTTP);
        assertThat(provider.code()).isEqualTo("global-edge");
        assertThat(provider.enabled()).isTrue();
    }

    /** 未指定供应商、默认类型不可用 → 兜底 NOOP(门面据此返回 SKIPPED)。 */
    @Test
    void fallsBackToNoopWhenConfiguredProviderIsUnavailable() {
        TranslationProperties properties = new TranslationProperties();
        properties.setDefaultProvider(TranslationProviderType.OPENAI_COMPATIBLE);

        TranslationProviderFactory factory = new TranslationProviderFactory(
                properties,
                new ObjectMapper(),
                RestClient.builder(),
                List.of(new NoopTranslationProvider()));

        assertThat(factory.choose(null, null).type()).isEqualTo(TranslationProviderType.NOOP);
    }

    /** 指定的 providerCode 不存在/未启用 → 抛业务异常,不得静默换 NOOP(否则原文冒充译文)。 */
    @Test
    void throwsWhenRequestedProviderCodeIsUnavailable() {
        TranslationProperties properties = new TranslationProperties();
        TranslationProperties.Provider disabled = new TranslationProperties.Provider();
        disabled.setEnabled(false);
        disabled.setEndpoint("http://disabled/translate");
        properties.getAdapters().put("disabled-edge", disabled);
        TranslationProviderFactory factory = new TranslationProviderFactory(
                properties, new ObjectMapper(), RestClient.builder(), List.of(new NoopTranslationProvider()));

        assertThatThrownBy(() -> factory.choose(null, "no-such-adapter"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(ResultCode.PARAM_ERROR.getCode()))
                .hasMessageContaining("no-such-adapter");
        assertThatThrownBy(() -> factory.choose(TranslationProviderType.CUSTOM_HTTP, "disabled-edge"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("disabled-edge");
    }

    /** 指定供应商类型不可用同样抛错;显式指定 NOOP 类型仍可得到 NOOP。 */
    @Test
    void throwsWhenRequestedProviderTypeIsUnavailable() {
        TranslationProviderFactory factory = new TranslationProviderFactory(
                new TranslationProperties(), new ObjectMapper(), RestClient.builder(), List.of(new NoopTranslationProvider()));

        assertThatThrownBy(() -> factory.choose(TranslationProviderType.OPENAI_COMPATIBLE, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("OPENAI_COMPATIBLE");
        assertThatThrownBy(() -> factory.choose(TranslationProviderType.CUSTOM_HTTP, ""))
                .isInstanceOf(BusinessException.class);
        assertThat(factory.choose(TranslationProviderType.NOOP, null).type()).isEqualTo(TranslationProviderType.NOOP);
    }
}
