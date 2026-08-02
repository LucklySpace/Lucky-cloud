package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImAuthTokenMapper;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.po.ImAuthTokenPo;
import com.xy.lucky.rpc.api.database.auth.ImAuthTokenDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.util.StringUtils;

@Slf4j
@DubboService
@RequiredArgsConstructor
public class ImAuthTokenService extends ServiceImpl<ImAuthTokenMapper, ImAuthTokenPo>
        implements ImAuthTokenDubboService {

    @Override
    public Boolean create(ImAuthTokenPo token) {
        if (token == null || !StringUtils.hasText(token.getRefreshTokenHash())) {
            return Boolean.FALSE;
        }
        try {
            boolean saved = super.save(token);
            log.debug("认证令牌写入完成: event=database.auth-token action=create status={} userId={} tokenId={}",
                    saved ? "success" : "failed", token.getUserId(), token.getTokenId());
            return saved;
        } catch (DuplicateKeyException ex) {
            log.info("认证令牌重复写入已忽略: event=database.auth-token action=create status=idempotent userId={} refreshHash={}",
                    token.getUserId(), maskHash(token.getRefreshTokenHash()));
            return Boolean.FALSE;
        }
    }

    @Override
    public Boolean markUsedByRefreshHash(String refreshTokenHash) {
        if (!StringUtils.hasText(refreshTokenHash)) {
            return Boolean.FALSE;
        }

        Wrapper<ImAuthTokenPo> updateWrapper = Wrappers.<ImAuthTokenPo>lambdaUpdate()
                .eq(ImAuthTokenPo::getRefreshTokenHash, refreshTokenHash)
                .set(ImAuthTokenPo::getIsUsed, 1)
                .set(BasePo::getUpdateTime, System.currentTimeMillis());
        boolean updated = super.update(updateWrapper);
        log.debug("刷新令牌标记已使用: event=database.auth-token action=mark-used status={} refreshHash={}",
                updated ? "success" : "failed", maskHash(refreshTokenHash));
        return updated;
    }

    @Override
    public Boolean revokeByAccessHash(String accessTokenHash, String reason) {
        if (!StringUtils.hasText(accessTokenHash)) {
            return Boolean.FALSE;
        }
        UpdateWrapper<ImAuthTokenPo> uw = new UpdateWrapper<>();
        uw.eq("access_token_hash", accessTokenHash)
                .set("revoked_at", System.currentTimeMillis())
                .set("revoke_reason", reason)
                .set("update_time", System.currentTimeMillis());
        boolean updated = super.update(uw);
        log.info("访问令牌撤销完成: event=database.auth-token action=revoke-access status={} accessHash={} reason={}",
                updated ? "success" : "failed", maskHash(accessTokenHash), reason);
        return updated;
    }

    @Override
    public Boolean revokeByRefreshHash(String refreshTokenHash, String reason) {
        if (!StringUtils.hasText(refreshTokenHash)) {
            return Boolean.FALSE;
        }
        UpdateWrapper<ImAuthTokenPo> uw = new UpdateWrapper<>();
        uw.eq("refresh_token_hash", refreshTokenHash)
                .set("revoked_at", System.currentTimeMillis())
                .set("revoke_reason", reason)
                .set("update_time", System.currentTimeMillis());
        boolean updated = super.update(uw);
        log.info("刷新令牌撤销完成: event=database.auth-token action=revoke-refresh status={} refreshHash={} reason={}",
                updated ? "success" : "failed", maskHash(refreshTokenHash), reason);
        return updated;
    }

    private String maskHash(String hash) {
        if (!StringUtils.hasText(hash) || hash.length() <= 12) {
            return "***";
        }
        return hash.substring(0, 6) + "****" + hash.substring(hash.length() - 6);
    }
}
