package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupExtMapper;
import com.xy.lucky.database.web.utils.EntityMergeUtils;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;

/**
 * 群扩展配置服务。
 */
@DubboService
public class ImGroupExtService extends ServiceImpl<ImGroupExtMapper, ImGroupExtPo>
        implements ImGroupExtDubboService {

    @Override
    public ImGroupExtPo queryOne(Long groupId) {
        return this.getById(groupId);
    }

    @Override
    public List<ImGroupExtPo> queryByGroupIds(List<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return Collections.emptyList();
        }
        return this.listByIds(groupIds);
    }

    @Override
    public Boolean create(ImGroupExtPo groupExtPo) {
        return this.save(groupExtPo);
    }

    @Override
    public Boolean createOrModify(ImGroupExtPo groupExtPo) {
        if (groupExtPo == null || groupExtPo.getGroupId() == null) {
            return false;
        }
        ImGroupExtPo existing = this.getById(groupExtPo.getGroupId());
        if (existing == null) {
            if (groupExtPo.getVersion() == null) {
                groupExtPo.setVersion(0);
            }
            return this.save(groupExtPo);
        }
        return modify(groupExtPo);
    }

    @Override
    public Boolean modify(ImGroupExtPo groupExtPo) {
        if (groupExtPo == null || groupExtPo.getGroupId() == null) {
            return false;
        }
        ImGroupExtPo existing = this.getById(groupExtPo.getGroupId());
        if (existing == null) {
            if (groupExtPo.getVersion() == null) {
                groupExtPo.setVersion(0);
            }
            return this.save(groupExtPo);
        }
        EntityMergeUtils.copyNonNullProperties(groupExtPo, existing);
        if (existing.getVersion() == null) {
            existing.setVersion(0);
        }
        return this.updateById(existing);
    }

    @Override
    public Boolean removeOne(Long groupId) {
        return this.removeById(groupId);
    }
}
