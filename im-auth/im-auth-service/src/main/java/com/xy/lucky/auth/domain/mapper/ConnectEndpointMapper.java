package com.xy.lucky.auth.domain.mapper;

import com.xy.lucky.auth.api.vo.ConnectEndpointVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.springframework.cloud.client.ServiceInstance;

/**
 * 服务发现实例与连接端点 VO 映射。
 */
@Mapper(componentModel = "spring", uses = AuthMappingConverters.class)
public interface ConnectEndpointMapper {

    @Mappings({
            @Mapping(target = "region", source = "metadata", qualifiedByName = "metadataRegion"),
            @Mapping(target = "priority", source = "metadata", qualifiedByName = "metadataPriority"),
            @Mapping(target = "wsPath", source = "metadata", qualifiedByName = "metadataWsPath"),
            @Mapping(target = "protocols", source = "metadata", qualifiedByName = "metadataProtocols"),
            @Mapping(target = "endpoint", expression = "java(instance.getHost() + \":\" + instance.getPort())"),
            @Mapping(target = "createdAt", expression = "java(System.currentTimeMillis() / 1000L)")
    })
    ConnectEndpointVo toConnectEndpointVo(ServiceInstance instance);
}
