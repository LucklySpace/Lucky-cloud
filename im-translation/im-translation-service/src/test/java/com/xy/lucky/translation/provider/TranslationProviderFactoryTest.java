package com.xy.lucky.translation.provider;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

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
}
