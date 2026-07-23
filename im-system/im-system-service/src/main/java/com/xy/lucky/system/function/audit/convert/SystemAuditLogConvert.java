package com.xy.lucky.system.function.audit.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.audit.domain.SysAuditLogPo;
import com.xy.lucky.system.function.audit.dto.SystemAuditLogVo;
import com.xy.lucky.system.function.rbac.convert.SystemAdminMasking;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        imports = SystemAdminMasking.class
)
public interface SystemAuditLogConvert {

    @Mapping(target = "clientIp", expression = "java(SystemAdminMasking.ip(source.getClientIp()))")
    @Mapping(target = "userAgent", expression = "java(SystemAdminMasking.longText(source.getUserAgent()))")
    @Mapping(target = "errorMessage", expression = "java(SystemAdminMasking.longText(source.getErrorMessage()))")
    SystemAuditLogVo.Log toVo(SysAuditLogPo source);

    default Page<SystemAuditLogVo.Log> toPage(Page<SysAuditLogPo> source) {
        Page<SystemAuditLogVo.Log> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<SystemAuditLogVo.Log> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(this::toVo).toList();
        target.setRecords(records);
        return target;
    }
}
