package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImStickerPackMapper;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerPackDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;

/**
 * 表情包持久化 Dubbo 实现。原 im-platform StickerPackRepository(JPA) 迁入。
 */
@DubboService
@RequiredArgsConstructor
public class ImStickerPackService extends ServiceImpl<ImStickerPackMapper, StickerPackPo>
        implements ImStickerPackDubboService {

    private final ImStickerPackMapper stickerPackMapper;

    @Override
    public StickerPackPo findByCode(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        return getOne(Wrappers.<StickerPackPo>lambdaQuery().eq(StickerPackPo::getCode, code));
    }

    @Override
    public StickerPackPo findById(String id) {
        return StringUtils.hasText(id) ? getById(id) : null;
    }

    @Override
    public boolean existsByCode(String code) {
        if (!StringUtils.hasText(code)) {
            return false;
        }
        return count(Wrappers.<StickerPackPo>lambdaQuery().eq(StickerPackPo::getCode, code)) > 0;
    }

    @Override
    public List<StickerPackPo> findAllOrderByHeatDesc() {
        return list(Wrappers.<StickerPackPo>lambdaQuery().orderByDesc(StickerPackPo::getHeat));
    }

    @Override
    public List<StickerPackPo> findByIds(Collection<String> ids) {
        return CollectionUtils.isEmpty(ids) ? List.of() : listByIds(ids);
    }

    @Override
    public int incrementHeat(String id, long delta) {
        if (!StringUtils.hasText(id)) {
            return 0;
        }
        return stickerPackMapper.incrementHeat(id, delta);
    }

    @Override
    public StickerPackPo persist(StickerPackPo po) {
        saveOrUpdate(po);
        return po;
    }
}
