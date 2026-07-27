package com.xy.lucky.connect.nacos;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NacosRegistrationServiceTest {

    @Test
    void registerWebsocketPorts_shouldNotWriteDynamicConnectionMetrics() throws Exception {
        NamingService namingService = mock(NamingService.class);
        NacosRegistrationService service = newService(namingService);

        service.registerWebsocketPorts(List.of(19000, 19001));

        ArgumentCaptor<List<Instance>> captor = ArgumentCaptor.forClass(List.class);
        verify(namingService, times(1)).batchRegisterInstance(eq("im-connect"), eq("LUCKY"), captor.capture());
        List<Instance> updates = captor.getValue();

        Instance port19000 = find(updates, 19000);
        assertThat(port19000.isEnabled()).isTrue();
        assertThat(port19000.getMetadata())
                .containsEntry("protocol", "ws")
                .doesNotContainKeys(
                        "connection",
                        "connections",
                        "nodeConnections",
                        "onlineUsers",
                        "heartbeatTracked",
                        "maxConnections",
                        "connectMetricVersion",
                        "metricUpdatedAt");

        Instance port19001 = find(updates, 19001);
        assertThat(port19001.isEnabled()).isTrue();
        assertThat(port19001.getMetadata()).containsEntry("protocol", "ws");
    }

    private NacosRegistrationService newService(NamingService namingService) {
        NacosServiceManager manager = mock(NacosServiceManager.class);
        when(manager.getNamingService()).thenReturn(namingService);
        NacosDiscoveryProperties properties = new NacosDiscoveryProperties();
        properties.setRegisterEnabled(true);
        properties.setService("im-connect");
        properties.setGroup("LUCKY");
        properties.setIp("10.0.0.8");
        properties.setClusterName("DEFAULT");
        return new NacosRegistrationService(manager, properties);
    }

    private Instance find(List<Instance> instances, int port) {
        return instances.stream()
                .filter(instance -> instance.getPort() == port)
                .findFirst()
                .orElseThrow();
    }
}
