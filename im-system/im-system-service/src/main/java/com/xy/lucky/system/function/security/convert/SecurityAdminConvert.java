package com.xy.lucky.system.function.security.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.security.domain.ImFriendBlacklistPo;
import com.xy.lucky.system.function.security.domain.ImUserDevicePo;
import com.xy.lucky.system.function.security.dto.SecurityAdminRequest;
import com.xy.lucky.system.function.security.dto.SecurityAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SecurityAdminConvert {
    @Mapping(target = "pushToken", expression = "java(SecurityAdminMasking.longText(source.getPushToken()))")
    @Mapping(target = "lastIp", expression = "java(SecurityAdminMasking.ip(source.getLastIp()))")
    SecurityAdminVo.Device toVo(ImUserDevicePo source);
    SecurityAdminVo.Blacklist toVo(ImFriendBlacklistPo source);
    ImUserDevicePo toPo(SecurityAdminRequest.DeviceStatus source);
    ImFriendBlacklistPo toPo(SecurityAdminRequest.SaveBlacklist source);
    default Page<SecurityAdminVo.Device> toDevicePage(Page<ImUserDevicePo> source) { return mapPage(source, this::toVo); }
    default Page<SecurityAdminVo.Blacklist> toBlacklistPage(Page<ImFriendBlacklistPo> source) { return mapPage(source, this::toVo); }
    private static <S, T> Page<T> mapPage(Page<S> source, java.util.function.Function<S, T> converter) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<T> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(converter).toList();
        target.setRecords(records);
        return target;
    }
}
