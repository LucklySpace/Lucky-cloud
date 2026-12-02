package com.xy.lucky.business.service;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 群成员策略 Redis 快照清理（成员离群/群解散时）。
 *
 * <p>策略由 im-system 发布到 {@code im:group:policy:{gid}:{uid}}（Hash）、im-message 发送 gate 读取。
 * 成员被踢/退群/群解散后该键若残留，用户重新入群会继承旧策略（如禁言至），故在离群写路径顺手清掉。
 * 键名统一走 {@link RedisKeys.GroupPolicy}；清理失败只告警（im-system 全量重发会覆盖，且缺键=放行不会误伤）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupMemberPolicyEvictor {

    private final StringRedisTemplate stringRedisTemplate;

    static String key(Long groupId, Long userId) {
        return RedisKeys.GroupPolicy.PREFIX + groupId + ":" + userId;
    }

    /** 单个成员离群（踢出/退群）。 */
    public void evictMember(Long groupId, Long userId) {
        if (groupId == null || userId == null) {
            return;
        }
        try {
            stringRedisTemplate.delete(key(groupId, userId));
        } catch (Exception e) {
            log.warn("群成员策略缓存清理失败: event=business.group action=evict-policy status=degraded groupId={} userId={} reason={}",
                    groupId, userId, e.getMessage());
        }
    }

    /** 群解散：按成员集合批量删键，并把群从索引集合中移除（消费端据索引跳过无策略群）。 */
    public void evictGroup(Long groupId, Collection<Long> memberIds) {
        if (groupId == null) {
            return;
        }
        try {
            if (!CollectionUtils.isEmpty(memberIds)) {
                List<String> keys = memberIds.stream()
                        .filter(Objects::nonNull)
                        .distinct()
                        .map(uid -> key(groupId, uid))
                        .toList();
                if (!keys.isEmpty()) {
                    stringRedisTemplate.delete(keys);
                }
            }
            stringRedisTemplate.opsForSet().remove(RedisKeys.GroupPolicy.INDEX, String.valueOf(groupId));
        } catch (Exception e) {
            log.warn("群策略缓存批量清理失败: event=business.group action=evict-policy-group status=degraded groupId={} reason={}",
                    groupId, e.getMessage());
        }
    }
}
