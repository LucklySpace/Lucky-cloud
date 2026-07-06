package com.xy.lucky.domain.support;

import com.xy.lucky.domain.po.ImSessionPo;

import java.util.Optional;

/**
 * 单聊/群聊 session 的公共规则：用户归一化、合法性校验、对端解析与会话构建。
 */
public final class ImSessionSupport {

    public static final short CHAT_TYPE_SINGLE = 1;
    public static final short CHAT_TYPE_GROUP = 2;
    public static final short SESSION_STATUS_NORMAL = 1;

    private ImSessionSupport() {
    }

    public static void validateSingleUsers(Long userAId, Long userBId) {
        if (userAId == null || userBId == null) {
            throw new IllegalArgumentException("单聊用户ID不能为空");
        }
        if (userAId.equals(userBId)) {
            throw new IllegalArgumentException("单聊会话不能指向同一用户: userId=" + userAId);
        }
    }

    public static long[] normalizeUserPair(long userAId, long userBId) {
        validateSingleUsers(userAId, userBId);
        return new long[]{Math.min(userAId, userBId), Math.max(userAId, userBId)};
    }

    public static ImSessionPo buildSingleSession(Long sessionId, Long userAId, Long userBId) {
        long[] pair = normalizeUserPair(userAId, userBId);
        return new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType(CHAT_TYPE_SINGLE)
                .setUserAId(pair[0])
                .setUserBId(pair[1])
                .setSessionStatus(SESSION_STATUS_NORMAL);
    }

    public static ImSessionPo buildGroupSession(Long sessionId, Long groupId) {
        if (groupId == null) {
            throw new IllegalArgumentException("群聊 groupId 不能为空");
        }
        return new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType(CHAT_TYPE_GROUP)
                .setGroupId(groupId)
                .setSessionStatus(SESSION_STATUS_NORMAL);
    }

    public static boolean isSingleSession(ImSessionPo session) {
        return session != null
                && CHAT_TYPE_SINGLE == Optional.ofNullable(session.getChatType()).orElse((short) 0);
    }

    public static boolean isGroupSession(ImSessionPo session) {
        return session != null
                && CHAT_TYPE_GROUP == Optional.ofNullable(session.getChatType()).orElse((short) 0);
    }

    public static boolean isInvalidSelfSession(ImSessionPo session) {
        if (!isSingleSession(session)) {
            return false;
        }
        Long userAId = session.getUserAId();
        Long userBId = session.getUserBId();
        return userAId != null && userAId.equals(userBId);
    }

    public static Long resolvePeerUserId(ImSessionPo session, Long ownerId) {
        if (session == null || ownerId == null || isInvalidSelfSession(session)) {
            return null;
        }
        Long userAId = session.getUserAId();
        Long userBId = session.getUserBId();
        if (userAId == null || userBId == null) {
            return null;
        }
        if (ownerId.equals(userAId)) {
            return userBId;
        }
        if (ownerId.equals(userBId)) {
            return userAId;
        }
        return null;
    }
}
