package com.xy.lucky.system.function.relationship.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.system.function.relationship.dto.RelationshipAdminRequest;
import com.xy.lucky.system.function.relationship.dto.RelationshipAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface RelationshipAdminConvert {
    RelationshipAdminVo.Friendship toVo(ImFriendshipPo source);

    RelationshipAdminVo.FriendRequest toVo(ImFriendshipRequestPo source);

    ImFriendshipPo toPo(RelationshipAdminRequest.SaveFriendship source);

    default Page<RelationshipAdminVo.Friendship> toFriendshipPage(Page<ImFriendshipPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RelationshipAdminVo.FriendRequest> toFriendRequestPage(Page<ImFriendshipRequestPo> source) {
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
