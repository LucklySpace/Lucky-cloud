package com.xy.lucky.platform.service;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 表情缓存主动失效器（管理端 → 使用端）。
 *
 * <p>管理端（im-platform）发布/修改/删除表情后，主动删除使用端（im-business）Redis 读快照，使其立即回源，
 * 实现「发布主动失效」的强一致。失效失败仅告警不阻断写操作（读缓存有 TTL 兜底）。
 *
 * <p><b>跨服务契约</b>：键前缀必须与 im-business 的 {@code StickerRedisCache} 逐字一致——两份需同步的 Redis 约定。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StickerCacheEvictor {

    private static final String ITEM_KEY_PREFIX = RedisKeys.Sticker.ITEM_PREFIX;
    private static final String PACK_ITEMS_KEY_PREFIX = RedisKeys.Sticker.PACK_ITEMS_PREFIX;
    private static final String PACKS_KEY = RedisKeys.Sticker.PACKS;

    private final StringRedisTemplate redis;

    /** 表情条目变更：失效该条目 + 其所属包的表情列表。 */
    public void evictSticker(String stickerId, String packId) {
        try {
            if (StringUtils.hasText(stickerId)) {
                redis.delete(ITEM_KEY_PREFIX + stickerId);
            }
            evictPackItems(packId);
        } catch (Exception e) {
            log.warn("表情缓存失效失败 stickerId={} packId={}：{}", stickerId, packId, e.getMessage());
        }
    }

    /** 包内表情列表变更。 */
    public void evictPackItems(String packId) {
        try {
            if (StringUtils.hasText(packId)) {
                redis.delete(PACK_ITEMS_KEY_PREFIX + packId);
            }
        } catch (Exception e) {
            log.warn("包表情缓存失效失败 packId={}：{}", packId, e.getMessage());
        }
    }

    /** 表情包列表变更（新增/封面/启用禁用等）。 */
    public void evictPacks() {
        try {
            redis.delete(PACKS_KEY);
        } catch (Exception e) {
            log.warn("表情包列表缓存失效失败：{}", e.getMessage());
        }
    }
}
