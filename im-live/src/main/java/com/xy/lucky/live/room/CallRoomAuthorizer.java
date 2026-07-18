package com.xy.lucky.live.room;

import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

/**
 * 通话房间入会鉴权。
 *
 * <p>信令连接虽已由 {@code LiveAuthHandler} 鉴权（userId 取自握手绑定、不信客户端自报），但仅凭这点，
 * 任意鉴权用户仍可对<b>任意 roomId</b> 发 JOIN 并拿到 LiveKit token（canPublish+canSubscribe）。
 * 房间号是确定性、可从业务 id 推出的，若不校验参与者，第三方猜出房间号即可入会窃听/注入。
 * 故此处按房间类型强制参与者鉴权：
 * <ul>
 *   <li><b>p2p 房间</b>（{@code p2p-<两 id 字典序>}）：参与者必须恰为房间号里编码的两个 id；纯内存判定。</li>
 *   <li><b>群房间</b>：roomId 即 groupId（见下），经 Dubbo 查 im-database 校验请求者仍是该群<b>正常成员</b>。</li>
 * </ul>
 *
 * <p><b>群房间号口径</b>：两端客户端发起群通话时房间号直接取<b>群 ID 原值</b>（无前缀）——
 * lucky-client {@code call.ts} 里 {@code this.roomId = groupId}；lucky-mobile
 * {@code call_signaling_service} 注释「群通话用 groupId」。故此处「非 p2p 房间」= 群房间，
 * 且 {@code roomId} 本身就是 {@code groupId}。解析口径必须与发起端一致，否则会把成员误判为非成员。
 */
@Slf4j
@Component
public class CallRoomAuthorizer {

    /** 与 im-message p2pRoomId / CallRoomManager.isSingleRoom 口径一致。 */
    static final String P2P_PREFIX = "p2p-";

    /**
     * 「正常」成员状态码（member_status：1正常/2已退出/3已踢出/4后台移除/5已封禁）。
     * 与 im-business {@code GroupServiceImpl.MEMBER_STATUS_NORMAL}、im-message 的判定口径一致。
     * 注意 {@code queryOne} 不筛 member_status，已退群/被踢的成员行仍在表里，必须显式校验此码，
     * 否则被踢/退群者仍能入会窃听。
     */
    private static final short MEMBER_STATUS_NORMAL = 1;

    /**
     * 群成员查询。{@code check=false} 由 yml 全局 dubbo.consumer.check 控制；此调用位于 Netty
     * 事件循环内（onJoin），入会低频、可接受同步 RPC，但失败一律 fail-closed（见 {@link #isGroupMember}）。
     */
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;

    /** 该用户是否可加入该房间。 */
    public boolean canJoin(String roomId, String userId) {
        if (roomId == null || roomId.isBlank() || userId == null || userId.isBlank()) {
            return false;
        }
        String uid = userId.trim();
        String room = roomId.trim();
        if (!room.startsWith(P2P_PREFIX)) {
            // 群房间：roomId 即 groupId，校验请求者仍是该群正常成员
            return isGroupMember(room, uid);
        }
        return p2pParticipants(room).contains(uid);
    }

    /**
     * 请求者是否为该群的<b>正常</b>成员。roomId 即 groupId（原值）。
     *
     * <p>fail-closed：groupId/userId 非数值、群成员服务异常、成员不存在或状态非「正常」（退群/被踢/封禁）
     * 一律拒绝——宁可拒真成员（一次入会失败、可重试），也不放非成员进来窃听。
     */
    boolean isGroupMember(String roomId, String userId) {
        Long groupId = parseId(roomId);
        Long uid = parseId(userId);
        if (groupId == null || uid == null) {
            log.warn("群通话入会鉴权：房间号/用户号非数值，拒绝。roomId={}, userId={}", roomId, userId);
            return false;
        }
        try {
            ImGroupMemberPo member = groupMemberDubboService.queryOne(groupId, uid);
            boolean active = member != null && Objects.equals(member.getMemberStatus(), MEMBER_STATUS_NORMAL);
            if (!active) {
                log.warn("拒绝非群成员/非正常成员入会：groupId={}, userId={}, memberStatus={}",
                        groupId, uid, member == null ? "无此成员" : member.getMemberStatus());
            }
            return active;
        } catch (Exception e) {
            // 群成员服务不可用等：fail-closed（安全优先于可用性；入会低频，重试即可）
            log.warn("群成员校验失败，fail-closed 拒绝入会：groupId={}, userId={}, err={}", groupId, uid, e.getMessage());
            return false;
        }
    }

    /**
     * 解析 p2p 房间号里的两个参与者 id。用户 id 为数值型雪花 id、不含 '-'，故按 '-' 切分稳定；
     * 非预期格式返回空集（→ 拒绝，fail-closed）。
     */
    static Set<String> p2pParticipants(String roomId) {
        String body = roomId.substring(P2P_PREFIX.length());
        String[] parts = body.split("-");
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return Set.of();
        }
        return Set.of(parts[0], parts[1]);
    }

    private static Long parseId(String v) {
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 供单测注入群成员服务桩（生产由 Dubbo 注入）。 */
    void setGroupMemberDubboService(ImGroupMemberDubboService groupMemberDubboService) {
        this.groupMemberDubboService = groupMemberDubboService;
    }
}
