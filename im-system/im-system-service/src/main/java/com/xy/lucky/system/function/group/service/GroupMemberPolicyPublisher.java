package com.xy.lucky.system.function.group.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.system.function.group.domain.ImGroupMemberPolicyPo;
import com.xy.lucky.system.function.group.mapper.ImGroupMemberPolicyAdminMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 群成员策略发布器：把成员策略写入 Redis，供 im-message 在群发送时按成员策略拦截（可发言/图片/语音/@全体/禁言至）。
 * <p>
 * 与禁言（MuteService 走 Redis）一致：管理端写 DB + 发布 Redis 快照，运行侧只读 Redis、不连库。
 * 每个 (群, 成员) 一个 Hash 键；缺省（无键）= 全部放行。键名须与消费端（im-message GroupMemberPolicyGuard）一致。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupMemberPolicyPublisher {

    /** 成员策略键前缀：{@code im:group:policy:{groupId}:{userId}}。 */
    public static final String KEY_PREFIX = RedisKeys.GroupPolicy.PREFIX;
    /** 「有任意成员策略的群」索引集合；消费端据此跳过无策略群的逐条查询。 */
    public static final String INDEX_KEY = RedisKeys.GroupPolicy.INDEX;

    private final ImGroupMemberPolicyAdminMapper policyMapper;
    private final StringRedisTemplate stringRedisTemplate;

    static String key(Object groupId, Object userId) {
        return KEY_PREFIX + groupId + ":" + userId;
    }

    /** 启动就绪后全量发布一次，保证消费端拿到当前策略。 */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        publishAll();
    }

    public void publishAll() {
        try {
            List<ImGroupMemberPolicyPo> all = policyMapper.selectList(null);
            java.util.Set<String> groups = new java.util.HashSet<>();
            for (ImGroupMemberPolicyPo policy : all) {
                writeHash(policy);
                if (policy.getGroupId() != null) {
                    groups.add(String.valueOf(policy.getGroupId()));
                }
            }
            // 重建群索引：整体替换，清掉已无策略的残留群
            stringRedisTemplate.delete(INDEX_KEY);
            if (!groups.isEmpty()) {
                stringRedisTemplate.opsForSet().add(INDEX_KEY, groups.toArray(new String[0]));
            }
            log.info("群成员策略全量发布完成: event=system.group-policy action=publish-all status=success policyCount={} groupCount={}",
                    all.size(), groups.size());
        } catch (Exception e) {
            log.warn("群成员策略全量发布失败: event=system.group-policy action=publish-all status=failed reason={}",
                    e.getMessage(), e);
        }
    }

    /** 事务提交后按 (群,成员) 从 DB 现状重发/清除，避免部分更新或回滚导致的脏快照。 */
    public void republishAfterCommit(Long groupId, Long userId) {
        if (groupId == null || userId == null) {
            return;
        }
        afterCommit(() -> {
            try {
                ImGroupMemberPolicyPo latest = policyMapper.selectOne(new QueryWrapper<ImGroupMemberPolicyPo>()
                        .eq("group_id", groupId).eq("user_id", userId).last("limit 1"));
                if (latest == null) {
                    stringRedisTemplate.delete(key(groupId, userId));
                } else {
                    writeHash(latest);
                }
                // 维护群索引：该群还有任意策略则保留，否则移除（低频管理操作，一次 count 可接受）
                boolean groupHasPolicy = policyMapper.selectCount(
                        new QueryWrapper<ImGroupMemberPolicyPo>().eq("group_id", groupId)) > 0;
                if (groupHasPolicy) {
                    stringRedisTemplate.opsForSet().add(INDEX_KEY, String.valueOf(groupId));
                } else {
                    stringRedisTemplate.opsForSet().remove(INDEX_KEY, String.valueOf(groupId));
                }
            } catch (Exception e) {
                log.warn("群成员策略增量发布失败: event=system.group-policy action=publish-one status=failed groupId={} userId={} reason={}",
                        groupId, userId, e.getMessage(), e);
            }
        });
    }

    private void writeHash(ImGroupMemberPolicyPo policy) {
        if (policy == null || policy.getGroupId() == null || policy.getUserId() == null) {
            return;
        }
        Map<String, String> fields = new HashMap<>();
        fields.put("allowMute", flag(policy.getAllowMute()));
        fields.put("allowImage", flag(policy.getAllowImage()));
        fields.put("allowVoice", flag(policy.getAllowVoice()));
        fields.put("allowAtAll", flag(policy.getAllowAtAll()));
        if (policy.getMuteUntil() != null) {
            fields.put("muteUntil", String.valueOf(
                    policy.getMuteUntil().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));
        }
        String k = key(policy.getGroupId(), policy.getUserId());
        stringRedisTemplate.delete(k); // 先清，避免 muteUntil 解除后仍残留旧字段
        stringRedisTemplate.opsForHash().putAll(k, fields);
    }

    /** null 视为允许(1)，仅显式 0 为禁止。 */
    private String flag(Short value) {
        return value != null && value == 0 ? "0" : "1";
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
