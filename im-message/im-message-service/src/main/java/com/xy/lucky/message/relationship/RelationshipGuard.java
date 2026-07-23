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
     * 「允许发送」结论的短 TTL 缓存（毫秒）；{@code <=0} 关闭。
     * 热路径每条消息 3 次关系 RPC（两向黑名单 + 好友）是主要串行开销之一；连续对话时同一用户对
     * 的关系在秒级窗口内不变，缓存放行结论把 RPC 摊薄掉。只缓存「通过」：拒发结论每次现查，
     * 拉黑/删好友的生效延迟上限即本 TTL。
     */
    @org.springframework.beans.factory.annotation.Value("${lucky.im.message.relationship-cache.ttl-ms:5000}")
    private long cacheTtlMs;

    @org.springframework.beans.factory.annotation.Value("${lucky.im.message.relationship-cache.max-entries:100000}")
    private int cacheMaxEntries;

    /** key = "min:max"（无向对），value = 放行结论过期时刻（epoch ms）。 */
    private final java.util.concurrent.ConcurrentHashMap<String, Long> allowCache = new java.util.concurrent.ConcurrentHashMap<>();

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
        String pairKey = null;
        if (cacheTtlMs > 0) {
            long lo = Math.min(from, to), hi = Math.max(from, to);
            pairKey = lo + ":" + hi;
            Long expireAt = allowCache.get(pairKey);
            if (expireAt != null) {
                if (expireAt > System.currentTimeMillis()) {
                    return;
                }
                allowCache.remove(pairKey, expireAt);
            }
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
        if (pairKey != null) {
            // 粗粒度容量保护：超限整体清空（缓存重建成本 = 每对一次 RPC，远低于精细逐出的复杂度）
            if (allowCache.size() >= cacheMaxEntries) {
                allowCache.clear();
            }
            allowCache.put(pairKey, System.currentTimeMillis() + cacheTtlMs);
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
