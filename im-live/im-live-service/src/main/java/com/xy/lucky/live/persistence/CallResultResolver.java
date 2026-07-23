package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMCallResult;
import com.xy.lucky.live.constant.CallEndReason;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 由通话快照推导对外的通话结果 {@link IMCallResult}（会话气泡与 CDR 共用一份口径）。
 *
 * <p><b>为什么单独抽出来：</b>此前 {@code CallMessageNotifier#resolveResult} 只看<i>主叫一个人</i>的
 * leave 原因，遇到「主叫镜像原因丢失 / 角色串位」就会误判——例如把被叫拒接记成已取消、把接通前断线
 * 记成无人接听（生产日志里 {@code result=2} 那条即此类）。这里改为：</p>
 * <ul>
 *   <li>有第 2 人进过房间 = 双方在媒体房间会合过 → {@link IMCallResult#COMPLETED}；</li>
 *   <li>未接通时<b>综合所有参与者</b>的离开原因，按 <em>拒绝 &gt; 断线异常 &gt; 无人接听 &gt; 主叫取消</em>
 *       的优先级角色无关地判定终止动作。</li>
 * </ul>
 *
 * <p>纯函数、无副作用、无外部依赖，便于单测（见 {@code CallResultResolverTest}）。</p>
 */
public final class CallResultResolver {

    private CallResultResolver() {
    }

    public static IMCallResult resolve(CallSnapshot s) {
        if (s == null) {
            return IMCallResult.FAILED;
        }
        // 有第 2 人进过房间 → 无论后续怎么结束都算已接通
        if (s.peakParticipantCount() >= 2) {
            return IMCallResult.COMPLETED;
        }

        // 未接通：综合所有参与者的离开原因（不再只看主叫），角色无关地判定
        Set<CallEndReason> reasons = reasonsOf(s);
        if (reasons.contains(CallEndReason.REJECT)) {
            return IMCallResult.REJECTED;   // 被叫拒接（主叫会镜像 reject 离开）
        }
        if (reasons.contains(CallEndReason.DISCONNECT)) {
            return IMCallResult.FAILED;     // 接通前断线/心跳超时 = 异常结束（IMCallResult.FAILED 定义即"断线等"）
        }
        if (reasons.contains(CallEndReason.TIMEOUT)) {
            return IMCallResult.NO_ANSWER;  // 振铃超时无人接
        }

        // 主叫在对方接听前主动取消 / 挂断 → 已取消
        CallEndReason initiator = CallEndReason.fromWire(leaveReasonOf(s, s.initiatorId()));
        if (initiator == CallEndReason.CANCEL || initiator == CallEndReason.HANGUP) {
            return IMCallResult.CANCELED;
        }

        // 没有任何明确信号（normal/未知）→ 保守记为无人接听
        return IMCallResult.NO_ANSWER;
    }

    /** 收集快照内所有参与者的离开原因（去重成枚举集合）。 */
    private static Set<CallEndReason> reasonsOf(CallSnapshot s) {
        Set<CallEndReason> reasons = EnumSet.noneOf(CallEndReason.class);
        List<CallSnapshot.Participant> participants = s.participants();
        if (participants != null) {
            for (CallSnapshot.Participant p : participants) {
                reasons.add(CallEndReason.fromWire(p.leaveReason()));
            }
        }
        return reasons;
    }

    /** 取指定用户（通常是主叫）的原始离开原因字符串。 */
    private static String leaveReasonOf(CallSnapshot s, String userId) {
        List<CallSnapshot.Participant> participants = s.participants();
        if (participants == null || userId == null) {
            return null;
        }
        return participants.stream()
                .filter(p -> userId.equals(p.userId()))
                .map(CallSnapshot.Participant::leaveReason)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}
