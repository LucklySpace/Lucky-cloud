package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupMemberMapper;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import com.xy.lucky.database.web.utils.EntityMergeUtils;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 群成员服务实现
 *
 * @author xy
 */
@DubboService
@RequiredArgsConstructor
public class ImGroupMemberService extends ServiceImpl<ImGroupMemberMapper, ImGroupMemberPo>
        implements ImGroupMemberDubboService {

    @Override
    public List<ImGroupMemberPo> queryList(Long groupId) {
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getGroupId, groupId);
        return super.list(queryWrapper);
    }

    @Override
    public ImGroupMemberPo queryOne(Long groupId, Long userId) {
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getGroupId, groupId)
                .eq(ImGroupMemberPo::getUserId, userId);
        return super.getOne(queryWrapper);
    }

    @Override
    public List<ImGroupMemberPo> queryByRole(Long groupId, Short groupRole) {
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getGroupId, groupId)
                .eq(ImGroupMemberPo::getGroupRole, groupRole);
        return super.list(queryWrapper);
    }

    @Override
    public List<ImGroupMemberPo> queryByUserAndGroups(Long userId, List<Long> groupIds) {
        if (userId == null || groupIds == null || groupIds.isEmpty()) {
            return List.of();
        }
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getUserId, userId)
                .in(ImGroupMemberPo::getGroupId, groupIds);
        return super.list(queryWrapper);
    }

    @Override
    public Boolean create(ImGroupMemberPo groupMember) {
        return super.save(groupMember);
    }

    @Override
    public Boolean modify(ImGroupMemberPo groupMember) {
        if (groupMember == null || groupMember.getId() == null) {
            return false;
        }
        ImGroupMemberPo existing = super.getById(groupMember.getId());
        if (existing == null) {
            return false;
        }
        EntityMergeUtils.copyNonNullProperties(groupMember, existing);
        if (existing.getVersion() == null) {
            existing.setVersion(0);
        }
        return super.updateById(existing);
    }

    @Override
    public Boolean updateMemberProfile(Long groupId, Long userId, String groupNickname, String remark) {
        if (groupId == null || userId == null) {
            return false;
        }
        boolean touchNickname = groupNickname != null;
        boolean touchRemark = remark != null;
        if (!touchNickname && !touchRemark) {
            // 两个字段都没传 = 无事可做，不产生一次空 UPDATE（也就不会白白 bump update_time）
            return true;
        }
        // 显式 set 而非 modify()：copyNonNullProperties + field-strategy=NOT_EMPTY 会跳过 null/""，
        // 清空昵称/备注将静默失效。空白串在此归一为 NULL，与「未设置」同为一种表示。
        var updateWrapper = Wrappers.<ImGroupMemberPo>lambdaUpdate()
                .eq(ImGroupMemberPo::getGroupId, groupId)
                .eq(ImGroupMemberPo::getUserId, userId)
                .set(touchNickname, ImGroupMemberPo::getGroupNickname, blankToNull(groupNickname))
                .set(touchRemark, ImGroupMemberPo::getRemark, blankToNull(remark))
                // update(Wrapper) 不带实体 → MetaObjectHandler.updateFill 不触发，需显式 bump
                .set(BasePo::getUpdateTime, DateTimeUtils.getUtcLocalDateTime());
        return super.update(updateWrapper);
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Override
    public Boolean modifyBatch(List<ImGroupMemberPo> groupMemberList) {
        if (groupMemberList == null || groupMemberList.isEmpty()) {
            return true;
        }
        boolean ok = true;
        for (ImGroupMemberPo patch : groupMemberList) {
            ok = modify(patch) && ok;
        }
        return ok;
    }

    @Override
    public Boolean createBatch(List<ImGroupMemberPo> groupMemberList) {
        return super.saveBatch(groupMemberList);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }

    @Override
    public Boolean removeByGroupId(Long groupId) {
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getGroupId, groupId);
        return super.remove(queryWrapper);
    }

    @Override
    public Long countByGroupId(Long groupId) {
        Wrapper<ImGroupMemberPo> queryWrapper = Wrappers.<ImGroupMemberPo>lambdaQuery()
                .eq(ImGroupMemberPo::getGroupId, groupId);
        return super.count(queryWrapper);
    }
}
