package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImUserStickerMapper;
import com.xy.lucky.domain.po.ImUserStickerPo;
import com.xy.lucky.rpc.api.database.sticker.ImUserStickerDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.Collections;
import java.util.List;

/**
 * 用户收藏表情持久化 Dubbo 实现。
 */
@DubboService
@RequiredArgsConstructor
public class ImUserStickerService extends ServiceImpl<ImUserStickerMapper, ImUserStickerPo>
        implements ImUserStickerDubboService {

    private final ImUserStickerMapper userStickerMapper;

    @Override
    public List<ImUserStickerPo> listByUser(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return list(Wrappers.<ImUserStickerPo>lambdaQuery()
                .eq(ImUserStickerPo::getUserId, userId)
                .orderByAsc(ImUserStickerPo::getSort)
                .orderByDesc(ImUserStickerPo::getCreateTime));
    }

    @Override
    public long countByUser(Long userId) {
        if (userId == null) {
            return 0L;
        }
        return count(Wrappers.<ImUserStickerPo>lambdaQuery().eq(ImUserStickerPo::getUserId, userId));
    }

    @Override
    public int findMaxSortByUser(Long userId) {
        return userId == null ? 0 : userStickerMapper.findMaxSortByUser(userId);
    }

    @Override
    public ImUserStickerPo persist(ImUserStickerPo po) {
        saveOrUpdate(po);
        return po;
    }

    @Override
    public boolean removeByIdAndUser(String id, Long userId) {
        if (id == null || id.isBlank() || userId == null) {
            return false;
        }
        // 带 user_id 条件删除，防越权删他人收藏
        return remove(Wrappers.<ImUserStickerPo>lambdaQuery()
                .eq(ImUserStickerPo::getId, id)
                .eq(ImUserStickerPo::getUserId, userId));
    }
}
