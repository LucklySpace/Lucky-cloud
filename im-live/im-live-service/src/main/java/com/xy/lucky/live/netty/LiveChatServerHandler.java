package com.xy.lucky.live.netty;

import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.entity.Message;
import com.xy.lucky.live.entity.Room;
import com.xy.lucky.live.entity.User;
import com.xy.lucky.live.media.MediaSession;
import com.xy.lucky.live.media.MediaSessionService;
import com.xy.lucky.live.room.CallRoomManager;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * WebSocket 信令处理器：只做协议分发与广播/IO。房间状态、生命周期与通话记录口径全在
 * {@link CallRoomManager}；媒体会话签发在 {@link MediaSessionService}。
 */
@Slf4j
@Component
@ChannelHandler.Sharable
public class LiveChatServerHandler extends SimpleChannelInboundHandler<Message> {

    /**
     * 空闲探测标记：首次空闲发一帧心跳探测并置位，收到任何上行即清除；若下一轮仍空闲（探测无回应）才关连接。
     * 避免通话中信令短暂静默（媒体走 LiveKit、信令无消息）被一次空闲就误杀。{@code @Sharable} 下状态必须挂 channel。
     */
    private static final AttributeKey<Boolean> HEARTBEAT_PENDING = AttributeKey.valueOf("live.heartbeat.pending");

    @Autowired
    private CallRoomManager roomManager;

    @Autowired
    private MediaSessionService mediaSessionService;

