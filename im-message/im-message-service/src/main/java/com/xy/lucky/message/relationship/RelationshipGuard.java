package com.xy.lucky.message.relationship;

import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.rpc.api.database.friend.ImFriendBlacklistDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 单聊 / 通话邀请的<b>关系闸</b>：非好友或被拉黑一律拒发，抛 {@link MessageException} 回错给发送方。
 *
 * <p>与 {@code GroupMemberPolicyGuard} 同层——群聊靠群成员策略，单聊靠好友关系：
 * <ul>
 *   <li>{@code delFriend} 是<b>双向</b>删关系，删后 {@code queryOne} 两向皆 null → 判非好友；</li>
 *   <li>拉黑单独一张表，任一方向拉黑都拒发。</li>
 * </ul>
 * 之前 im-message 发送路径完全不校验关系，导致「删了好友仍能发消息」。</p>
 */
@Slf4j
@Component
public class RelationshipGuard {

    @DubboReference
    private ImFriendshipDubboService friendshipDubboService;

    @DubboReference
    private ImFriendBlacklistDubboService blacklistDubboService;

    /**
     * 单聊 / 通话邀请发送前校验：{@code fromId} 与 {@code toId} 必须仍是好友，且双方均未拉黑对方。
     * 不通过则抛 {@link MessageException}（上层 invokeSafely 会转成 SEND_FAILED 回执给发送方）。
     */
    public void assertCanSendPrivate(String fromId, String toId) {
        Long from = parseId(fromId);
        Long to = parseId(toId);
        if (from == null || to == null || from.equals(to)) {
            // 参数缺失/自发自收（多端同步）不在关系闸职责内，交给上层校验或直接放行
            return;
        }
        // 拉黑：被对方拉黑，或自己拉黑了对方，都不允许发送
        if (isBlocked(to, from) || isBlocked(from, to)) {
            throw new MessageException(ResultCode.RELATION_IN_BLACKLIST, "消息已发出，但被对方拒收");
        }
        // 非好友（含已删好友：delFriend 双向清）
        ImFriendshipPo friendship = friendshipDubboService.queryOne(from, to);
        if (friendship == null) {
            throw new MessageException(ResultCode.RELATION_NOT_FRIEND, "对方不是您的好友，无法发送");
        }
    }

    /** owner 是否把 target 拉黑。查询异常时放行（不因风控依赖抖动而阻断正常消息）。 */
    private boolean isBlocked(Long owner, Long target) {
        try {
            ImFriendBlacklistPo po = blacklistDubboService.queryOne(owner, target);
            return po != null;
        } catch (Exception e) {
            log.warn("查询黑名单失败，放行: owner={}, target={}, err={}", owner, target, e.getMessage());
            return false;
        }
    }

    private Long parseId(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
