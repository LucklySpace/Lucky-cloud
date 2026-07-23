package com.xy.lucky.system.function.monitor.service;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceEnabledRequest;
import com.xy.lucky.system.function.monitor.dto.ServiceInstancePageQuery;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceVo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MonitorAdminServiceTest {

    @Test
    void metadataConnections_readsCurrentAndLegacyKeysSafely() {
        MonitorAdminService service = new MonitorAdminService(mock(NacosServiceManager.class), new NacosDiscoveryProperties());

        assertThat(connections(service, Map.of("connections", "12"))).isEqualTo(12);
        assertThat(connections(service, Map.of("connection", "7"))).isEqualTo(7);
        assertThat(connections(service, Map.of("connections", "-3"))).isZero();
        assertThat(connections(service, Map.of("connections", "bad"))).isZero();
        assertThat(connections(service, Map.of())).isZero();
    }

    @Test
    void servicesShouldUseShortCacheToAvoidNacosStorm() throws Exception {
        NamingService namingService = mock(NamingService.class);
        MonitorAdminService service = nacosBackedService(namingService);
        ReflectionTestUtils.setField(service, "cacheTtlMs", 60_000L);
        when(namingService.getServicesOfServer(anyInt(), anyInt(), eq("DEFAULT_GROUP")))
                .thenReturn(listView("im-connect"));
        when(namingService.getAllInstances(eq("im-connect"), eq("DEFAULT_GROUP"), eq(false)))
                .thenReturn(List.of(instance("10.0.0.1", 18082, true, true, Map.of("connections", "32"))));

        assertThat(service.services()).hasSize(1);
        assertThat(service.services()).hasSize(1);

        verify(namingService, times(1)).getServicesOfServer(anyInt(), anyInt(), eq("DEFAULT_GROUP"));
        verify(namingService, times(1)).getAllInstances(eq("im-connect"), eq("DEFAULT_GROUP"), eq(false));
    }

    @Test
    void pageInstancesShouldExposeNacosMetadataAndConnectionCount() throws Exception {
        NamingService namingService = mock(NamingService.class);
        MonitorAdminService service = nacosBackedService(namingService);
        when(namingService.getAllInstances(eq("im-connect"), eq("DEFAULT_GROUP"), eq(false)))
                .thenReturn(List.of(
                        instance("10.0.0.1", 18082, true, true, Map.of("connections", "12")),
                        instance("10.0.0.2", 18082, false, true, Map.of("connections", "7"))
                ));

        Page<ServiceInstanceVo> page = service.pageInstances(new ServiceInstancePageQuery(1, 1, "im-connect"));

        assertThat(page.getTotal()).isEqualTo(2);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().getFirst().host()).isEqualTo("10.0.0.1");
        assertThat(page.getRecords().getFirst().status()).isEqualTo("UP");
        assertThat(page.getRecords().getFirst().connections()).isEqualTo(12);
    }

    @Test
    void setEnabledShouldUpdateNacosAndInvalidateServiceCache() throws Exception {
        NamingService namingService = mock(NamingService.class);
        MonitorAdminService service = nacosBackedService(namingService);
        ReflectionTestUtils.setField(service, "cacheTtlMs", 60_000L);
        Instance first = instance("10.0.0.1", 18082, true, true, Map.of("connections", "3"));
        Instance second = instance("10.0.0.1", 18082, true, true, Map.of("connections", "5"));
        when(namingService.getServicesOfServer(anyInt(), anyInt(), eq("DEFAULT_GROUP")))
                .thenReturn(listView("im-connect"));
        when(namingService.getAllInstances(eq("im-connect"), eq("DEFAULT_GROUP"), eq(false)))
                .thenReturn(List.of(first))
                .thenReturn(List.of(second));

        assertThat(service.services().getFirst().connections()).isEqualTo(3);
        ServiceInstanceVo updated = service.setEnabled(new ServiceInstanceEnabledRequest("im-connect", "10.0.0.1", 18082, false));
        assertThat(updated.enabled()).isFalse();
        assertThat(service.services().getFirst().connections()).isEqualTo(5);

        verify(namingService).registerInstance(eq("im-connect"), eq("DEFAULT_GROUP"), eq(second));
        verify(namingService, times(3)).getAllInstances(eq("im-connect"), eq("DEFAULT_GROUP"), eq(false));
    }

    private Integer connections(MonitorAdminService service, Map<String, String> metadata) {
        Instance instance = new Instance();
        instance.setMetadata(metadata);
        return ReflectionTestUtils.invokeMethod(service, "metadataConnections", instance);
    }

    private MonitorAdminService nacosBackedService(NamingService namingService) {
        NacosServiceManager manager = mock(NacosServiceManager.class);
        when(manager.getNamingService()).thenReturn(namingService);
        return new MonitorAdminService(manager, new NacosDiscoveryProperties());
    }

    private ListView<String> listView(String... services) {
        ListView<String> view = new ListView<>();
        view.setData(List.of(services));
        view.setCount(services.length);
        return view;
    }

    private Instance instance(String host, int port, boolean healthy, boolean enabled, Map<String, String> metadata) {
        Instance instance = new Instance();
        instance.setIp(host);
        instance.setPort(port);
        instance.setHealthy(healthy);
        instance.setEnabled(enabled);
        instance.setWeight(1.0);
        instance.setClusterName("DEFAULT");
        instance.setEphemeral(true);
        instance.setMetadata(metadata);
        return instance;
    }
}
