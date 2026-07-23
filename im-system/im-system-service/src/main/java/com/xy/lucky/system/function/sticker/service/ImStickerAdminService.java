package com.xy.lucky.system.function.sticker.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.domain.po.ImUserStickerPackPo;
import com.xy.lucky.domain.po.ImUserStickerPo;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.sticker.convert.StickerAdminConvert;
import com.xy.lucky.system.function.sticker.dto.StickerQuery;
import com.xy.lucky.system.function.sticker.mapper.StickerAdminMapper;
import com.xy.lucky.system.function.sticker.mapper.StickerPackAdminMapper;
import com.xy.lucky.system.function.sticker.mapper.UserStickerAdminMapper;
import com.xy.lucky.system.function.sticker.mapper.UserStickerPackAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserDataAdminMapper;
import com.xy.lucky.system.function.sticker.dto.StickerAdminVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ImStickerAdminService {

    private final StickerPackAdminMapper stickerPackMapper;
    private final StickerAdminMapper stickerMapper;
    private final StickerAdminConvert stickerAdminConvert;
    private final UserStickerAdminMapper userStickerMapper;
    private final UserStickerPackAdminMapper userStickerPackMapper;
    private final ImUserAdminMapper userMapper;
    private final ImUserDataAdminMapper userDataMapper;

    public Page<StickerPackPo> pagePacks(StickerQuery query) {
        QueryWrapper<StickerPackPo> wrapper = new QueryWrapper<StickerPackPo>()
                .eq(query.enabled() != null, "enabled", query.enabled())
                .orderByDesc("heat")
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "code", "name", "description");
        return AdminPageSupport.page(stickerPackMapper, wrapper, query);
    }

    public List<LookupOption> lookupPacks(String keyword) {
        LambdaQueryWrapper<StickerPackPo> wrapper = new LambdaQueryWrapper<StickerPackPo>()
                .select(StickerPackPo::getId, StickerPackPo::getCode, StickerPackPo::getName)
                .orderByDesc(StickerPackPo::getHeat)
                .orderByDesc(StickerPackPo::getCreateTime)
                .last("LIMIT 20");
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(StickerPackPo::getName, keyword)
                    .or()
                    .like(StickerPackPo::getCode, keyword));
        }
        return stickerPackMapper.selectList(wrapper).stream()
                .map(pack -> new LookupOption(pack.getId(), formatPackOption(pack)))
                .toList();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean savePack(StickerPackPo request) {
        if (request.getId() == null) {
            if (!StringUtils.hasText(request.getCode())) {
                request.setCode(UUID.randomUUID().toString().replace("-", ""));
            }
            return stickerPackMapper.insert(request) > 0;
        }
        return stickerPackMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePack(String id) {
        stickerMapper.delete(new QueryWrapper<StickerPo>().eq("pack_id", id));
        return stickerPackMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePacks(List<String> ids) {
        ids.forEach(id -> stickerMapper.delete(new QueryWrapper<StickerPo>().eq("pack_id", id)));
        return stickerPackMapper.deleteBatchIds(ids) > 0;
    }

    public Page<StickerPo> pageStickers(StickerQuery query) {
        QueryWrapper<StickerPo> wrapper = new QueryWrapper<StickerPo>()
                .eq(query.packId() != null, "pack_id", query.packId())
                .orderByAsc("sort")
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "name", "tags");
        return AdminPageSupport.page(stickerMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveSticker(StickerPo request) {
        if (request.getId() != null) {
            return stickerMapper.updateById(request) > 0;
        }
        // 落库防重：同一表情包内相同图片(url，由内容哈希对象键生成，稳定唯一)已存在则跳过，幂等视为成功
        if (StringUtils.hasText(request.getPackId()) && StringUtils.hasText(request.getUrl())) {
            Long exists = stickerMapper.selectCount(new QueryWrapper<StickerPo>()
                    .eq("pack_id", request.getPackId())
                    .eq("url", request.getUrl()));
            if (exists != null && exists > 0) {
                return true;
            }
        }
        return stickerMapper.insert(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSticker(String id) {
        return stickerMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteStickers(List<String> ids) {
        return stickerMapper.deleteBatchIds(ids) > 0;
    }

    public Page<StickerAdminVo.UserSticker> pageUserStickers(StickerQuery query) {
        QueryWrapper<ImUserStickerPo> wrapper = new QueryWrapper<ImUserStickerPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByAsc("sort")
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "name", "url", "content_type");
        Page<ImUserStickerPo> page = AdminPageSupport.page(userStickerMapper, wrapper, query);
        List<StickerAdminVo.UserSticker> records = page.getRecords().stream().map(stickerAdminConvert::toVo).toList();
        return buildPage(page, enrichUserSticker(records));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUserSticker(ImUserStickerPo request) {
        validateUserId(request.getUserId());
        if (request.getId() != null) {
            return userStickerMapper.updateById(request) > 0;
        }
        if (!StringUtils.hasText(request.getUrl())) {
            throw new IllegalArgumentException("表情 URL 不能为空");
        }
        Long exists = userStickerMapper.selectCount(new QueryWrapper<ImUserStickerPo>()
                .eq("user_id", request.getUserId())
                .eq("url", request.getUrl()));
        if (exists != null && exists > 0) {
            return true;
        }
        if (request.getSort() == null) {
            request.setSort(userStickerMapper.maxSort(request.getUserId()) + 1);
        }
        return userStickerMapper.insert(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserSticker(String id) {
        return userStickerMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserStickers(List<String> ids) {
        return userStickerMapper.deleteBatchIds(ids) > 0;
    }

    public Page<StickerAdminVo.UserStickerPack> pageUserStickerPacks(StickerQuery query) {
        List<String> packIds = resolvePackIds(query.keyword());
        if (StringUtils.hasText(query.keyword()) && packIds.isEmpty()) {
            Page<StickerAdminVo.UserStickerPack> empty = new Page<>(query.current(), query.size(), 0);
            empty.setRecords(List.of());
            return empty;
        }
        QueryWrapper<ImUserStickerPackPo> wrapper = new QueryWrapper<ImUserStickerPackPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(StringUtils.hasText(query.packId()), "pack_id", query.packId())
                .in(!packIds.isEmpty(), "pack_id", packIds)
                .orderByAsc("sort")
                .orderByDesc("create_time");
        Page<ImUserStickerPackPo> page = AdminPageSupport.page(userStickerPackMapper, wrapper, query);
        List<StickerAdminVo.UserStickerPack> records = page.getRecords().stream().map(stickerAdminConvert::toVo).toList();
        return buildPage(page, enrichUserStickerPack(records));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUserStickerPack(ImUserStickerPackPo request) {
        validateUserId(request.getUserId());
        if (!StringUtils.hasText(request.getPackId())) {
            throw new IllegalArgumentException("表情包 ID 不能为空");
        }
        if (request.getId() != null) {
            return userStickerPackMapper.updateById(request) > 0;
        }
        Long exists = userStickerPackMapper.selectCount(new QueryWrapper<ImUserStickerPackPo>()
                .eq("user_id", request.getUserId())
                .eq("pack_id", request.getPackId()));
        if (exists != null && exists > 0) {
            return true;
        }
        if (request.getSort() == null) {
            request.setSort(userStickerPackMapper.maxSort(request.getUserId()) + 1);
        }
        return userStickerPackMapper.insert(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserStickerPack(String id) {
        return userStickerPackMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserStickerPacks(List<String> ids) {
        return userStickerPackMapper.deleteBatchIds(ids) > 0;
    }

    private String formatPackOption(StickerPackPo pack) {
        String name = StringUtils.hasText(pack.getName()) ? pack.getName() : "未命名表情包";
        return name + " (" + pack.getId() + ")";
    }

    private List<String> resolvePackIds(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return Collections.emptyList();
        }
        return stickerPackMapper.selectList(new LambdaQueryWrapper<StickerPackPo>()
                        .select(StickerPackPo::getId)
                        .like(StickerPackPo::getName, keyword)
                        .or()
                        .like(StickerPackPo::getCode, keyword)
                        .or()
                        .like(StickerPackPo::getDescription, keyword)
                        .last("LIMIT 500"))
                .stream()
                .map(StickerPackPo::getId)
                .filter(StringUtils::hasText)
                .toList();
    }

    private List<StickerAdminVo.UserSticker> enrichUserSticker(List<StickerAdminVo.UserSticker> records) {
        UserLookup users = lookupUsers(records.stream().map(StickerAdminVo.UserSticker::userId).toList());
        return records.stream()
                .map(item -> {
                    ImUserPo user = users.users().get(item.userId());
                    ImUserDataPo data = users.data().get(item.userId());
                    return new StickerAdminVo.UserSticker(
                            item.id(), item.userId(), user == null ? null : user.getUserName(),
                            data == null ? null : data.getNickname(), data == null ? null : data.getAvatar(),
                            item.name(), item.bucket(), item.objectKey(), item.url(), item.contentType(),
                            item.fileSize(), item.sort(), item.createTime());
                })
                .toList();
    }

    private List<StickerAdminVo.UserStickerPack> enrichUserStickerPack(List<StickerAdminVo.UserStickerPack> records) {
        UserLookup users = lookupUsers(records.stream().map(StickerAdminVo.UserStickerPack::userId).toList());
        Map<String, StickerPackPo> packs = lookupPacksByIds(records.stream().map(StickerAdminVo.UserStickerPack::packId).toList());
        return records.stream()
                .map(item -> {
                    ImUserPo user = users.users().get(item.userId());
                    ImUserDataPo data = users.data().get(item.userId());
                    StickerPackPo pack = packs.get(item.packId());
                    return new StickerAdminVo.UserStickerPack(
                            item.id(), item.userId(), user == null ? null : user.getUserName(),
                            data == null ? null : data.getNickname(), data == null ? null : data.getAvatar(),
                            item.packId(), pack == null ? null : pack.getCode(), pack == null ? null : pack.getName(),
                            pack == null ? null : pack.getUrl(), pack == null ? null : pack.getEnabled(),
                            item.sort(), item.createTime());
                })
                .toList();
    }

    private UserLookup lookupUsers(List<Long> userIds) {
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return new UserLookup(Map.of(), Map.of());
        }
        Map<Long, ImUserPo> users = userMapper.selectList(new LambdaQueryWrapper<ImUserPo>()
                        .select(ImUserPo::getUserId, ImUserPo::getUserName)
                        .in(ImUserPo::getUserId, ids))
                .stream()
                .collect(Collectors.toMap(ImUserPo::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, ImUserDataPo> data = userDataMapper.selectList(new LambdaQueryWrapper<ImUserDataPo>()
                        .select(ImUserDataPo::getUserId, ImUserDataPo::getNickname, ImUserDataPo::getAvatar)
                        .in(ImUserDataPo::getUserId, ids))
                .stream()
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
        return new UserLookup(users, data);
    }

    private Map<String, StickerPackPo> lookupPacksByIds(List<String> packIds) {
        List<String> ids = packIds.stream().filter(StringUtils::hasText).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return stickerPackMapper.selectList(new LambdaQueryWrapper<StickerPackPo>()
                        .select(StickerPackPo::getId, StickerPackPo::getCode, StickerPackPo::getName,
                                StickerPackPo::getUrl, StickerPackPo::getEnabled)
                        .in(StickerPackPo::getId, ids))
                .stream()
                .collect(Collectors.toMap(StickerPackPo::getId, Function.identity(), (a, b) -> a));
    }

    private <S, T> Page<T> buildPage(Page<S> source, List<T> records) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        target.setRecords(records);
        return target;
    }

    private void validateUserId(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("用户 ID 不能为空");
        }
    }

    private record UserLookup(Map<Long, ImUserPo> users, Map<Long, ImUserDataPo> data) {
    }
}
