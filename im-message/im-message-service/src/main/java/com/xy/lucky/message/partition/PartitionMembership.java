package com.xy.lucky.message.partition;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.serviceregistry.Registration;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 分区成员视图：从 Nacos 注册中心读取 im-message 服务的存活实例列表，并给出本实例的稳定标识。
 * 成员标识统一用 {@code host:port}——{@link UpstreamPartitionCoordinator} 与各实例据此算出<b>一致</b>的 HRW 归属。
 *
 * <p>仅在分区亲和开启时装配（{@code lucky.im.message.partition.affinity-enabled=true}）。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "lucky.im.message.partition.affinity-enabled", havingValue = "true")
public class PartitionMembership {

    private final DiscoveryClient discoveryClient;
    private final Registration registration;

    @Value("${spring.application.name:im-message}")
    private String serviceId;

    /** 本实例稳定标识：host:port（与成员列表同口径）。 */
    public String selfId() {
        return registration.getHost() + ":" + registration.getPort();
    }

    /**
     * 当前存活成员标识列表（去重升序）。顺序无关（HRW 与顺序无关），排序仅为日志可读与稳定。
     * 若注册中心暂时读不到自己，兜底把自身补进列表，避免瞬时「谁都不拥有任何分区」。
     */
    public List<String> members() {
        List<String> members = discoveryClient.getInstances(serviceId).stream()
                .map(this::idOf)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        String self = selfId();
        if (!members.contains(self)) {
            members.add(self);
            members.sort(String::compareTo);
        }
        return members;
    }

    private String idOf(ServiceInstance instance) {
        return instance.getHost() + ":" + instance.getPort();
    }
}
