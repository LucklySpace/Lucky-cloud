package com.xy.lucky.framework.dubbo.gray;

import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.config.ProviderConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * 灰度 / 金丝雀 —— provider 侧打标。
 *
 * <p>把当前实例的灰度批次({@code LUCKY_GRAY_VERSION})写进 {@link ProviderConfig} 的 {@code parameters},
 * key 为 Dubbo 内建标签路由所认的 {@link CommonConstants#TAG_KEY}({@code dubbo.tag})。provider 级参数会被
 * 追加到<b>所有</b>导出服务的 URL 上,于是灰度实例的每个服务 URL 都带 {@code dubbo.tag=gray},被
 * {@code TagStateRouter} 归入灰度静态标签组;消费端由 {@code GrayTagRoutingFilter} 打上请求标签即可命中。
 *
 * <p><b>为什么用 BeanPostProcessor 而不是 yml {@code dubbo.provider.parameters}</b>:Dubbo 3.3.6 的配置绑定走
 * Spring {@code DataBinder}(非 Spring Boot Binder;其 {@code RelaxedDubboConfigBinder} 依赖 Boot 1.x 的类,在
 * Boot 3 无法加载),对「map 键含点」的 {@code parameters[dubbo.tag]} 括号写法 + YAML 扁平化存在不确定性,
 * 一旦不生效会导致灰度路由<b>静默失效</b>。这里直接以代码写入,绑定无关、确定生效。
 *
 * <p>空标签(未设 env,稳定版)时不做任何事 —— 稳定实例不带标签,天然归入无标签组。消费者服务无
 * {@link ProviderConfig} bean 时本处理器不命中,零副作用。
 */
public class GrayProviderTagBeanPostProcessor implements BeanPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(GrayProviderTagBeanPostProcessor.class);

    private final String grayVersion;

    public GrayProviderTagBeanPostProcessor(String grayVersion) {
        this.grayVersion = grayVersion;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (!StringUtils.hasText(grayVersion) || !(bean instanceof ProviderConfig provider)) {
            return bean;
        }
        Map<String, String> params = provider.getParameters();
        Map<String, String> merged = (params == null) ? new HashMap<>() : new HashMap<>(params);
        merged.put(CommonConstants.TAG_KEY, grayVersion);
        provider.setParameters(merged);
        log.info("灰度实例 provider 打标:{}={} (beanName={})", CommonConstants.TAG_KEY, grayVersion, beanName);
        return bean;
    }
}
