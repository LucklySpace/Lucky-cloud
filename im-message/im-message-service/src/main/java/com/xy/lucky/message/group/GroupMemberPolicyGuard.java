package com.xy.lucky.message.group;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.exception.GroupException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 群成员策略拦截：按 im-system 发布到 Redis 的成员策略，在群消息发送时执行。
 * <p>
 * 策略键 {@code im:group:policy:{groupId}:{userId}}（Hash）由 im-system 管理端写入；无键=默认放行。
 * 判定：禁言至(muteUntil) / 禁止发言(allowMute) / 禁止图片(allowImage) / 禁止语音(allowVoice) 命中即拒发；
 * 不允许 @全体(allowAtAll) 时优雅降级——清除消息里的 mentionAll，不整条拒绝。
 * Redis 读失败放行（可用性优先），不阻断消息主流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupMemberPolicyGuard {

    /** 与 im-system GroupMemberPolicyPublisher 约定一致。 */
    private static final String KEY_PREFIX = RedisKeys.GroupPolicy.PREFIX;
    private static final String INDEX_KEY = RedisKeys.GroupPolicy.INDEX;
    /** 群索引本地缓存刷新间隔（ms）；策略变更的可见延迟上限。 */
    private static final long INDEX_TTL_MS = 10_000L;

    private final StringRedisTemplate stringRedisTemplate;

    /** 「有策略的群」本地快照；null=尚未加载(此时不跳过，保证正确性)。 */
    private volatile java.util.Set<String> restrictedGroups = null;
    private final java.util.concurrent.atomic.AtomicLong indexRefreshAt = new java.util.concurrent.atomic.AtomicLong(0);

    public void enforce(IMGroupMessage message) {
        if (message == null || !StringUtils.hasText(message.getGroupId()) || !StringUtils.hasText(message.getFromId())) {
            return;
        }
        // 高并发优化：绝大多数群无成员策略，先查本地群索引，未命中直接放行、零 Redis 逐条查询
        java.util.Set<String> index = restrictedGroups();
        if (index != null && !index.contains(message.getGroupId())) {
            return;
        }
        Map<Object, Object> policy;
        try {
            policy = stringRedisTemplate.opsForHash().entries(KEY_PREFIX + message.getGroupId() + ":" + message.getFromId());
        } catch (Exception e) {
            log.warn("读取群成员策略失败，放行: groupId={}, userId={}, err={}",
                    message.getGroupId(), message.getFromId(), e.getMessage());
            return;
        }
        if (policy == null || policy.isEmpty()) {
            return; // 无策略：默认放行
        }

        long muteUntil = parseLong(field(policy, "muteUntil"));
        if (muteUntil > System.currentTimeMillis()) {
            throw new GroupException(ResultCode.MSG_GROUP_MUTED, "你已被管理员禁言，暂时无法在本群发言");
        }
        if (denied(policy, "allowMute")) {
            throw new GroupException(ResultCode.MSG_GROUP_MUTED, "你已被禁止在本群发言");
        }

        Integer contentType = message.getMessageContentType();
        if (isImage(contentType) && denied(policy, "allowImage")) {
            throw new GroupException(ResultCode.MSG_GROUP_CONTENT_RESTRICTED, "你已被禁止在本群发送图片");
        }
        if (isAudio(contentType) && denied(policy, "allowVoice")) {
            throw new GroupException(ResultCode.MSG_GROUP_CONTENT_RESTRICTED, "你已被禁止在本群发送语音");
        }

        // @全体不允许：优雅降级，清掉 mentionAll，消息照常发出
        if (denied(policy, "allowAtAll")
                && message.getMessageBody() instanceof IMessage.TextMessageBody body
                && Boolean.TRUE.equals(body.getMentionAll())) {
            body.setMentionAll(null); // 清为 null 而非 false：不把 mentionAll:false 写回消息体
        }
    }

    /**
     * 群索引本地快照，最多每 {@link #INDEX_TTL_MS} 刷新一次（CAS 抢占刷新，其余线程用当前快照，零锁）。
     * 首次加载失败返回 null → 调用方不跳过、退化为逐条查询，保证策略不被漏判。
     */
    private java.util.Set<String> restrictedGroups() {
        long now = System.currentTimeMillis();
        long due = indexRefreshAt.get();
        if (now >= due && indexRefreshAt.compareAndSet(due, now + INDEX_TTL_MS)) {
            try {
                java.util.Set<String> members = stringRedisTemplate.opsForSet().members(INDEX_KEY);
                restrictedGroups = members == null ? java.util.Set.of() : java.util.Set.copyOf(members);
            } catch (Exception e) {
                log.warn("刷新群策略索引失败，沿用旧快照: {}", e.getMessage());
            }
        }
        return restrictedGroups;
    }

    private static boolean isImage(Integer contentType) {
        return contentType != null && (contentType == 100 || contentType == 101);
    }

    private static boolean isAudio(Integer contentType) {
        return contentType != null && contentType == 120;
    }

    /** 仅显式 "0" 视为禁止；缺省/其它值放行。 */
    private static boolean denied(Map<Object, Object> policy, String key) {
        return "0".equals(field(policy, key));
    }

    private static String field(Map<Object, Object> policy, String key) {
        Object value = policy.get(key);
        return value == null ? null : value.toString();
    }

    private static long parseLong(String value) {
        if (!StringUtils.hasText(value)) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
