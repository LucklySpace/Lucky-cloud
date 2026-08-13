package com.xy.lucky.gray.loadbalancer;

import com.xy.lucky.gray.GrayProperties;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.loadbalancer.core.DelegatingServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.List;

/** Isolates stable and gray instances using discovery metadata. */
public final class GrayServiceInstanceListSupplier extends DelegatingServiceInstanceListSupplier {

    private final GrayProperties properties;

    public GrayServiceInstanceListSupplier(ServiceInstanceListSupplier delegate, GrayProperties properties) {
        super(delegate);
        this.properties = properties;
    }

    @Override
    public Flux<List<ServiceInstance>> get() {
        return delegate.get().map(instances -> filter(instances, null));
    }

    @Override
    public Flux<List<ServiceInstance>> get(Request request) {
        String tag = request != null && request.getContext() instanceof RequestDataContext context
                ? context.getClientRequest().getHeaders().getFirst(properties.getTagHeader()) : null;
        return delegate.get(request).map(instances -> filter(instances, tag));
    }

    List<ServiceInstance> filter(List<ServiceInstance> instances, String tag) {
        if (instances == null || instances.isEmpty()) {
            return instances;
        }
        List<ServiceInstance> stable = instances.stream()
                .filter(instance -> !StringUtils.hasText(instance.getMetadata().get(properties.getMetadataKey())))
                .toList();
        if (!StringUtils.hasText(tag)) {
            return stable.isEmpty() ? instances : stable;
        }
        List<ServiceInstance> gray = instances.stream()
                .filter(instance -> tag.equals(instance.getMetadata().get(properties.getMetadataKey())))
                .toList();
        if (!gray.isEmpty()) {
            return gray;
        }
        return properties.isFallbackToStable() && !stable.isEmpty() ? stable : List.of();
    }
}
