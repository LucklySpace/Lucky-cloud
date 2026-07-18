package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImUserStickerPackMapper;
import com.xy.lucky.domain.po.ImUserStickerPackPo;
import com.xy.lucky.rpc.api.database.sticker.ImUserStickerPackDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;

/**
 * 用户收藏表情包（用户↔平台包 关联）持久化 Dubbo 实现。
 */
@DubboService
@RequiredArgsConstructor
public class ImUserStickerPackService extends ServiceImpl<ImUserStickerPackMapper, ImUserStickerPackPo>
        implements ImUserStickerPackDubboService {

    private final ImUserStickerPackMapper userStickerPackMapper;

    @Override
    public List<String> listPackIds(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return list(Wrappers.<ImUserStickerPackPo>lambdaQuery()
                .select(ImUserStickerPackPo::getPackId)
                .eq(ImUserStickerPackPo::getUserId, userId)
                .orderByAsc(ImUserStickerPackPo::getSort))
                .stream().map(ImUserStickerPackPo::getPackId).toList();
    }

    @Override
    public boolean isCollected(Long userId, String packId) {
        if (userId == null || !StringUtils.hasText(packId)) {
            return false;
        }
        return exists(Wrappers.<ImUserStickerPackPo>lambdaQuery()
                .eq(ImUserStickerPackPo::getUserId, userId)
                .eq(ImUserStickerPackPo::getPackId, packId));
    }

    @Override
    public long countByUser(Long userId) {
        return userId == null ? 0L
                : count(Wrappers.<ImUserStickerPackPo>lambdaQuery().eq(ImUserStickerPackPo::getUserId, userId));
    }

    @Override
    public boolean collect(Long userId, String packId) {
        if (userId == null || !StringUtils.hasText(packId) || isCollected(userId, packId)) {
            return false;
        }
        ImUserStickerPackPo po = ImUserStickerPackPo.builder()
                .userId(userId)
                .packId(packId)
                .sort(userStickerPackMapper.findMaxSortByUser(userId) + 1)
                .build();
        return save(po);
    }

    @Override
    public boolean uncollect(Long userId, String packId) {
        if (userId == null || !StringUtils.hasText(packId)) {
            return false;
        }
        return remove(Wrappers.<ImUserStickerPackPo>lambdaQuery()
                .eq(ImUserStickerPackPo::getUserId, userId)
                .eq(ImUserStickerPackPo::getPackId, packId));
    }
}
