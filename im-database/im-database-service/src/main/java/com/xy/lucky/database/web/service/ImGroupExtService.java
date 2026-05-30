package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupExtMapper;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import org.apache.dubbo.config.annotation.DubboService;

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
    public Boolean create(ImGroupExtPo groupExtPo) {
        return this.save(groupExtPo);
    }

    @Override
    public Boolean createOrModify(ImGroupExtPo groupExtPo) {
        return this.saveOrUpdate(groupExtPo);
    }

    @Override
    public Boolean modify(ImGroupExtPo groupExtPo) {
        return this.updateById(groupExtPo);
    }

    @Override
    public Boolean removeOne(Long groupId) {
        return this.removeById(groupId);
    }
}
