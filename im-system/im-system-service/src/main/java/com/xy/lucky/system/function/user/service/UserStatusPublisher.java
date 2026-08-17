package com.xy.lucky.system.function.user.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * 用户禁用状态发布器：把「被禁用」的用户 ID 快照写入 Redis 集合，供 im-message 在发送时拦截封禁账号。
 * <p>
 * 与群成员策略/敏感词一致：管理端写 DB + 发布 Redis 快照，运行侧只读、不连库。被禁用是稀疏集合，
 * 仅存禁用用户；正常用户不入集。键名须与消费端（im-message UserStateGuard）一致。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserStatusPublisher {

    /** 被禁用用户 ID 集合键。 */
    public static final String DISABLED_KEY = RedisKeys.User.DISABLED;
    private static final short STATUS_NORMAL = 1;

    private final ImUserAdminMapper userMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /** 启动就绪后全量重建禁用集合。 */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            List<ImUserPo> disabled = userMapper.selectList(new QueryWrapper<ImUserPo>()
                    .select("user_id").ne("user_status", STATUS_NORMAL));
            String[] ids = disabled.stream().map(u -> String.valueOf(u.getUserId())).toArray(String[]::new);
            stringRedisTemplate.delete(DISABLED_KEY);
            if (ids.length > 0) {
                stringRedisTemplate.opsForSet().add(DISABLED_KEY, ids);
            }
            log.info("发布用户禁用集合到 Redis: {} 人", ids.length);
        } catch (Exception e) {
            log.warn("发布用户禁用集合失败: {}", e.getMessage());
        }
    }

    /** 事务提交后按用户当前状态从 DB 现状增删集合成员，防回滚脏数据；用户被删也一并移除。 */
    public void republishAfterCommit(Long userId) {
        if (userId == null) {
            return;
        }
        afterCommit(() -> {
            try {
                ImUserPo po = userMapper.selectById(userId);
                boolean disabled = po != null && po.getUserStatus() != null && po.getUserStatus() != STATUS_NORMAL;
                if (disabled) {
                    stringRedisTemplate.opsForSet().add(DISABLED_KEY, String.valueOf(userId));
                } else {
                    stringRedisTemplate.opsForSet().remove(DISABLED_KEY, String.valueOf(userId));
                }
            } catch (Exception e) {
                log.warn("发布用户禁用状态失败: userId={}, err={}", userId, e.getMessage());
            }
        });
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
