package com.xy.lucky.system.function.user.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImAuthTokenPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.system.function.user.dto.ImUserAdminRequest;
import com.xy.lucky.system.function.user.dto.ImUserAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ImUserAdminConvert {

    @Mapping(target = "mobile", expression = "java(ImUserMasking.mobile(source.getMobile()))")
    @Mapping(target = "email", expression = "java(ImUserMasking.email(source.getEmail()))")
    ImUserAdminVo.User toVo(ImUserPo source);

    ImUserAdminVo.Profile toVo(ImUserDataPo source);

    @Mapping(target = "clientIp", expression = "java(ImUserMasking.ip(source.getClientIp()))")
    @Mapping(target = "userAgent", expression = "java(ImUserMasking.longText(source.getUserAgent()))")
    ImUserAdminVo.Token toVo(ImAuthTokenPo source);

    ImUserPo toPo(ImUserAdminRequest.SaveUser source);

    ImUserDataPo toPo(ImUserAdminRequest.SaveProfile source);

    default Page<ImUserAdminVo.User> toUserPage(Page<ImUserPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<ImUserAdminVo.Token> toTokenPage(Page<ImAuthTokenPo> source) {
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
