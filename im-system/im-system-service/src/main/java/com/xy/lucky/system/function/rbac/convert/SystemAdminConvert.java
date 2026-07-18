package com.xy.lucky.system.function.rbac.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.rbac.domain.SysLoginDevicePo;
import com.xy.lucky.system.function.rbac.domain.SysMenuPo;
import com.xy.lucky.system.function.rbac.domain.SysRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.dto.SystemAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SystemAdminConvert {

    @Mapping(target = "email", expression = "java(SystemAdminMasking.email(source.getEmail()))")
    @Mapping(target = "lastLoginIp", expression = "java(SystemAdminMasking.ip(source.getLastLoginIp()))")
    SystemAdminVo.User toVo(SysUserPo source);

    @Mapping(target = "deviceFingerprint", expression = "java(SystemAdminMasking.longText(source.getDeviceFingerprint()))")
    @Mapping(target = "clientIp", expression = "java(SystemAdminMasking.ip(source.getClientIp()))")
    @Mapping(target = "userAgent", expression = "java(SystemAdminMasking.longText(source.getUserAgent()))")
    SystemAdminVo.LoginDevice toVo(SysLoginDevicePo source);

    SystemAdminVo.Role toVo(SysRolePo source);

    SystemAdminVo.Menu toVo(SysMenuPo source);

    default Page<SystemAdminVo.User> toUserPage(Page<SysUserPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<SystemAdminVo.LoginDevice> toLoginDevicePage(Page<SysLoginDevicePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<SystemAdminVo.Role> toRolePage(Page<SysRolePo> source) {
        return mapPage(source, this::toVo);
    }

    private static <S, T> Page<T> mapPage(Page<S> source, java.util.function.Function<S, T> converter) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<T> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(converter).toList();
        target.setRecords(records);
        return target;
    }

}
