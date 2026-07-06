package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSessionMapper;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.support.ImSessionSupport;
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
        if (userAId.equals(userBId)) {
            return null;
        }
        long[] pair = ImSessionSupport.normalizeUserPair(userAId, userBId);
        long a = pair[0];
        long b = pair[1];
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
        rejectInvalidSingleSession(sessionPo);
        return super.save(sessionPo);
    }

    @Override
    public Boolean createBatch(List<ImSessionPo> sessionPoList) {
        if (sessionPoList != null) {
            for (ImSessionPo sessionPo : sessionPoList) {
                rejectInvalidSingleSession(sessionPo);
            }
        }
        return super.saveBatch(sessionPoList);
    }

    /**
     * 单聊 session 禁止 user_a_id = user_b_id（自己对自己）。
     */
    private void rejectInvalidSingleSession(ImSessionPo sessionPo) {
        if (sessionPo == null || !ImSessionSupport.isSingleSession(sessionPo)) {
            return;
        }
        Long userAId = sessionPo.getUserAId();
        Long userBId = sessionPo.getUserBId();
        if (userAId == null || userBId == null) {
            return;
        }
        ImSessionSupport.validateSingleUsers(userAId, userBId);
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
