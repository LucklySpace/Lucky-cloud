package com.xy.lucky.message.common;

import com.xy.lucky.core.enums.IMessageType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IMessageTypeContractTest {

    /** 信封码是前后端线缆契约，数值必须稳定（防误改）。 */
    @Test
    void liveEnvelopeCodesAreStable() {
        assertThat(IMessageType.ACK.getCode()).isEqualTo(300);
        assertThat(IMessageType.ACK_RESP.getCode()).isEqualTo(301);
        assertThat(IMessageType.SEND_FAILED.getCode()).isEqualTo(304);
        assertThat(IMessageType.SYSTEM_NOTIFICATION.getCode()).isEqualTo(900);
        assertThat(IMessageType.BUSINESS_NOTIFICATION.getCode()).isEqualTo(903);
        assertThat(IMessageType.SINGLE_MESSAGE.getCode()).isEqualTo(1000);
        assertThat(IMessageType.GROUP_MESSAGE.getCode()).isEqualTo(1001);
        assertThat(IMessageType.VIDEO_MESSAGE.getCode()).isEqualTo(1002);
        assertThat(IMessageType.GROUP_OPERATION.getCode()).isEqualTo(1005);
        assertThat(IMessageType.MESSAGE_OPERATION.getCode()).isEqualTo(1006);
    }

    @Test
    void getByCodeRoundTripsAndRejectsRetiredCodes() {
        assertThat(IMessageType.getByCode(1005)).isEqualTo(IMessageType.GROUP_OPERATION);
        assertThat(IMessageType.fromCode(9999)).contains(IMessageType.UNKNOWN);
        assertThat(IMessageType.getByCode(null)).isNull();
        // 已下线的信令码（表情反应 400 / 好友 550 / 文件 600 / RTC 700 / 实体 500 …）不再解析
        assertThat(IMessageType.getByCode(400)).isNull();
        assertThat(IMessageType.getByCode(500)).isNull();
        assertThat(IMessageType.getByCode(550)).isNull();
        assertThat(IMessageType.getByCode(700)).isNull();
        assertThat(IMessageType.getByCode(1004)).isNull();
    }
}
