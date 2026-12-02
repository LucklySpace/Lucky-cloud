package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImStickerMapper;
import com.xy.lucky.database.web.mapper.ImStickerPackMapper;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 表情条目持久化 Dubbo 实现。原 im-platform StickerRepository(JPA) 迁入。
 * <p>
 * 消费方是使用端（im-business）：条目本身无 enabled 列，可见性随所属包——包禁用则包内条目在
 * {@link #findByPackIdOrderBySort}/{@link #findByIds} 中一并不可见（消息内嵌的历史 url 不受影响）。
 */
@DubboService
@RequiredArgsConstructor
public class ImStickerService extends ServiceImpl<ImStickerMapper, StickerPo>
        implements ImStickerDubboService {

    private final ImStickerMapper stickerMapper;
    private final ImStickerPackMapper stickerPackMapper;

    @Override
    public List<StickerPo> findByPackIdOrderBySort(String packId) {
        if (!StringUtils.hasText(packId) || !enabledPackIds(List.of(packId)).contains(packId)) {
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
        List<StickerPo> items = listByIds(ids);
        if (items.isEmpty()) {
            return items;
        }
        Set<String> enabledPacks = enabledPackIds(items.stream()
                .map(StickerPo::getPackId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return items.stream()
                .filter(item -> enabledPacks.contains(item.getPackId()))
                .toList();
    }

    /** 给定包 id 中当前启用的子集（一次 IN 查询，只投影 id）。 */
    private Set<String> enabledPackIds(Collection<String> packIds) {
        if (packIds.isEmpty()) {
            return Collections.emptySet();
        }
        return stickerPackMapper.selectList(Wrappers.<StickerPackPo>lambdaQuery()
                        .select(StickerPackPo::getId)
                        .in(StickerPackPo::getId, packIds)
                        .eq(StickerPackPo::getEnabled, true))
                .stream()
                .map(StickerPackPo::getId)
                .collect(Collectors.toSet());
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
