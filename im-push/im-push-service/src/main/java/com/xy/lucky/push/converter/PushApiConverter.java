package com.xy.lucky.push.converter;

import com.xy.lucky.push.api.dto.PushDeviceRegisterRequest;
import com.xy.lucky.push.api.dto.PushTestRequest;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceUnregisterCommand;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.util.StringUtils;

@Mapper(componentModel = "spring")
public interface PushApiConverter {

    @Mapping(target = "userId", source = "userId")
    PushDeviceRegisterCommand toCommand(PushDeviceRegisterRequest request, String userId);

    @Mapping(target = "badge", ignore = true)
    @Mapping(target = "silent", ignore = true)
    @Mapping(target = "collapseKey", ignore = true)
    @Mapping(target = "ttl", ignore = true)
    OfflinePushCommand toCommand(PushTestRequest request);

    @Mapping(target = "tokenHash", expression = "java(maskHash(po.getTokenHash()))")
    PushDeviceVo toVo(PushDevicePo po);

    PushTaskVo toVo(PushTaskPo po);

    default String maskHash(String value) {
        if (!StringUtils.hasText(value)) {
            return value;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= 12) {
            return "****";
        }
        return trimmed.substring(0, 8) + "****" + trimmed.substring(trimmed.length() - 4);
    }

    default PushDeviceUnregisterCommand toUnregisterCommand(String userId, String deviceId, PushChannel channel) {
        PushDeviceUnregisterCommand command = new PushDeviceUnregisterCommand();
        command.setUserId(userId);
        command.setDeviceId(deviceId);
        command.setChannel(channel);
        return command;
    }
}
