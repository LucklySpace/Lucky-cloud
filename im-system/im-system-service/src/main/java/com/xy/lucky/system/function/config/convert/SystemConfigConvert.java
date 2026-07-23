package com.xy.lucky.system.function.config.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.config.domain.SysConfigPo;
import com.xy.lucky.system.function.config.dto.SystemConfigRequest;
import com.xy.lucky.system.function.config.dto.SystemConfigVo;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SystemConfigConvert {
    @Mapping(target = "configValue", expression = "java(maskValue(source, source.getConfigValue()))")
    @Mapping(target = "defaultValue", expression = "java(maskValue(source, source.getDefaultValue()))")
    SystemConfigVo.Config toVo(SysConfigPo source);

    SysConfigPo toPo(SystemConfigRequest.Save source);

    default Page<SystemConfigVo.Config> toPage(Page<SysConfigPo> source) {
        Page<SystemConfigVo.Config> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<SystemConfigVo.Config> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(this::toVo).toList();
        target.setRecords(records);
        return target;
    }

    default String maskValue(SysConfigPo source, String value) {
        if (value == null || value.isBlank() || source == null) {
            return value;
        }
        String key = String.valueOf(source.getConfigKey()).toLowerCase();
        String category = String.valueOf(source.getCategory()).toLowerCase();
        boolean sensitive = key.contains("secret")
                || key.contains("password")
                || key.contains("token")
                || key.contains("credential")
                || key.contains("private-key")
                || key.contains("access-key")
                || category.contains("secret");
        if (!sensitive) {
            return value;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= 8) {
            return "******";
        }
        return trimmed.substring(0, 3) + "******" + trimmed.substring(trimmed.length() - 3);
    }
}
