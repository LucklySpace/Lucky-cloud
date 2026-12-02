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
import org.mapstruct.Named;
import org.springframework.util.StringUtils;

/**
 * 推送 API 转换器（MapStruct）。
 *
 * <p>⚠️ 本接口里任何 {@code String → String} 的 default 方法都<b>必须</b>加 {@link Named} 并只经
 * {@code qualifiedByName} 显式引用——否则 MapStruct 会把它当成通用 String 映射套到<b>所有</b> String 属性上
 * （历史事故：{@code maskHash} 未加 @Named，设备注册的 userId/deviceId/token 全被脱敏成 {@code ****} 入库，
 * 推送永远找不到设备）。守卫测试见 {@code PushApiConverterTest}。</p>
 */
@Mapper(componentModel = "spring")
public interface PushApiConverter {

    @Mapping(target = "userId", source = "userId")
    PushDeviceRegisterCommand toCommand(PushDeviceRegisterRequest request, String userId);

    @Mapping(target = "badge", ignore = true)
    @Mapping(target = "silent", ignore = true)
    @Mapping(target = "collapseKey", ignore = true)
    @Mapping(target = "ttl", ignore = true)
    OfflinePushCommand toCommand(PushTestRequest request);

    @Mapping(target = "tokenHash", source = "tokenHash", qualifiedByName = "maskHash")
    PushDeviceVo toVo(PushDevicePo po);

    PushTaskVo toVo(PushTaskPo po);

    /** 只用于 tokenHash 展示脱敏；@Named 防止被 MapStruct 当作通用 String 映射。 */
    @Named("maskHash")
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
