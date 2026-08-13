package com.xy.lucky.framework.dubbo.gray;

import org.apache.dubbo.config.ApplicationConfig;
import org.apache.dubbo.config.ProviderConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrayProviderTagBeanPostProcessorTest {

    /** 灰度实例:给 ProviderConfig 打上 dubbo.tag,供 TagStateRouter 归入灰度静态标签组。 */
    @Test
    void tagsProviderConfigWhenGrayVersionSet() {
        GrayProviderTagBeanPostProcessor bpp = new GrayProviderTagBeanPostProcessor("gray");
        ProviderConfig provider = new ProviderConfig();

        bpp.postProcessAfterInitialization(provider, "providerConfig");

        assertThat(provider.getParameters()).containsEntry("dubbo.tag", "gray");
    }

    /** 已有其他 parameters 时合并而非覆盖。 */
    @Test
    void mergesWithExistingParameters() {
        GrayProviderTagBeanPostProcessor bpp = new GrayProviderTagBeanPostProcessor("gray");
        ProviderConfig provider = new ProviderConfig();
        provider.setParameters(new java.util.HashMap<>(java.util.Map.of("foo", "bar")));

        bpp.postProcessAfterInitialization(provider, "providerConfig");

        assertThat(provider.getParameters())
                .containsEntry("foo", "bar")
                .containsEntry("dubbo.tag", "gray");
    }

    /** 稳定实例(空标签):不打标,parameters 保持不变。 */
    @Test
    void doesNothingWhenGrayVersionBlank() {
        GrayProviderTagBeanPostProcessor bpp = new GrayProviderTagBeanPostProcessor("");
        ProviderConfig provider = new ProviderConfig();

        bpp.postProcessAfterInitialization(provider, "providerConfig");

        assertThat(provider.getParameters()).isNullOrEmpty();
    }

    /** 非 ProviderConfig bean(如消费者侧的其他 bean)原样返回,不受影响。 */
    @Test
    void ignoresNonProviderConfigBeans() {
        GrayProviderTagBeanPostProcessor bpp = new GrayProviderTagBeanPostProcessor("gray");
        ApplicationConfig other = new ApplicationConfig("im-demo");

        Object out = bpp.postProcessAfterInitialization(other, "applicationConfig");

        assertThat(out).isSameAs(other);
        assertThat(other.getParameters()).isNullOrEmpty();
    }
}
