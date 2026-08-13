package com.xy.lucky.lbs.share;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 实时位置共享(参照微信「共享实时位置」):会话维度一个共享房间,成员周期上报坐标、
 * 拉取彼此位置,全员退出或停止上报后房间自然消亡。
 *
 * <p><b>为什么是 Redis 房间 + 客户端短轮询,而不是走消息链路</b>:
 * <ul>
 *   <li>实时坐标是<b>易逝状态</b>——2~5 秒一个点、只有「当前值」有意义,落消息库(outbox/seq/离线)
 *       既污染会话历史又白付可靠性成本;微信同类实现也不进聊天记录。</li>
 *   <li>不改 im-connect/im-message 的重链路(消息可靠性边界是本仓精心维护的基线);
 *       上报与拉取都是幂等 HTTP,网关限流天然覆盖。</li>
 *   <li>房间数据全部带 TTL:成员位置 {@value #MEMBER_TTL_SECONDS}s 不刷新即视为离开,
 *       房间 {@value #ROOM_TTL_SECONDS}s 无任何上报自动消亡——无需显式清理任务。</li>
 * </ul>
 * 进入/结束的<b>会话内提示</b>(「XX 发起了位置共享」卡片)由客户端发一条位置共享信令消息
 * (contentType 301)承载,与本房间解耦:消息只是入口,房间才是权威状态。
 *
 * <p>Redis 结构(键前缀 {@code im:lbs:share:}):
 * <ul>
 *   <li>{@code im:lbs:share:{sessionId}} Hash:field=userId,value=JSON{lat,lng,updatedAt}</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocationShareService {

    static final String KEY_PREFIX = "im:lbs:share:";
    /** 成员位置视为在线的窗口:客户端 2~5s 上报一次,3 个周期未上报即剔除。 */
    static final long MEMBER_TTL_SECONDS = 15;
    /** 房间兜底 TTL:无任何上报后自动消亡(每次上报重置)。 */
    static final long ROOM_TTL_SECONDS = 60;

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** 房间成员位置点。 */
    public record MemberLocation(String userId, double lat, double lng, long updatedAt) {
    }

    /**
     * 上报位置(加入房间即上报第一点,无显式 join——上报即在场,语义最简)。
     */
    public void update(String sessionId, String userId, double lat, double lng) {
        try {
            String value = mapper.writeValueAsString(new MemberLocation(userId, lat, lng, System.currentTimeMillis()));
            String key = KEY_PREFIX + sessionId;
            stringRedisTemplate.opsForHash().put(key, userId, value);
            stringRedisTemplate.expire(key, Duration.ofSeconds(ROOM_TTL_SECONDS));
        } catch (Exception e) {
            // Redis/序列化故障属意外,ERROR 带栈;userId 由 pattern 自动带出不重复记
            log.error("实时位置上报失败: event=lbs.share action=update status=failed sessionId={}", sessionId, e);
        }
    }

    /** 主动离开:移除成员;最后一人离开后删房间。 */
    public void leave(String sessionId, String userId) {
        String key = KEY_PREFIX + sessionId;
        stringRedisTemplate.opsForHash().delete(key, userId);
        Long size = stringRedisTemplate.opsForHash().size(key);
        if (size == null || size == 0) {
            stringRedisTemplate.delete(key);
        }
    }

    /**
     * 拉取房间成员位置(过滤超时未上报者;顺带惰性清理陈旧 field)。
     */
    public List<MemberLocation> members(String sessionId) {
        String key = KEY_PREFIX + sessionId;
        Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(key);
        long now = System.currentTimeMillis();
        List<MemberLocation> alive = new ArrayList<>(entries.size());
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            try {
                MemberLocation member = mapper.readValue(String.valueOf(entry.getValue()), MemberLocation.class);
                if (now - member.updatedAt() <= MEMBER_TTL_SECONDS * 1000) {
                    alive.add(member);
                } else {
                    stringRedisTemplate.opsForHash().delete(key, entry.getKey());
                }
            } catch (Exception e) {
                stringRedisTemplate.opsForHash().delete(key, entry.getKey());
            }
        }
        return alive;
    }

    /** 房间是否活跃(有至少一名在场成员)。 */
    public boolean active(String sessionId) {
        return !members(sessionId).isEmpty();
    }
}
