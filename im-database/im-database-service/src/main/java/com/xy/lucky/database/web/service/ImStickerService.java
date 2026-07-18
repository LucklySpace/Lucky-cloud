package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImStickerMapper;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 表情条目持久化 Dubbo 实现。原 im-platform StickerRepository(JPA) 迁入。
 */
@DubboService
@RequiredArgsConstructor
public class ImStickerService extends ServiceImpl<ImStickerMapper, StickerPo>
        implements ImStickerDubboService {

    private final ImStickerMapper stickerMapper;

    @Override
    public List<StickerPo> findByPackIdOrderBySort(String packId) {
        if (!StringUtils.hasText(packId)) {
            return Collections.emptyList();
        }
        return list(Wrappers.<StickerPo>lambdaQuery()
                .eq(StickerPo::getPackId, packId)
                .orderByAsc(StickerPo::getSort));
    }

    @Override
    public StickerPo findByPackIdAndName(String packId, String name) {
        if (!StringUtils.hasText(packId) || !StringUtils.hasText(name)) {
            return null;
        }
        return getOne(Wrappers.<StickerPo>lambdaQuery()
                .eq(StickerPo::getPackId, packId)
                .eq(StickerPo::getName, name));
    }

    @Override
    public int findMaxSortByPackId(String packId) {
        return StringUtils.hasText(packId) ? stickerMapper.findMaxSortByPackId(packId) : 0;
    }

    @Override
    public StickerPo findById(String id) {
        return StringUtils.hasText(id) ? getById(id) : null;
    }

    @Override
    public List<StickerPo> findByIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return listByIds(ids);
    }

    @Override
    public StickerPo persist(StickerPo po) {
        saveOrUpdate(po);
        return po;
    }

    @Override
    public boolean removeById(String id) {
        return StringUtils.hasText(id) && stickerMapper.deleteById(id) > 0;
    }
}
