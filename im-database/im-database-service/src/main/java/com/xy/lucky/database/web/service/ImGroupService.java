package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupMapper;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImGroupService extends ServiceImpl<ImGroupMapper, ImGroupPo>
        implements ImGroupDubboService {

    private final ImGroupMapper imGroupMapper;

    @Override
    public List<ImGroupPo> queryList(Long userId) {
        return imGroupMapper.selectGroupsByUserId(userId);
    }

    @Override
    public List<ImGroupPo> queryListByIds(List<Long> groupIdList) {
        if (CollectionUtils.isEmpty(groupIdList)) {
            return List.of();
        }
        return this.listByIds(groupIdList);
    }

    @Override
    public ImGroupPo queryOne(Long groupId) {
        return this.getById(groupId);
    }

    @Override
    public Boolean create(ImGroupPo groupPo) {
        return this.save(groupPo);
    }

    @Override
    public Boolean createBatch(List<ImGroupPo> list) {
        return this.saveBatch(list);
    }

    @Override
    public Boolean modify(ImGroupPo groupPo) {
        return this.updateById(groupPo);
    }

    @Override
    public Boolean removeOne(Long groupId) {
        return this.removeById(groupId);
    }

    public long queryCount() {
        return imGroupMapper.selectCount(null);
    }

}
