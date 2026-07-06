package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSessionReadCursorMapper;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import com.xy.lucky.rpc.api.database.session.ImSessionReadCursorDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSessionReadCursorService extends ServiceImpl<ImSessionReadCursorMapper, ImSessionReadCursorPo>
        implements ImSessionReadCursorDubboService {

    @Override
    public ImSessionReadCursorPo queryOne(Long id) {
        return super.getById(id);
    }

    @Override
    public ImSessionReadCursorPo queryOneByUserAndSession(Long userId, Long sessionId) {
        return super.getOne(Wrappers.<ImSessionReadCursorPo>lambdaQuery()
                .eq(ImSessionReadCursorPo::getOwnerId, userId)
                .eq(ImSessionReadCursorPo::getSessionId, sessionId));
    }

    @Override
    public List<ImSessionReadCursorPo> queryListByUserId(Long userId) {
        return super.list(Wrappers.<ImSessionReadCursorPo>lambdaQuery()
                .eq(ImSessionReadCursorPo::getOwnerId, userId));
    }

    @Override
    public Boolean create(ImSessionReadCursorPo cursorPo) {
        return super.save(cursorPo);
    }

    @Override
    public Boolean createOrModify(ImSessionReadCursorPo cursorPo) {
        ImSessionReadCursorPo existing = queryOneByUserAndSession(cursorPo.getOwnerId(), cursorPo.getSessionId());
        if (existing == null) {
            return super.save(cursorPo);
        }
        cursorPo.setId(existing.getId());
        return super.updateById(cursorPo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }
}

