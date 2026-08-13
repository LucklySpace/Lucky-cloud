package com.xy.lucky.system.function.organization.convert;

import com.xy.lucky.system.function.organization.domain.SysDepartmentPo;
import com.xy.lucky.system.function.organization.domain.SysPostPo;
import com.xy.lucky.system.function.organization.dto.OrganizationVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface SystemOrganizationConvert {

    @Mapping(target = "children", expression = "java(new java.util.ArrayList<>())")
    OrganizationVo.Department toVo(SysDepartmentPo source);

    OrganizationVo.Post toVo(SysPostPo source);
}