    @Autowired
    private com.xy.lucky.live.room.CallRoomAuthorizer callRoomAuthorizer;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) {
        // 任意上行都证明对端活着：清除空闲探测标记（含客户端心跳）
        ctx.channel().attr(HEARTBEAT_PENDING).set(null);
        if (message == null || message.getType() == null) {
            sendError(ctx, "invalid message");
            return;
        }
        String roomId = message.getRoomId();

        // userId 一律以握手鉴权（LiveAuthHandler）绑定的为准，客户端自报的 userId 不可信：
        // 否则任意连接都能冒充他人进任意房间。回写进报文，保证下游广播/花名册口径一致。
        String userId = ctx.channel().attr(LiveAuthHandler.USER_ID_ATTR).get();
        if (userId == null) {
            log.warn("信令连接缺少鉴权身份，关闭: channelId={}", ctx.channel().id().asShortText());
            ctx.close();
            return;
        }
        message.setUserId(userId);
        if (message.getUser() != null) {
            message.getUser().setUserId(userId);
        }

        switch (message.getType()) {
            case Constants.MSG_JOIN -> onJoin(ctx, roomId, userId, message);
            case Constants.MSG_LEAVE -> onLeave(roomId, userId, message.getReason());
            case Constants.MSG_SIGNAL -> onSignal(roomId, userId, message);
            case Constants.MSG_UPDATE -> onUpdate(roomId, userId, message);
            case Constants.MSG_HEARTBEAT -> onHeartbeat(ctx, roomId, userId);
            default -> sendUnknownType(ctx, message.getType());
        }
    }

    private void onJoin(ChannelHandlerContext ctx, String roomId, String userId, Message message) {
        // 鉴权闸（务必在 join / 签发 LiveKit token 之前）：房间号只用于定位，能否入会由权威身份校验裁决——
        // 私聊校验是会话参与者、群聊校验是正常群成员。不通过则不 join、不签发 token 并断连（越权尝试，fail-closed）。
        // sendMediaSession（唯一签发 token 处）只在此闸之后被调用，故 token 绝不会在校验前流出。
        if (!callRoomAuthorizer.canJoin(roomId, userId)) {
            log.warn("拒绝越权入会: userId={}, roomId={}, channelId={}", userId, roomId, ctx.channel().id().asShortText());
            sendError(ctx, "forbidden");
            ctx.close();
            return;
        }
        CallRoomManager.JoinOutcome outcome =
                roomManager.join(roomId, userId, ctx.channel(), message.getUser(), message.getMediaType());
        // 同连接改房：向旧房广播离开，花名册不悬空
        CallRoomManager.LeaveOutcome previousLeave = outcome.previousRoomLeave();
        if (previousLeave != null && !previousLeave.roomClosed()) {
            broadcast(previousLeave.room(),
                    roomMessage(Constants.MSG_LEAVE, previousLeave.room().getRoomId(), userId,
                            Constants.BODY_LEFT, previousLeave.room(), null), null);
        }
        Room room = outcome.room();
        // 签发媒体会话（provider + token/URL）
        sendMediaSession(ctx, roomId, userId, message.getUser() != null ? message.getUser().getName() : null);
        // 广播加入（含本人，便于对齐花名册）
        broadcast(room, roomMessage(Constants.MSG_JOIN, roomId, userId, Constants.BODY_JOINED, room, message), null);
    }

    /** reason 由客户端给（hangup/cancel/reject/timeout），通话记录气泡靠它区分"已取消/已拒绝"。 */
    private void onLeave(String roomId, String userId, String reason) {
        String leaveReason = (reason == null || reason.isBlank()) ? CallRoomManager.REASON_NORMAL : reason;
        CallRoomManager.LeaveOutcome outcome = roomManager.leave(roomId, userId, leaveReason);
        if (outcome != null && !outcome.roomClosed()) {
            broadcast(outcome.room(),
                    roomMessage(Constants.MSG_LEAVE, roomId, userId, Constants.BODY_LEFT, outcome.room(), null), null);
        }
    }

    private void onUpdate(String roomId, String userId, Message message) {
        Room room = roomManager.getRoom(roomId);
        // 只有房间当前成员才能向房内广播状态更新：否则未入会的鉴权用户可对任意 roomId 注入 UPDATE。
        if (room == null || !isRoomMember(room, userId)) {
            if (room != null) {
                log.warn("拒绝非成员 UPDATE 注入: userId={}, roomId={}", userId, roomId);
            }
            return;
        }
        // 状态更新广播给其他人（排除发送者自己）
        broadcast(room, roomMessage(Constants.MSG_UPDATE, roomId, userId, "updated", room, message), userId);
    }

    /** 房内自定义信令（如文字消息）转发给其他成员——排除发送者自己。 */
    private void onSignal(String roomId, String userId, Message message) {
        Room room = roomManager.getRoom(roomId);
        // 同 onUpdate：仅房间当前成员可发信令，杜绝未入会者对任意 roomId 注入 SIGNAL 消息。
        if (room == null || !isRoomMember(room, userId)) {
            if (room != null) {
                log.warn("拒绝非成员 SIGNAL 注入: userId={}, roomId={}", userId, roomId);
            }
            return;
        }
        broadcast(room, message, userId);
    }

    /** 请求者是否为房间当前成员（userId 已由握手鉴权绑定，见 channelRead0）。 */
    private boolean isRoomMember(Room room, String userId) {
        return room.getUserById(userId) != null;
    }

    private void onHeartbeat(ChannelHandlerContext ctx, String roomId, String userId) {
        log.debug("心跳: userId={}, roomId={}", userId, roomId);
        Room room = roomManager.getRoom(roomId);
        if (room != null) {
            User member = room.getUserById(userId);
            if (member != null) {
                // 刷新成员心跳/在线态——这份状态会随花名册序列化给客户端，不刷则恒为 join 时的旧值
                member.refreshHeartbeat();
            }
        }
        Message ack = roomMessage(Constants.MSG_HEARTBEAT, roomId, userId, Constants.BODY_HEARTBEAT_ACK, room, null);
        ctx.writeAndFlush(ack);
    }

    /** 加入房间后下发统一媒体会话描述符（LiveKit，经 MediaSessionService 签发）。 */
    private void sendMediaSession(ChannelHandlerContext ctx, String roomId, String userId, String displayName) {
        try {
            MediaSession session = mediaSessionService.issue(roomId, userId, displayName);
            Message m = new Message();
            m.setType("mediaSession");
            m.setRoomId(roomId);
            m.setUserId(userId);
            m.setBody("issued");
            m.setMediaSession(session);
            ctx.writeAndFlush(m);
        } catch (Exception e) {
            log.warn("签发媒体会话失败: roomId={}, userId={}", roomId, userId, e);
            sendError(ctx, "media_session_failed");
        }
    }

    /** 组装房间广播消息：成员快照 + userId 列表（不含 Channel 等不可序列化对象）。 */
    private Message roomMessage(String type, String roomId, String ownerId, String defaultBody, Room room, Message original) {
        Message m = new Message();
        m.setType(type);
        m.setRoomId(roomId);
        m.setOwnerId(ownerId);

        Set<User> members = room != null ? room.snapshotUsers() : Set.of();
        m.setUsers(members);
        m.setUserIds(members.stream().map(User::getUserId).toList());

        if (original != null) {
            if (original.getUser() != null) m.setUser(original.getUser());
            if (original.getBody() != null) m.setBody(original.getBody());
        }
        if (m.getBody() == null) {
            m.setBody(defaultBody);
        }
        return m;
    }

    /** 广播给房间成员；excludeUserId 非空则排除该用户（发送者）。 */
    private void broadcast(Room room, Message message, String excludeUserId) {
        if (room == null) {
            return;
        }
        for (User user : room.snapshotUsers()) {
            if (excludeUserId != null && excludeUserId.equals(user.getUserId())) {
                continue;
            }
            if (user.getChannel() != null && user.getChannel().isActive()) {
                user.getChannel().writeAndFlush(message);
            }
        }
    }

    private void sendUnknownType(ChannelHandlerContext ctx, String type) {
        log.debug("未知消息类型: {}", type);
        Message m = new Message();
        m.setBody("Unknown message type: " + type);
        ctx.writeAndFlush(m);
    }

    private void sendError(ChannelHandlerContext ctx, String body) {
        Message m = new Message();
        m.setType(Constants.MSG_ERROR); // 带 type，客户端按类型处理而非猜 body
        m.setBody(body);
        ctx.writeAndFlush(m);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        // 断线/移除：按 channel 上绑定的房间与握手 userId O(1) 定位并离开，房间空则归档。
        // channel 比对在 manager 内完成——旧连接迟到的关闭不会误踢已重连的成员。
        String userId = ctx.channel().attr(LiveAuthHandler.USER_ID_ATTR).get();
        CallRoomManager.LeaveOutcome outcome = roomManager.disconnect(ctx.channel(), userId);
        if (outcome != null && !outcome.roomClosed()) {
            broadcast(outcome.room(),
                    roomMessage(Constants.MSG_LEAVE, outcome.room().getRoomId(), outcome.userId(),
                            Constants.BODY_LEFT, outcome.room(), null),
                    null);
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
        if (!(evt instanceof IdleStateEvent idle) || idle.state() != IdleState.ALL_IDLE) {
            return;
        }
        // 探测优先于断开：首次空闲先发一帧心跳探测、置位并宽限一个周期；仅当探测后仍无任何上行才关连接。
        // 通话中信令连接常静默（媒体在 LiveKit），一次空闲就断会误杀正常通话；客户端心跳/重连是主保活。
        if (Boolean.TRUE.equals(ctx.channel().attr(HEARTBEAT_PENDING).get())) {
            log.info("心跳探测无回应，关闭连接: channelId={}", ctx.channel().id().asShortText());
            ctx.close(); // 触发 handlerRemoved → 成员离开 + 归档
        } else {
            ctx.channel().attr(HEARTBEAT_PENDING).set(Boolean.TRUE);
            sendHeartbeatProbe(ctx);
        }
    }

    /** 空闲时主动探测对端：发一帧心跳，客户端收到任意上行即被判活。roomId/userId 取自 channel 绑定。 */
    private void sendHeartbeatProbe(ChannelHandlerContext ctx) {
        if (!ctx.channel().isActive()) {
            return;
        }
        Message probe = new Message();
        probe.setType(Constants.MSG_HEARTBEAT);
        probe.setRoomId(ctx.channel().attr(CallRoomManager.ROOM_ID_ATTR).get());
        probe.setUserId(ctx.channel().attr(LiveAuthHandler.USER_ID_ATTR).get());
        probe.setBody("ping");
        ctx.writeAndFlush(probe);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        // 连接级 IO 异常（对端重置等）很常见，warn 只留一行；完整栈在 debug——排障时开 debug 不丢现场
        log.warn("信令连接异常，关闭: channelId={}, err={}", ctx.channel().id().asShortText(), cause.getMessage());
        log.debug("信令连接异常详情: channelId={}", ctx.channel().id().asShortText(), cause);
        ctx.close();
    }
}
