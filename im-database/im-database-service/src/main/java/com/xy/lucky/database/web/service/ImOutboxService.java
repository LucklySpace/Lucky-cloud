package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImOutboxPoMapper;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.rpc.api.database.outbox.ImOutboxDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;


@DubboService
@RequiredArgsConstructor
public class ImOutboxService extends ServiceImpl<ImOutboxPoMapper, ImOutboxPo> implements ImOutboxDubboService {

    private final ImOutboxPoMapper imOutboxPoMapper;

    @Override
    public List<ImOutboxPo> queryList() {
        return super.list();
    }

    @Override
    public ImOutboxPo queryOne(Long id) {
        return super.getById(id);
    }

    @Override
    public boolean createOrModify(ImOutboxPo outboxPo) {
        return super.saveOrUpdate(outboxPo);
    }

    @Override
    public Boolean create(ImOutboxPo outboxPo) {
        return super.save(outboxPo);
    }

    @Override
    public Boolean createBatch(List<ImOutboxPo> list) {
        return super.saveBatch(list);
    }

    @Override
    public Boolean modify(ImOutboxPo outboxPo) {
        return super.updateById(outboxPo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }

    @Override
    public Boolean modifyStatus(Long id, Short status, Integer attempts) {
        int a = attempts == null ? 0 : Math.max(0, attempts);
        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .set(ImOutboxPo::getOutboxStatus, status)
                .set(ImOutboxPo::getAttempts, a);
        return super.update(updateWrapper);
    }

    @Override
    public Boolean modifyToFailed(Long id, String lastError, Integer attempts) {
        String err = lastError == null ? null : (lastError.length() > 1024 ? lastError.substring(0, 1024) : lastError);
        int a = attempts == null ? 0 : Math.max(0, attempts);

        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .set(ImOutboxPo::getLastError, err)
                .set(ImOutboxPo::getAttempts, a);
        return super.update(updateWrapper);
    }

    @Override
    public List<ImOutboxPo> queryByStatus(Short status, Integer limit) {
        int lim = limit == null ? 100 : limit;
        lim = Math.max(1, Math.min(lim, 1000));

        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getOutboxStatus, status)
                .last("limit " + lim);
        return super.list(updateWrapper);
    }

    @Override
    public List<ImOutboxPo> queryByMessageIdAndStatus(Long messageId, Short status, Integer limit) {
        int lim = limit == null ? 100 : limit;
        lim = Math.max(1, Math.min(lim, 1000));

        Wrapper<ImOutboxPo> queryWrapper = Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getMessageId, messageId)
                .eq(ImOutboxPo::getOutboxStatus, status)
                .last("limit " + lim);
        return super.list(queryWrapper);
    }

}
