package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupMemberMapper;
import com.xy.lucky.database.web.utils.EntityMergeUtils;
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
