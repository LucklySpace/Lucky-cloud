package com.xy.lucky.business.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.business.api.vo.sticker.StickerVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 表情「使用端」读缓存（Redis 快照）。
 *
 * <p>目的：表情条目/包近似静态但读极热（群聊表情刷屏时每条消息都要 id→url）。这里用 Redis 快照抵挡对 DB 的重复读，
 * 缓存未命中才回源 Dubbo/DB 并回填。任何 Redis/JSON 异常都降级为「未命中」，绝不影响正确性。
 *
 * <p><b>跨服务契约</b>：下列键前缀必须与 im-platform 的 {@code StickerCacheEvictor}（发布时主动失效）逐字一致，
 * 二者是两份需同步的 Redis 约定。TTL 仅作兜底，正确性由发布主动失效保证。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StickerRedisCache {

    /** 单个表情：im:sticker:item:{id} -> StickerVo JSON */
    public static final String ITEM_KEY_PREFIX = "im:sticker:item:";
    /** 包内表情列表：im:sticker:packItems:{packId} -> List&lt;StickerVo&gt; JSON */
    public static final String PACK_ITEMS_KEY_PREFIX = "im:sticker:packItems:";
    /** 全部表情包列表：im:sticker:packs -> List&lt;StickerPackVo&gt; JSON */
    public static final String PACKS_KEY = "im:sticker:packs";

    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    // ---------- 单个表情（批量 MGET） ----------

    /** 批量取命中的表情；未命中的 id 不在返回 Map 中。异常时返回空（全部视为未命中）。 */
    public Map<String, StickerVo> getItems(Collection<String> ids) {
        Map<String, StickerVo> result = new HashMap<>();
        if (CollectionUtils.isEmpty(ids)) {
            return result;
        }
        try {
            List<String> idList = new ArrayList<>(ids);
            List<String> keys = new ArrayList<>(idList.size());
            for (String id : idList) {
                keys.add(ITEM_KEY_PREFIX + id);
            }
            List<String> vals = redis.opsForValue().multiGet(keys);
            if (vals == null) {
                return result;
            }
            for (int i = 0; i < idList.size(); i++) {
                String json = vals.get(i);
                if (json == null) {
                    continue;
                }
                try {
                    result.put(idList.get(i), objectMapper.readValue(json, StickerVo.class));
                } catch (Exception ignore) {
                    // 单条坏数据不影响其余，视为未命中
                }
            }
        } catch (Exception e) {
            log.warn("读取表情缓存失败，降级 DB：{}", e.getMessage());
        }
        return result;
    }

    /** 回填表情缓存（逐条带 TTL）。 */
    public void putItems(Collection<StickerVo> items) {
        if (CollectionUtils.isEmpty(items)) {
            return;
        }
        for (StickerVo v : items) {
            if (v == null || v.getStickerId() == null) {
                continue;
            }
            try {
                redis.opsForValue().set(ITEM_KEY_PREFIX + v.getStickerId(), objectMapper.writeValueAsString(v), TTL);
            } catch (Exception e) {
                log.warn("写入表情缓存失败 id={}：{}", v.getStickerId(), e.getMessage());
            }
        }
    }

    // ---------- 包内表情列表 ----------

    /** 未命中或异常返回 null（调用方回源）。 */
    public List<StickerVo> getPackItems(String packId) {
        try {
            String json = redis.opsForValue().get(PACK_ITEMS_KEY_PREFIX + packId);
            if (json == null) {
                return null;
            }
            return objectMapper.readValue(json, new TypeReference<List<StickerVo>>() {
            });
        } catch (Exception e) {
            log.warn("读取包表情缓存失败 packId={}：{}", packId, e.getMessage());
            return null;
        }
    }

    public void putPackItems(String packId, List<StickerVo> items) {
        try {
            redis.opsForValue().set(PACK_ITEMS_KEY_PREFIX + packId, objectMapper.writeValueAsString(items), TTL);
        } catch (Exception e) {
            log.warn("写入包表情缓存失败 packId={}：{}", packId, e.getMessage());
        }
    }

    // ---------- 全部表情包 ----------

    public List<StickerPackVo> getPacks() {
        try {
            String json = redis.opsForValue().get(PACKS_KEY);
            if (json == null) {
                return null;
            }
            return objectMapper.readValue(json, new TypeReference<List<StickerPackVo>>() {
            });
        } catch (Exception e) {
            log.warn("读取表情包列表缓存失败：{}", e.getMessage());
            return null;
        }
    }

    public void putPacks(List<StickerPackVo> packs) {
        try {
            redis.opsForValue().set(PACKS_KEY, objectMapper.writeValueAsString(packs), TTL);
        } catch (Exception e) {
            log.warn("写入表情包列表缓存失败：{}", e.getMessage());
        }
    }
}
