package com.xy.lucky.gateway.lb;

import com.xy.lucky.gateway.gray.GrayProperties;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestData;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.util.LinkedMultiValueMap;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 灰度实例筛选:灰度请求命中灰度实例 / 无灰度回退稳定 / 稳定请求隔离灰度 / 只剩灰度不致盲区 / 关闭透传。
 */
class GrayServiceInstanceListSupplierTest {

    private static ServiceInstance instance(String id, String grayVersion) {
        Map<String, String> md = new HashMap<>();
        if (grayVersion != null) {
            md.put("gray-version", grayVersion);
        }
        return new DefaultServiceInstance(id, "im-message", "127.0.0.1", 8080, false, md);
    }

    private GrayServiceInstanceListSupplier supplier(List<ServiceInstance> instances, boolean enabled) {
        ServiceInstanceListSupplier delegate = mock(ServiceInstanceListSupplier.class);
        when(delegate.get()).thenReturn(Flux.just(instances));
        when(delegate.get(any(Request.class))).thenReturn(Flux.just(instances));
        GrayProperties props = new GrayProperties();
        props.setEnabled(enabled);
        return new GrayServiceInstanceListSupplier(delegate, props);
    }

    private Request<?> requestWithTag(String tag) {
        HttpHeaders headers = new HttpHeaders();
        if (tag != null) {
            headers.set("X-Gray-Tag", tag);
        }
        RequestData data = new RequestData(HttpMethod.GET, URI.create("/message/x"), headers,
                new LinkedMultiValueMap<>(), new HashMap<>());
        return new DefaultRequest<>(new RequestDataContext(data));
    }

    private List<ServiceInstance> pick(GrayServiceInstanceListSupplier s, Request<?> req) {
        return s.get(req).blockFirst();
    }

    @Test
    void grayRequestPicksGrayInstances() {
        ServiceInstance stable = instance("s", null);
        ServiceInstance gray = instance("g", "gray");
        List<ServiceInstance> out = pick(supplier(List.of(stable, gray), true), requestWithTag("gray"));
        assertThat(out).containsExactly(gray);
    }

    @Test
    void grayRequestFallsBackToStableWhenNoGrayInstance() {
        ServiceInstance stable = instance("s", null);
        List<ServiceInstance> out = pick(supplier(List.of(stable), true), requestWithTag("gray"));
        assertThat(out).containsExactly(stable);
    }

    @Test
    void stableRequestExcludesGrayInstances() {
        ServiceInstance stable = instance("s", null);
        ServiceInstance gray = instance("g", "gray");
        List<ServiceInstance> out = pick(supplier(List.of(stable, gray), true), requestWithTag(null));
        assertThat(out).containsExactly(stable);
    }

    @Test
    void stableRequestReturnsAllWhenOnlyGrayExists() {
        // 异常场景:集群只剩灰度实例,稳定请求不能被黑洞,原样返回避免无实例可用
        ServiceInstance gray = instance("g", "gray");
        List<ServiceInstance> out = pick(supplier(List.of(gray), true), requestWithTag(null));
        assertThat(out).containsExactly(gray);
    }

    @Test
    void mismatchedTagFallsBackToStable() {
        ServiceInstance stable = instance("s", null);
        ServiceInstance gray = instance("g", "gray");
        List<ServiceInstance> out = pick(supplier(List.of(stable, gray), true), requestWithTag("v2"));
        assertThat(out).containsExactly(stable);
    }

    @Test
    void disabledPassesThroughUnfiltered() {
        ServiceInstance stable = instance("s", null);
        ServiceInstance gray = instance("g", "gray");
        List<ServiceInstance> out = pick(supplier(List.of(stable, gray), false), requestWithTag("gray"));
        assertThat(out).containsExactly(stable, gray);
    }
}
