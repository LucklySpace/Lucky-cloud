package com.xy.lucky.live.call;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.live.util.LiveIds;
import com.xy.lucky.rpc.api.database.friend.ImFriendBlacklistDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 新呼叫（START）的准入闸：封禁 / 关系 / 禁言。
 *
 * <p>信令直连 im-live 后，这层准入从 im-message（旧 {@code sendVideoMessage}）迁到这里，与状态机同侧，
 * 读的是同一份运行时快照：封禁集合（im-system 维护的 {@code im:user:disabled}）、好友/黑名单（im-database
 * Dubbo）、私聊禁言（im-message 维护的 {@code im:mute:*}）。只约束<b>新呼叫</b>；接听/拒绝/取消/挂断等
 * 既有会话控制不在此校验，交给状态机裁决参与者与状态。</p>
 *
 * <p>可用性优先：Redis / Dubbo 读失败一律放行，不因风控依赖抖动而挡住正常通话。</p>
 */
@Slf4j
@Component
public class CallAdmissionGuard {

    /** 与 im-system UserStatusPublisher / im-message UserStateGuard 约定一致。 */
    private static final String DISABLED_KEY = RedisKeys.User.DISABLED;
    /** 与 im-message MuteService 键口径逐字一致（含 hash-tag）。 */
    private static final String MUTE_PREFIX = RedisKeys.Mute.PREFIX;

    private final StringRedisTemplate stringRedisTemplate;

    @DubboReference
    private ImFriendshipDubboService friendshipDubboService;

    @DubboReference
    private ImFriendBlacklistDubboService blacklistDubboService;

    public CallAdmissionGuard(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 校验主叫是否可向被叫发起通话。
     *
     * @return {@code null}=放行；否则为拒绝原因（用于回推 SEND_FAILED 给主叫）
     */
    public String rejectReason(String callerId, String calleeId) {
        if (isDisabled(callerId)) {
            return "账号已被禁用，无法发起通话";
        }
        String relation = relationReject(callerId, calleeId);
        if (relation != null) {
            return relation;
        }
        if (isMutedInPrivate(callerId, calleeId)) {
            return "当前会话已被禁言，无法发起通话";
        }
        return null;
    }

    /** 主叫被封禁则拒发。读失败放行。 */
    private boolean isDisabled(String userId) {
        if (!StringUtils.hasText(userId)) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.opsForSet().isMember(DISABLED_KEY, userId));
        } catch (Exception e) {
            log.warn("读取用户禁用集合失败，放行: event=live.admission action=read-disabled status=degraded userId={} reason={}",
                    userId, e.getMessage());
            return false;
        }
    }

    /** 非好友或任一方向拉黑则拒发；参数缺失/自呼放行（自呼由状态机拦）。 */
    private String relationReject(String callerId, String calleeId) {
        Long from = LiveIds.parseLongOrNull(callerId);
        Long to = LiveIds.parseLongOrNull(calleeId);
        if (from == null || to == null || from.equals(to)) {
            return null;
        }
        if (isBlocked(to, from) || isBlocked(from, to)) {
            return "对方已拒收，无法发起通话";
        }
        try {
            ImFriendshipPo friendship = friendshipDubboService.queryOne(from, to);
            if (friendship == null) {
                return "对方不是您的好友，无法发起通话";
            }
        } catch (Exception e) {
            // 关系服务抖动：可用性优先放行（黑名单已单独判定）
            log.warn("查询好友关系失败，放行: event=live.admission action=check-friendship status=degraded fromId={} toId={} reason={}",
                    from, to, e.getMessage());
        }
        return null;
    }

    /** owner 是否把 target 拉黑。查询异常放行。 */
    private boolean isBlocked(Long owner, Long target) {
        try {
            ImFriendBlacklistPo po = blacklistDubboService.queryOne(owner, target);
            return po != null;
        } catch (Exception e) {
            log.warn("查询黑名单失败，放行: event=live.admission action=check-blacklist status=degraded ownerId={} targetId={} reason={}",
                    owner, target, e.getMessage());
            return false;
        }
    }

    /** 全局禁言或私聊禁言命中即拒（只判键存在，与 MuteService.anyExists 等价）。读失败放行。 */
    private boolean isMutedInPrivate(String fromId, String toId) {
        try {
            return keyExists(userGlobalKey(fromId)) || keyExists(privateKey(fromId, toId));
        } catch (Exception e) {
            log.warn("读取禁言状态失败，放行: event=live.admission action=check-mute status=degraded fromId={} toId={} reason={}",
                    fromId, toId, e.getMessage());
            return false;
        }
    }

    private boolean keyExists(String key) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(key));
    }

    private String userGlobalKey(String userId) {
        return MUTE_PREFIX + "u:{" + userId + "}";
    }

    private String privateKey(String fromId, String toId) {
        return MUTE_PREFIX + "p:{" + fromId + "}:" + toId;
    }
}
