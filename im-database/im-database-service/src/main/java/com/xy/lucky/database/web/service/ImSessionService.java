package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSessionMapper;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSessionService extends ServiceImpl<ImSessionMapper, ImSessionPo>
        implements ImSessionDubboService {

    @Override
    public ImSessionPo queryOne(Long sessionId) {
        return super.getById(sessionId);
    }

    @Override
    public List<ImSessionPo> queryListByIds(List<Long> sessionIds) {
        return super.listByIds(sessionIds);
    }

    @Override
    public ImSessionPo queryOneBySingleUsers(Long userAId, Long userBId) {
        if (userAId == null || userBId == null) {
            return null;
        }
        long a = Math.min(userAId, userBId);
        long b = Math.max(userAId, userBId);
        return super.getOne(
                Wrappers.<ImSessionPo>lambdaQuery()
                        .eq(ImSessionPo::getUserAId, a)
                        .eq(ImSessionPo::getUserBId, b)
        );
    }

    @Override
    public ImSessionPo queryOneByGroupId(Long groupId) {
        if (groupId == null) {
            return null;
        }
        return super.getOne(
                Wrappers.<ImSessionPo>lambdaQuery()
                        .eq(ImSessionPo::getGroupId, groupId)
        );
    }

    @Override
    public Boolean create(ImSessionPo sessionPo) {
        return super.save(sessionPo);
    }

    @Override
    public Boolean createBatch(List<ImSessionPo> sessionPoList) {
        return super.saveBatch(sessionPoList);
    }

    @Override
    public Boolean modify(ImSessionPo sessionPo) {
        return super.updateById(sessionPo);
    }

    @Override
    public Boolean removeOne(Long sessionId) {
        return super.removeById(sessionId);
    }
}
