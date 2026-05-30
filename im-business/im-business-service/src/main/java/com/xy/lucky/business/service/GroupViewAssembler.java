package com.xy.lucky.business.service;

import com.xy.lucky.business.domain.mapper.GroupBeanMapper;
import com.xy.lucky.business.domain.vo.GroupVo;
import com.xy.lucky.core.enums.IMStatus;
import com.xy.lucky.core.enums.ImGroupJoinStatus;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 群视图聚合器，负责将群基础信息补齐为业务侧可直接返回的聚合视图。
 */
@Component
@RequiredArgsConstructor
public class GroupViewAssembler {

    private final GroupBeanMapper groupBeanMapper;

    @DubboReference
    private ImGroupExtDubboService groupExtDubboService;

    @DubboReference
    private ImGroupNoticeDubboService groupNoticeDubboService;

    /**
     * 将群基础信息聚合为包含扩展配置和置顶公告的群视图。
     *
     * @param group 群基础信息
     * @return 聚合后的群视图
     */
    public GroupVo toGroupVo(ImGroupPo group) {
        if (group == null) {
            return new GroupVo();
        }
        GroupVo vo = groupBeanMapper.toGroupVo(group);
        ImGroupExtPo groupExt = groupExtDubboService.queryOne(group.getGroupId());
        if (groupExt != null) {
            vo.setApplyJoinType(toBusinessJoinType(groupExt.getJoinType()));
            vo.setMute(Objects.equals(groupExt.getMuteAll(), (short) 1)
                    ? IMStatus.NO.getCode()
                    : IMStatus.YES.getCode());
        }
        ImGroupNoticePo topNotice = groupNoticeDubboService.queryTopOne(group.getGroupId());
        if (topNotice != null) {
            vo.setNotification(topNotice.getGroupNotice());
        }
        return vo;
    }

    /**
     * schema 入群方式转为业务层编码。
     */
    private Integer toBusinessJoinType(Short schemaJoinType) {
        if (schemaJoinType == null) {
            return ImGroupJoinStatus.FREE.getCode();
        }
        return switch (schemaJoinType) {
            case 2 -> ImGroupJoinStatus.APPROVE.getCode();
            case 3 -> ImGroupJoinStatus.BAN.getCode();
            default -> ImGroupJoinStatus.FREE.getCode();
        };
    }
}
