package com.xy.lucky.gateway.lb;

import com.xy.lucky.gateway.gray.GrayProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestData;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.loadbalancer.core.DelegatingServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 灰度 / 金丝雀实例筛选器(负载均衡层)。
 *
 * <p>作为默认 {@link ServiceInstanceListSupplier} 委托链的一环,在真正的负载均衡算法(轮询 / im-connect 的
 * broker 亲和)执行<b>之前</b>先按灰度标签裁剪实例列表,故与既有 {@code NacosWebsocketClusterChooseRule} 天然叠加:
 * <ul>
 *   <li>灰度请求(带 {@code X-Gray-Tag}):只保留 Nacos 元数据 {@code gray-version} 相同的实例;<b>无匹配则回退</b>
 *       到稳定版(无 gray-version 的实例),灰度永不打断服务。</li>
 *   <li>稳定请求(无标签):<b>剔除</b>所有带 {@code gray-version} 的实例,金丝雀流量隔离,老用户不受影响;
 *       若集群只剩灰度实例(异常场景)则不致盲区,原样返回避免无实例可用。</li>
 * </ul>
 *
 * <p>标签来源:网关 {@code GrayGlobalFilter} 命中后注入的请求头 {@code X-Gray-Tag}(经 {@link RequestDataContext}
 * 传到本层)。总开关关闭时直接透传,零开销。
 */
@Slf4j
public class GrayServiceInstanceListSupplier extends DelegatingServiceInstanceListSupplier {

    /** Nacos discovery 元数据键,与各服务 application.yml 的 spring.cloud.nacos.discovery.metadata.gray-version 一致。 */
    static final String METADATA_GRAY_VERSION = "gray-version";

    private final GrayProperties properties;

    public GrayServiceInstanceListSupplier(ServiceInstanceListSupplier delegate, GrayProperties properties) {
        super(delegate);
        this.properties = properties;
    }

    @Override
    public Flux<List<ServiceInstance>> get() {
        // 无请求上下文(极少走到):按稳定请求处理,剔除灰度实例,避免灰度实例意外承接无标签流量。
        if (!properties.isEnabled()) {
            return delegate.get();
        }
        return delegate.get().map(instances -> filter(instances, null));
    }

    @Override
    public Flux<List<ServiceInstance>> get(Request request) {
        if (!properties.isEnabled()) {
            return delegate.get(request);
        }
        String tag = extractGrayTag(request);
        return delegate.get(request).map(instances -> filter(instances, tag));
    }

    private List<ServiceInstance> filter(List<ServiceInstance> instances, String tag) {
        if (instances == null || instances.isEmpty()) {
            return instances;
        }
        if (StringUtils.hasText(tag)) {
            List<ServiceInstance> gray = instances.stream()
                    .filter(i -> tag.equals(i.getMetadata().get(METADATA_GRAY_VERSION)))
                    .toList();
            if (!gray.isEmpty()) {
                return gray;
            }
            // 无对应灰度实例 → 回退稳定版(灰度永不打断服务)
            List<ServiceInstance> stable = stableInstances(instances);
            return stable.isEmpty() ? instances : stable;
        }
        // 稳定请求:隔离灰度实例
        List<ServiceInstance> stable = stableInstances(instances);
        return stable.isEmpty() ? instances : stable;
    }

    private List<ServiceInstance> stableInstances(List<ServiceInstance> instances) {
        return instances.stream()
                .filter(i -> !StringUtils.hasText(i.getMetadata().get(METADATA_GRAY_VERSION)))
                .toList();
    }

    private String extractGrayTag(Request request) {
        if (request == null || !(request.getContext() instanceof RequestDataContext context)) {
            return null;
        }
        RequestData clientRequest = context.getClientRequest();
        if (clientRequest == null) {
            return null;
        }
        HttpHeaders headers = clientRequest.getHeaders();
        return headers == null ? null : headers.getFirst(properties.getTagHeader());
    }
}
