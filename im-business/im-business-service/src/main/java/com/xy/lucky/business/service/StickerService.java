package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.business.api.vo.sticker.StickerRespVo;
import com.xy.lucky.business.api.vo.sticker.StickerVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.domain.mapper.StickerVoMapper;
import com.xy.lucky.business.exception.StickerException;
import com.xy.lucky.business.api.dto.sticker.FavoriteStickerDto;
import com.xy.lucky.business.api.vo.sticker.UserStickerVo;
import com.xy.lucky.domain.po.ImUserStickerPo;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImStickerPackDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImUserStickerDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImUserStickerPackDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 表情包「使用端」服务（用户侧只读）。
 * <p>职责拆分：表情包「管理端」（创建/上传/封面/启用/删除等运营 CRUD）保留在 im-platform（JPA 直连 + 本地 OSS）；
 * im-business 仅提供用户查询/浏览/下载，持久化经 im-database Dubbo 读取同一批表情表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StickerService {

    @DubboReference
    private ImStickerPackDubboService stickerPackDubboService;

    @DubboReference
    private ImStickerDubboService stickerDubboService;

    @DubboReference
    private ImUserStickerDubboService userStickerDubboService;

    @DubboReference
    private ImUserStickerPackDubboService userStickerPackDubboService;

    private final StickerVoMapper stickerVoMapper;

    private final StickerRedisCache stickerCache;

    private final LockExecutor lockExecutor;

    /** 分布式锁前缀 */
    private static final String LOCK_PREFIX = "lock:sticker:";
    /** 单用户收藏图片上限，防滥用。 */
    private static final long MAX_FAVORITES = 500L;
    /** 单用户收藏表情包上限。 */
    private static final long MAX_COLLECTED_PACKS = 200L;

    /**
     * 列出所有表情包（按热度）
     */
    public List<StickerPackVo> listPacks() {
        List<StickerPackVo> cached = stickerCache.getPacks();
        if (cached != null) {
            return cached;
        }
        List<StickerPackVo> list = stickerPackDubboService.findAllOrderByHeatDesc().stream()
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
        stickerCache.putPacks(list);
        return list;
    }

    /**
     * 列出指定表情包中的所有表情（走 Redis 快照，未命中回源）
     */
    public List<StickerVo> listStickers(String packId) {
        List<StickerVo> cached = stickerCache.getPackItems(packId);
        if (cached != null) {
            return cached;
        }
        List<StickerVo> list = stickerDubboService.findByPackIdOrderBySort(packId).stream()
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
        stickerCache.putPackItems(packId, list);
        return list;
    }

    /**
     * 查询表情包详情（含表情列表）
     */
    public StickerRespVo getPackId(String packId) {
        StickerRespVo vo = stickerVoMapper.toRespVo(requireEnabledPack(packId));
        List<StickerVo> list = listStickers(packId); // 复用包内表情缓存
        if (!list.isEmpty()) {
            vo.setStickers(list);
        }
        return vo;
    }

    /**
     * 使用端可见性门：不存在或已被管理端禁用的包一律按「不存在」处理（不可浏览、不可收藏）。
     * 列表/批量读路径的同一过滤在 im-database 侧完成（findAllOrderByHeatDesc/findByIds/findByPackIdOrderBySort）。
     */
    private StickerPackPo requireEnabledPack(String packId) {
        StickerPackPo pack = stickerPackDubboService.findById(packId);
        if (pack == null || !Boolean.TRUE.equals(pack.getEnabled())) {
            throw new StickerException(ResultCode.STICKER_NOT_FOUND, "表情包不存在");
        }
        return pack;
    }

    /**
     * 查询单个表情详情（含 url）——走批量缓存路径。
     */
    public StickerVo getSticker(String emojiId) {
        List<StickerVo> list = getStickers(List.of(emojiId));
        if (list.isEmpty()) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情不存在");
        }
        return list.get(0);
    }

    /**
     * 批量查询表情详情（高并发核心）：先命中 Redis 快照，未命中的一次性回源 DB 并回填。
     * 返回按去重后的请求顺序，跳过不存在的 id。
     */
    public List<StickerVo> getStickers(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> uniq = new LinkedHashSet<>();
        for (String id : ids) {
            if (StringUtils.hasText(id)) {
                uniq.add(id);
            }
        }
        if (uniq.isEmpty()) {
            return List.of();
        }
        Map<String, StickerVo> found = new HashMap<>(stickerCache.getItems(uniq));
        List<String> misses = new ArrayList<>();
        for (String id : uniq) {
            if (!found.containsKey(id)) {
                misses.add(id);
            }
        }
        if (!misses.isEmpty()) {
            List<StickerVo> loaded = stickerDubboService.findByIds(misses).stream()
                    .map(stickerVoMapper::toVo)
                    .collect(Collectors.toList());
            stickerCache.putItems(loaded);
            for (StickerVo v : loaded) {
                found.put(v.getStickerId(), v);
            }
        }
        List<StickerVo> result = new ArrayList<>(uniq.size());
        for (String id : uniq) {
            StickerVo v = found.get(id);
            if (v != null) {
                result.add(v);
            }
        }
        return result;
    }

    /**
     * 获取表情：热度自增并 302 重定向到对象 URL（用户使用统计）。
     */
    public ResponseEntity<Void> downloadSticker(String emojiId) {
        StickerPo emo = stickerDubboService.findById(emojiId);
        if (emo == null) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情不存在");
        }
        try {
            stickerPackDubboService.incrementHeat(emo.getPackId(), 1L);
        } catch (Exception e) {
            log.warn("热度更新失败 packId={} err={}", emo.getPackId(), e.getMessage());
        }
        if (!StringUtils.hasText(emo.getUrl())) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情 URL 不存在");
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(emo.getUrl())).build();
    }

    // ==================== 收藏表情（用户个人） ====================

    /** 列出用户收藏表情。 */
    public List<UserStickerVo> listFavorites(Long userId) {
        return userStickerDubboService.listByUser(userId).stream()
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
    }

    /**
     * 收藏用户自己的一张图片：图片上传 / 消息转储（均只登记 url 引用）。
     * 与平台表情包无关——不支持收藏包内表情。
     */
    public UserStickerVo addFavorite(FavoriteStickerDto dto) {
        Long userId = dto.getUserId();
        if (!StringUtils.hasText(dto.getUrl())) {
            throw new StickerException(ResultCode.PARAM_ERROR, "图片 URL 不能为空");
        }
        // 按 userId 加锁：上限检查、maxSort 读取与写入必须在同一临界区，
        // 否则并发收藏会突破 MAX_FAVORITES、且 sort=maxSort+1 会撞出重复 sort。
        return lockExecutor.execute(LOCK_PREFIX + "fav:" + userId, () -> {
            if (userStickerDubboService.countByUser(userId) >= MAX_FAVORITES) {
                throw new StickerException(ResultCode.STICKER_OPERATION_FAILED, "收藏已达上限（" + MAX_FAVORITES + "）");
            }
            ImUserStickerPo po = ImUserStickerPo.builder()
                    .userId(userId)
                    .name(dto.getName())
                    .bucket(dto.getBucket())
                    .objectKey(dto.getObjectKey())
                    .url(dto.getUrl())
                    .contentType(dto.getContentType())
                    .fileSize(dto.getFileSize())
                    .sort(userStickerDubboService.findMaxSortByUser(userId) + 1)
                    .build();
            return stickerVoMapper.toVo(userStickerDubboService.persist(po));
        });
    }

    /** 取消收藏（仅能删自己的）。 */
    public boolean removeFavorite(String id, Long userId) {
        return userStickerDubboService.removeByIdAndUser(id, userId);
    }

    // ==================== 收藏平台表情包（用户从众多包里挑选若干） ====================

    /** 列出我收藏的表情包（按收藏顺序，含包详情）。 */
    public List<StickerPackVo> listCollectedPacks(Long userId) {
        List<String> packIds = userStickerPackDubboService.listPackIds(userId);
        if (packIds.isEmpty()) {
            return List.of();
        }
        // 一次批量取包详情，再按收藏顺序拼装；平台已删除的包自动忽略
        Map<String, StickerPackPo> byId = stickerPackDubboService.findByIds(packIds).stream()
                .collect(Collectors.toMap(StickerPackPo::getId, pack -> pack, (a, b) -> a));
        return packIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
    }

    /** 收藏一个平台表情包（幂等）。 */
    public boolean collectPack(Long userId, String packId) {
        requireEnabledPack(packId);
        // 按 userId 加锁：上限检查与 collect 写入同一临界区，防并发突破 MAX_COLLECTED_PACKS。collect 自身幂等。
        return lockExecutor.execute(LOCK_PREFIX + "pack:" + userId, () -> {
            if (userStickerPackDubboService.countByUser(userId) >= MAX_COLLECTED_PACKS) {
                throw new StickerException(ResultCode.STICKER_OPERATION_FAILED, "收藏表情包已达上限（" + MAX_COLLECTED_PACKS + "）");
            }
            return userStickerPackDubboService.collect(userId, packId);
        });
    }

    /** 取消收藏一个平台表情包。 */
    public boolean uncollectPack(Long userId, String packId) {
        return userStickerPackDubboService.uncollect(userId, packId);
    }
}
