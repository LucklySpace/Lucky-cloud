package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImLoginAuditMapper;
import com.xy.lucky.domain.po.ImLoginAuditPo;
import com.xy.lucky.rpc.api.database.loginaudit.ImLoginAuditDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 登录审计服务（Dubbo provider，业务库 im-core）。
 */
@DubboService
@RequiredArgsConstructor
public class ImLoginAuditService extends ServiceImpl<ImLoginAuditMapper, ImLoginAuditPo>
        implements ImLoginAuditDubboService {

    @Override
    public boolean record(ImLoginAuditPo audit) {
        return super.save(audit);
    }

    @Override
    public List<ImLoginAuditPo> recentByUser(Long userId, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        Page<ImLoginAuditPo> page = super.getBaseMapper().selectPage(
                Page.of(1, size),
                new LambdaQueryWrapper<ImLoginAuditPo>()
                        .eq(ImLoginAuditPo::getUserId, userId)
                        .eq(ImLoginAuditPo::getResult, "SUCCESS")
                        .eq(ImLoginAuditPo::getDeleted, false)
                        .orderByDesc(ImLoginAuditPo::getCreateTime));
        return page.getRecords();
    }
}
