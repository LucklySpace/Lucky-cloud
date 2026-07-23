package com.xy.lucky.live.room;

import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.util.LiveIds;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 通话房间入会鉴权。
 *
 * <p>信令连接虽已由 {@code LiveAuthHandler} 鉴权（userId 取自握手绑定、不信客户端自报），但仅凭这点，
 * 任意鉴权用户仍可对<b>任意 roomId</b> 发 JOIN 并拿到 LiveKit token（canPublish+canSubscribe）。
 * 故此处按房间类型强制参与者鉴权：
 * <ul>
 *   <li><b>p2p 房间</b>（{@code call-p2p-<uuid>}）：房间号已是不透明 uuid、不自证参与者，改由
 *       {@link CallSessionManager} 权威会话裁决——主叫收到 INVITING 帧后才入房、被叫接听后入房，
 *       入房时会话必已存在；第三方即便拿到房间号也不在会话参与者里，入会即拒。</li>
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
@RequiredArgsConstructor
public class CallRoomAuthorizer {

    /**
     * 「正常」成员状态码（member_status：1正常/2已退出/3已踢出/4后台移除/5已封禁）。
     * 与 im-business {@code GroupServiceImpl.MEMBER_STATUS_NORMAL}、im-message 的判定口径一致。
     * 注意 {@code queryOne} 不筛 member_status，已退群/被踢的成员行仍在表里，必须显式校验此码，
     * 否则被踢/退群者仍能入会窃听。
     */
    private static final short MEMBER_STATUS_NORMAL = 1;

    private final CallSessionManager callSessionManager;

    /**
     * 群成员查询。{@code check=false} 由 yml 全局 dubbo.consumer.check 控制；此调用位于 Netty
     * 事件循环内（onJoin），入会低频、可接受同步 RPC，但失败一律 fail-closed（见 {@link #isGroupMember}）。
     */
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;

    /**
     * 该用户能否加入该房间——{@link com.xy.lucky.live.netty.LiveChatServerHandler} 在<b>签发 LiveKit token 前</b>调用，
     * 不通过则不 join、不签发。房间号只用于<b>定位</b>（是私聊会话还是哪个群的通话），能否入会一律由<b>权威身份校验</b>裁决：
     * <ul>
     *   <li>私聊（call-p2p-）：查权威会话，请求者须是该通话的参与者；</li>
     *   <li>群聊（call-group-）：从房间号定位 groupId 后，向 im-database 查请求者是否为该群<b>正常成员</b>。</li>
     * </ul>
     * 房间号本身不构成凭证：即便第三方拿到房间号，非会话参与者 / 非群成员一律拒签 token。
     */
    public boolean canJoin(String roomId, String userId) {
        if (roomId == null || roomId.isBlank() || userId == null || userId.isBlank()) {
            return false;
        }
        String uid = userId.trim();
        String room = roomId.trim();
        if (room.startsWith(Constants.P2P_ROOM_PREFIX)) {
            // 私聊：权威会话裁决参与者（房间号自描述但不自证）
            return callSessionManager.isParticipant(room, uid);
        }
        // 群聊：房间号仅定位 groupId，鉴权=向 im-database 查群成员身份
        return isGroupMember(Constants.groupIdOf(room), uid);
    }

    /**
     * 请求者是否为该群的<b>正常</b>成员。roomId 即 groupId（原值）。
     *
     * <p>fail-closed：groupId/userId 非数值、群成员服务异常、成员不存在或状态非「正常」（退群/被踢/封禁）
     * 一律拒绝——宁可拒真成员（一次入会失败、可重试），也不放非成员进来窃听。
     */
    boolean isGroupMember(String roomId, String userId) {
        Long groupId = LiveIds.parseLongOrNull(roomId);
        Long uid = LiveIds.parseLongOrNull(userId);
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

    /** 供单测注入群成员服务桩（生产由 Dubbo 注入）。 */
    void setGroupMemberDubboService(ImGroupMemberDubboService groupMemberDubboService) {
        this.groupMemberDubboService = groupMemberDubboService;
    }
}
