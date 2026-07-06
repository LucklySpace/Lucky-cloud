package com.xy.lucky.business.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 好友备注（别名）存储，按「当前用户 → 好友」维度持久化到 Redis。
 */
@Service
@RequiredArgsConstructor
public class FriendAliasService {

    private static final String PREFIX = "im:friend:alias:";

    private final StringRedisTemplate stringRedisTemplate;

    public void saveAlias(Long ownerId, Long friendId, String alias) {
        if (ownerId == null || friendId == null) {
            return;
        }
        String key = key(ownerId, friendId);
        if (!StringUtils.hasText(alias)) {
            stringRedisTemplate.delete(key);
            return;
        }
        stringRedisTemplate.opsForValue().set(key, alias.trim());
    }

    public String getAlias(Long ownerId, Long friendId) {
        if (ownerId == null || friendId == null) {
            return null;
        }
        return stringRedisTemplate.opsForValue().get(key(ownerId, friendId));
    }

    public void removeAlias(Long ownerId, Long friendId) {
        if (ownerId == null || friendId == null) {
            return;
        }
        stringRedisTemplate.delete(key(ownerId, friendId));
    }

    public Map<Long, String> batchGetAliases(Long ownerId, List<Long> friendIds) {
        if (ownerId == null || CollectionUtils.isEmpty(friendIds)) {
            return Collections.emptyMap();
        }
        List<String> keys = friendIds.stream().map(friendId -> key(ownerId, friendId)).toList();
        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
        Map<Long, String> result = new HashMap<>(friendIds.size());
        for (int i = 0; i < friendIds.size(); i++) {
            String alias = values != null && i < values.size() ? values.get(i) : null;
            if (StringUtils.hasText(alias)) {
                result.put(friendIds.get(i), alias);
            }
        }
        return result;
    }

    private String key(Long ownerId, Long friendId) {
        return PREFIX + ownerId + ":" + friendId;
    }
}
