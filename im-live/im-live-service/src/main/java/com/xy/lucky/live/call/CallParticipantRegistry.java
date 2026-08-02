package com.xy.lucky.live.call;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 通话参与者登记(Redis):多实例下入会鉴权与归档去重的<b>跨实例可读</b>数据面。
 *
 * <p>状态机本体留在分区 owner 实例内存(compute 临界区的竞态语义不动);此处只外置两个
 * 布尔问题所需的最小集合——「某用户是否本通话参与者」「本房间是否已被权威会话接管」。
 * 用户 WS 可能连在任意实例,入会鉴权(CallRoomAuthorizer)在该实例发生,不查 Redis 就会
 * 因本机无会话而误拒,通话直接不可用。
 *
 * <p>键 {@code im:live:call:participants:{roomId}}(Set)。TTL 6h 兜底:ENDED 正常显式清理,
 * owner 实例宕机来不及清时靠 TTL 收敛,不会泄漏。写失败 fail-open 记错误——单实例部署时
 * 本机内存仍是快路径,Redis 只是多实例兜底面。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallParticipantRegistry {

    static final String KEY_PREFIX = "im:live:call:participants:";
    /** 兜底 TTL:超长通话上限;正常路径由 ENDED 显式删除。 */
    private static final Duration TTL = Duration.ofHours(6);

    private final StringRedisTemplate stringRedisTemplate;

    /** 会话建立(INVITING)时登记双方。 */
    public void register(String roomId, String callerId, String calleeId) {
        try {
            String key = KEY_PREFIX + roomId;
            stringRedisTemplate.opsForSet().add(key, callerId, calleeId);
            stringRedisTemplate.expire(key, TTL);
        } catch (Exception e) {
            log.error("参与者登记失败: event=live.participant_registry action=register status=degraded roomId={} reason={}",
                    roomId, e.getMessage(), e);
        }
    }

    /** 会话终态(墓碑清理)时移除。 */
    public void unregister(String roomId) {
        try {
            stringRedisTemplate.delete(KEY_PREFIX + roomId);
        } catch (Exception e) {
            log.warn("参与者登记清理失败: event=live.participant_registry action=unregister status=degraded roomId={} reason={}",
                    roomId, e.getMessage(), e);
        }
    }

    public boolean isParticipant(String roomId, String userId) {
        try {
            return Boolean.TRUE.equals(
                    stringRedisTemplate.opsForSet().isMember(KEY_PREFIX + roomId, userId));
        } catch (Exception e) {
            log.warn("参与者查询失败: event=live.participant_registry action=query status=degraded roomId={} userId={} reason={}",
                    roomId, userId, e.getMessage(), e);
            return false;
        }
    }

    /** 该房间是否已被权威会话接管(存在登记即接管;供媒体面归档去重)。 */
    public boolean exists(String roomId) {
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(KEY_PREFIX + roomId));
        } catch (Exception e) {
            log.warn("会话接管查询失败: event=live.participant_registry action=exists status=degraded roomId={} reason={}",
                    roomId, e.getMessage(), e);
            return false;
        }
    }
}
