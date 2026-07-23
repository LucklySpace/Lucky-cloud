package com.xy.lucky.message.common;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.model.IMCallState;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 通话子信令码契约（与 {@link IMessageTypeContractTest} 同旨）：
 * 700-710 必须与 lucky-client constants/CallType.ts、lucky-mobile constants/app_message.dart 逐码一致，
 * 且 call.state 帧的会话级状态字符串与两端解析器逐字一致。这里锁死码表，改动必须三端同步。
 */
class IMCallSignalTypeContractTest {

    @Test
    void callSignalCodesAreFrozen() {
        assertThat(IMCallSignalType.START_AUDIO_CALL.getCode()).isEqualTo(700);
        assertThat(IMCallSignalType.START_VIDEO_CALL.getCode()).isEqualTo(701);
        assertThat(IMCallSignalType.ACCEPT.getCode()).isEqualTo(702);
        assertThat(IMCallSignalType.REJECT.getCode()).isEqualTo(703);
        assertThat(IMCallSignalType.CANCEL.getCode()).isEqualTo(704);
        assertThat(IMCallSignalType.FAILED.getCode()).isEqualTo(705);
        assertThat(IMCallSignalType.HANGUP.getCode()).isEqualTo(706);
        assertThat(IMCallSignalType.CANDIDATE.getCode()).isEqualTo(707);
        assertThat(IMCallSignalType.OFFLINE.getCode()).isEqualTo(708);
        assertThat(IMCallSignalType.RINGING.getCode()).isEqualTo(709);
        assertThat(IMCallSignalType.CALL_STATE.getCode()).isEqualTo(710);
        assertThat(IMCallSignalType.STATE_SYNC.getCode()).isEqualTo(711);
        assertThat(IMCallSignalType.SWITCH_TO_VOICE.getCode()).isEqualTo(712);
        // 码表全集：新增子信令必须先来这里报到（并同步两端）
        assertThat(IMCallSignalType.values()).hasSize(13);
        assertThat(IMCallSignalType.fromCode(999)).isNull();
    }

    @Test
    void callResultCodesAreFrozen() {
        assertThat(com.xy.lucky.core.enums.IMCallResult.COMPLETED.getCode()).isEqualTo(0);
        assertThat(com.xy.lucky.core.enums.IMCallResult.CANCELED.getCode()).isEqualTo(1);
        assertThat(com.xy.lucky.core.enums.IMCallResult.REJECTED.getCode()).isEqualTo(2);
        assertThat(com.xy.lucky.core.enums.IMCallResult.NO_ANSWER.getCode()).isEqualTo(3);
        assertThat(com.xy.lucky.core.enums.IMCallResult.FAILED.getCode()).isEqualTo(4);
        assertThat(com.xy.lucky.core.enums.IMCallResult.BUSY.getCode()).isEqualTo(5);
        assertThat(com.xy.lucky.core.enums.IMCallResult.values()).hasSize(6);
        // 未知码回退 FAILED（保守：不臆造语义）
        assertThat(com.xy.lucky.core.enums.IMCallResult.fromCode(99))
                .isEqualTo(com.xy.lucky.core.enums.IMCallResult.FAILED);
    }

    @Test
    void callStateWireStringsAreFrozen() {
        assertThat(IMCallState.STATE_INVITING).isEqualTo("INVITING");
        assertThat(IMCallState.STATE_RINGING).isEqualTo("RINGING");
        assertThat(IMCallState.STATE_ESTABLISHING).isEqualTo("ESTABLISHING");
        assertThat(IMCallState.STATE_ACTIVE).isEqualTo("ACTIVE");
        assertThat(IMCallState.STATE_ENDED).isEqualTo("ENDED");
    }
}
