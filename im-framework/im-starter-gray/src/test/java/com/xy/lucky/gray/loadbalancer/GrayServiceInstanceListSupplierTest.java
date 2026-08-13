package com.xy.lucky.gray.loadbalancer;

import com.xy.lucky.gray.GrayProperties;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GrayServiceInstanceListSupplierTest {

    @Test
    void isolatesStableAndCanaryInstancesWithExplicitFallbackPolicy() {
        GrayProperties properties = new GrayProperties();
        GrayServiceInstanceListSupplier supplier = new GrayServiceInstanceListSupplier(
                mock(ServiceInstanceListSupplier.class), properties);
        ServiceInstance stable = instance("stable", Map.of());
        ServiceInstance canary = instance("canary", Map.of("gray-version", "canary"));
        List<ServiceInstance> instances = List.of(stable, canary);

        assertThat(supplier.filter(instances, null)).containsExactly(stable);
        assertThat(supplier.filter(instances, "canary")).containsExactly(canary);
        assertThat(supplier.filter(instances, "missing")).containsExactly(stable);

        properties.setFallbackToStable(false);
        assertThat(supplier.filter(instances, "missing")).isEmpty();
    }

    private static ServiceInstance instance(String id, Map<String, String> metadata) {
        return new DefaultServiceInstance(id, "im-message", "127.0.0.1", 8080, false, metadata);
    }
}
