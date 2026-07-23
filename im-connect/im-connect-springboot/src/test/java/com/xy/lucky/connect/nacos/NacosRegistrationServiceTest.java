package com.xy.lucky.connect.nacos;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NacosRegistrationServiceTest {

    @Test
    void publishConnectionMetrics_requiresRegisteredPorts() {
        NamingService namingService = mock(NamingService.class);
        NacosRegistrationService service = newService(namingService);

        service.publishConnectionMetrics(Map.of(19000, 3), 3, 1, 3, 100);

        verifyNoInteractions(namingService);
    }

    @Test
    void publishConnectionMetrics_writesPortScopedConnectionsAndPreservesInstanceState() throws Exception {
        NamingService namingService = mock(NamingService.class);
        NacosRegistrationService service = newService(namingService);
        Instance disabledInstance = instance("10.0.0.8", 19000, false);
        when(namingService.getAllInstances("im-connect", "LUCKY", false)).thenReturn(List.of(disabledInstance));

        service.registerWebsocketPorts(List.of(19000, 19001));
        service.publishConnectionMetrics(Map.of(19000, 3), 7, 2, 4L, 1000);

        ArgumentCaptor<List<Instance>> captor = ArgumentCaptor.forClass(List.class);
        verify(namingService, times(2)).batchRegisterInstance(eq("im-connect"), eq("LUCKY"), captor.capture());
        List<Instance> updates = captor.getAllValues().get(1);

        Instance port19000 = find(updates, 19000);
        assertThat(port19000.isEnabled()).isFalse();
        assertThat(port19000.getMetadata())
                .containsEntry("protocol", "ws")
                .containsEntry("connections", "3")
                .containsEntry("connection", "3")
                .containsEntry("nodeConnections", "7")
                .containsEntry("onlineUsers", "2")
                .containsEntry("heartbeatTracked", "4")
                .containsEntry("maxConnections", "1000")
                .containsEntry("connectMetricVersion", "1");

        Instance port19001 = find(updates, 19001);
        assertThat(port19001.isEnabled()).isTrue();
        assertThat(port19001.getMetadata()).containsEntry("connections", "0");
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

    private Instance instance(String ip, int port, boolean enabled) {
        Instance instance = new Instance();
        instance.setIp(ip);
        instance.setPort(port);
        instance.setClusterName("DEFAULT");
        instance.setHealthy(true);
        instance.setEnabled(enabled);
        instance.setEphemeral(true);
        instance.setWeight(0.5);
        instance.setMetadata(Map.of("old", "value"));
        return instance;
    }

    private Instance find(List<Instance> instances, int port) {
        return instances.stream()
                .filter(instance -> instance.getPort() == port)
                .findFirst()
                .orElseThrow();
    }
}
