package com.xy.lucky.system.function.dictionary.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.system.function.dictionary.convert.SystemDictionaryConvert;
import com.xy.lucky.system.function.dictionary.domain.SysDictItemPo;
import com.xy.lucky.system.function.dictionary.domain.SysDictTypePo;
import com.xy.lucky.system.function.dictionary.dto.DictionaryRequest;
import com.xy.lucky.system.function.dictionary.dto.DictionaryVo;
import com.xy.lucky.system.function.dictionary.mapper.SysDictItemMapper;
import com.xy.lucky.system.function.dictionary.mapper.SysDictTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class SystemDictionaryService {

    private static final int ENABLED = 1;

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;
    private final SystemDictionaryConvert dictionaryConvert;

    public List<DictionaryVo.Type> listTypes(String keyword, Integer status) {
        String normalizedKeyword = trim(keyword);
        return typeMapper.selectList(new LambdaQueryWrapper<SysDictTypePo>()
                        .eq(SysDictTypePo::getDeleted, 0)
                        .eq(status != null, SysDictTypePo::getStatus, status)
                        .and(StringUtils.hasText(normalizedKeyword), query -> query
                                .like(SysDictTypePo::getCode, normalizedKeyword)
                                .or()
                                .like(SysDictTypePo::getName, normalizedKeyword))
                        .orderByAsc(SysDictTypePo::getCode))
                .stream()
                .map(dictionaryConvert::toVo)
                .toList();
    }

    public List<DictionaryVo.Item> listItems(Long typeId, String keyword, Integer status) {
        requireType(typeId, false);
        String normalizedKeyword = trim(keyword);
        return itemMapper.selectList(new LambdaQueryWrapper<SysDictItemPo>()
                        .eq(SysDictItemPo::getDeleted, 0)
                        .eq(SysDictItemPo::getTypeId, typeId)
                        .eq(status != null, SysDictItemPo::getStatus, status)
                        .and(StringUtils.hasText(normalizedKeyword), query -> query
                                .like(SysDictItemPo::getLabel, normalizedKeyword)
                                .or()
                                .like(SysDictItemPo::getValue, normalizedKeyword))
                        .orderByAsc(SysDictItemPo::getSortOrder)
                        .orderByAsc(SysDictItemPo::getId))
                .stream()
                .map(dictionaryConvert::toVo)
                .toList();
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public DictionaryVo.Type saveType(DictionaryRequest.TypeSave request) {
        SysDictTypePo type = request.id() == null ? new SysDictTypePo() : requireType(request.id(), false);
        String code = normalizeCode(request.code());
        Long duplicateCount = typeMapper.selectCount(new LambdaQueryWrapper<SysDictTypePo>()
                .eq(SysDictTypePo::getDeleted, 0)
                .eq(SysDictTypePo::getCode, code)
                .ne(request.id() != null, SysDictTypePo::getId, request.id()));
        if (duplicateCount > 0) {
            throw new IllegalArgumentException("字典编码已存在");
        }

        OffsetDateTime now = OffsetDateTime.now();
        type.setCode(code);
        type.setName(trim(request.name()));
        type.setDescription(trim(request.description()));
        type.setStatus(defaultValue(request.status(), ENABLED));
        type.setBuiltIn(type.getBuiltIn() == null ? 0 : type.getBuiltIn());
        type.setUpdatedAt(now);
        type.setDeleted(0);
        if (type.getId() == null) {
            type.setCreatedAt(now);
            typeMapper.insert(type);
        } else {
            typeMapper.updateById(type);
        }
        return dictionaryConvert.toVo(type);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteType(Long typeId) {
        SysDictTypePo type = requireType(typeId, false);
        if (Integer.valueOf(1).equals(type.getBuiltIn())) {
            throw new IllegalArgumentException("内置字典不能删除");
        }
        if (itemMapper.selectCount(new LambdaQueryWrapper<SysDictItemPo>()
                .eq(SysDictItemPo::getDeleted, 0)
                .eq(SysDictItemPo::getTypeId, typeId)) > 0) {
            throw new IllegalArgumentException("请先删除字典项");
        }
        type.setDeleted(1);
        type.setUpdatedAt(OffsetDateTime.now());
        return typeMapper.updateById(type) > 0;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public DictionaryVo.Item saveItem(DictionaryRequest.ItemSave request) {
        requireType(request.typeId(), true);
        SysDictItemPo item = request.id() == null ? new SysDictItemPo() : requireItem(request.id());
        if (item.getId() != null && !item.getTypeId().equals(request.typeId())) {
            throw new IllegalArgumentException("不能变更字典项所属字典");
        }
        String value = trim(request.value());
        Long duplicateCount = itemMapper.selectCount(new LambdaQueryWrapper<SysDictItemPo>()
                .eq(SysDictItemPo::getDeleted, 0)
                .eq(SysDictItemPo::getTypeId, request.typeId())
                .eq(SysDictItemPo::getValue, value)
                .ne(request.id() != null, SysDictItemPo::getId, request.id()));
        if (duplicateCount > 0) {
            throw new IllegalArgumentException("同一字典下的字典值不能重复");
        }

        OffsetDateTime now = OffsetDateTime.now();
        int defaultItem = defaultValue(request.defaultItem(), 0);
        if (defaultItem == 1) {
            clearDefaultItem(request.typeId(), request.id(), now);
        }
        item.setTypeId(request.typeId());
        item.setLabel(trim(request.label()));
        item.setValue(value);
        item.setDescription(trim(request.description()));
        item.setTagType(trim(request.tagType()));
        item.setSortOrder(defaultValue(request.sortOrder(), 0));
        item.setDefaultItem(defaultItem);
        item.setStatus(defaultValue(request.status(), ENABLED));
        item.setUpdatedAt(now);
        item.setDeleted(0);
        if (item.getId() == null) {
            item.setCreatedAt(now);
            itemMapper.insert(item);
        } else {
            itemMapper.updateById(item);
        }
        return dictionaryConvert.toVo(item);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteItem(Long itemId) {
        SysDictItemPo item = requireItem(itemId);
        item.setDeleted(1);
        item.setDefaultItem(0);
        item.setUpdatedAt(OffsetDateTime.now());
        return itemMapper.updateById(item) > 0;
    }

    private void clearDefaultItem(Long typeId, Long excludeId, OffsetDateTime now) {
        List<SysDictItemPo> defaultItems = itemMapper.selectList(new LambdaQueryWrapper<SysDictItemPo>()
                .eq(SysDictItemPo::getDeleted, 0)
                .eq(SysDictItemPo::getTypeId, typeId)
                .eq(SysDictItemPo::getDefaultItem, 1)
                .ne(excludeId != null, SysDictItemPo::getId, excludeId));
        defaultItems.forEach(item -> {
            item.setDefaultItem(0);
            item.setUpdatedAt(now);
            itemMapper.updateById(item);
        });
    }

    private SysDictTypePo requireType(Long typeId, boolean requireEnabled) {
        SysDictTypePo type = typeMapper.selectById(typeId);
        if (type == null || Integer.valueOf(1).equals(type.getDeleted())) {
            throw new IllegalArgumentException("字典类型不存在");
        }
        if (requireEnabled && !Integer.valueOf(ENABLED).equals(type.getStatus())) {
            throw new IllegalArgumentException("字典类型已停用");
        }
        return type;
    }

    private SysDictItemPo requireItem(Long itemId) {
        SysDictItemPo item = itemMapper.selectById(itemId);
        if (item == null || Integer.valueOf(1).equals(item.getDeleted())) {
            throw new IllegalArgumentException("字典项不存在");
        }
        return item;
    }

    private String normalizeCode(String code) {
        return trim(code).toLowerCase(Locale.ROOT);
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private int defaultValue(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }
}
