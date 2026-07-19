package com.xy.lucky.business.service;

import com.xy.lucky.utils.time.DateTimeUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 禁言服务
 */
@Service
@RequiredArgsConstructor
public class MuteService {
    private static final String PREFIX = "im:mute:";
    private static final long PERMANENT_SECONDS = 315360000L;

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 判断某个用户是否被禁言
     *
     * @param fromId 发送消息的用户id
     * @param toId   接收消息的用户id
     * @return true 存在 false不存在
     */
    public boolean isMutedInPrivate(String fromId, String toId) {
        return anyExists(List.of(
                userGlobalKey(fromId),
                privateKey(fromId, toId)
        ));
    }

    /**
     * 判断某个用户是否被某个群组禁言
     *
     * @param groupId 群组id
     * @param userId  被禁言的用户id
     * @return
     */
    public boolean isMutedInGroup(String groupId, String userId) {
        return anyExists(List.of(
                userGlobalKey(userId),
                groupUserKey(groupId, userId),
                groupAllKey(groupId)
        ));
    }

    /**
     * 批量判断群内哪些用户当前被「个人维度」禁言（全局禁言或群内单独禁言）。
     *
     * <p>不含全员禁言——那是群级状态、单独展示，不应落到每个成员的禁言标记上。
     * 与发送鉴权 {@link #isMutedInGroup} 同源（读 Redis），供成员列表展示：
     * 如此定时禁言到期后 Redis key 自动消失，展示随之解除，避免依赖 DB is_allow_mute 造成
     * 「到期仍显示禁言」的永久残留。查询失败降级为「未禁言」，与发送侧降级一致。
     *
     * @return 被禁言的 userId 集合
     */
    public Set<String> mutedUsersInGroup(String groupId, Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptySet();
        }
        List<String> ids = new ArrayList<>(userIds);
        // 每个用户查 2 个 key：全局禁言 + 群内个人禁言（顺序与 ids 一一对应）
        List<Object> results = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            for (String userId : ids) {
                connection.get(userGlobalKey(userId).getBytes());
                connection.get(groupUserKey(groupId, userId).getBytes());
            }
            return null;
        });
        if (results == null || results.size() < ids.size() * 2) {
            // pipeline 异常/结果不完整 → 保守降级为未禁言
            return Collections.emptySet();
        }
        Set<String> muted = new HashSet<>();
        for (int i = 0; i < ids.size(); i++) {
            if (results.get(i * 2) != null || results.get(i * 2 + 1) != null) {
                muted.add(ids.get(i));
            }
        }
        return muted;
    }

    /**
     * 禁言某个用户
     *
     * @param userId       被禁言的用户id
     * @param endTimestamp 禁言到期时间戳
     */
    public void muteUserGlobal(String userId, Long endTimestamp) {
        setWithTtl(userGlobalKey(userId), endTimestamp);
    }

    /**
     * 解除某个用户的禁言
     *
     * @param userId 被解除禁言的用户id
     */
    public void unmuteUserGlobal(String userId) {
        stringRedisTemplate.delete(userGlobalKey(userId));
    }

    /**
     * 禁言某个用户的某个用户
     *
     * @param fromId       禁言用户id
     * @param toId         被禁言的用户id
     * @param endTimestamp 禁言到期时间戳
     */
    public void mutePrivate(String fromId, String toId, Long endTimestamp) {
        setWithTtl(privateKey(fromId, toId), endTimestamp);
    }

    /**
     * 解除某个用户的某个用户的禁言
     *
     * @param fromId 解除禁言用户id
     * @param toId   被解除禁言的用户id
     */
    public void unmutePrivate(String fromId, String toId) {
        stringRedisTemplate.delete(privateKey(fromId, toId));
    }

    /**
     * 禁言某个用户的某个群组
     *
     * @param groupId      禁言群组id
     * @param userId       被禁言的用户id
     * @param endTimestamp 禁言到期时间戳
     */
    public void muteUserInGroup(String groupId, String userId, Long endTimestamp) {
        setWithTtl(groupUserKey(groupId, userId), endTimestamp);
    }

    /**
     * 解除某个用户的某个群组的禁言
     *
     * @param groupId 解除禁言群组id
     * @param userId  被解除禁言的用户id
     */
    public void unmuteUserInGroup(String groupId, String userId) {
        stringRedisTemplate.delete(groupUserKey(groupId, userId));
    }

    /**
     * 禁言某个群组的所有用户
     *
     * @param groupId      禁言群组id
     * @param endTimestamp 禁言到期时间戳
     */
    public void muteAllInGroup(String groupId, Long endTimestamp) {
        setWithTtl(groupAllKey(groupId), endTimestamp);
    }

    /**
     * 解除某个群组的所有用户的禁言
     *
     * @param groupId 解除禁言群组id
     */
    public void unmuteAllInGroup(String groupId) {
        stringRedisTemplate.delete(groupAllKey(groupId));
    }

    /**
     * 设置某个键的过期时间
     *
     * @param key          键
     * @param endTimestamp 键的过期时间戳
     */
    private void setWithTtl(String key, Long endTimestamp) {
        stringRedisTemplate.delete(key);
        long now = DateTimeUtils.getCurrentUTCTimestamp();
        long ttlSeconds = endTimestamp != null ? Math.max(0, (endTimestamp - now) / 1000) : PERMANENT_SECONDS;
        if (ttlSeconds <= 0) {
            return;
        }
        stringRedisTemplate.opsForValue().setIfAbsent(key, "1", Duration.ofSeconds(ttlSeconds));
    }

    private String userGlobalKey(String userId) {
        return PREFIX + "u:{" + userId + "}";
    }


    private String privateKey(String fromId, String toId) {
        return PREFIX + "p:{" + fromId + "}:" + toId;
    }

    private String groupUserKey(String groupId, String userId) {
        return PREFIX + "g:{" + groupId + "}:" + userId;
    }

    private String groupAllKey(String groupId) {
        return PREFIX + "ga:{" + groupId + "}";
    }

    /**
     * 判断多个键是否存在
     *
     * @param keys 键列表
     * @return true 存在 false不存在
     */
    private boolean anyExists(List<String> keys) {
        List<Object> results = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            for (String key : keys) {
                connection.get(key.getBytes());
            }
            return null;
        });
        for (Object r : results) {
            if (r != null) return true;
        }
        return false;
    }
}
