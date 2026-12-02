package com.xy.lucky.push.converter;

import com.xy.lucky.push.api.dto.PushDeviceRegisterRequest;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushPlatform;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 守卫：MapStruct 里的 String→String default 方法(maskHash)只能作用于 tokenHash，
 * 绝不能悄悄套到 userId/deviceId/token 等业务字段上（曾导致设备注册全被脱敏、推送找不到设备）。
 */
class PushApiConverterTest {

    private final PushApiConverter converter = new PushApiConverterImpl();

    @Test
    void registerCommandKeepsBusinessFieldsVerbatim() {
        PushDeviceRegisterRequest request = new PushDeviceRegisterRequest();
        request.setDeviceId("device-abcdef-0001");
        request.setPlatform(PushPlatform.ANDROID);
        request.setChannel(PushChannel.OPPO);
        request.setToken("oppo-regid-0123456789abcdef");
        request.setAppCode("default");

        PushDeviceRegisterCommand command = converter.toCommand(request, "100000000000000001");

        assertThat(command.getUserId()).isEqualTo("100000000000000001");
        assertThat(command.getDeviceId()).isEqualTo("device-abcdef-0001");
        assertThat(command.getToken()).isEqualTo("oppo-regid-0123456789abcdef");
        assertThat(command.getAppCode()).isEqualTo("default");
        assertThat(command.getChannel()).isEqualTo(PushChannel.OPPO);
    }

    @Test
    void deviceVoMasksOnlyTokenHash() {
        PushDevicePo po = new PushDevicePo();
        po.setUserId("100000000000000001");
        po.setDeviceId("device-abcdef-0001");
        po.setChannel("OPPO");
        po.setTokenHash("0123456789abcdef0123456789abcdef");

        PushDeviceVo vo = converter.toVo(po);

        assertThat(vo.getUserId()).isEqualTo("100000000000000001");
        assertThat(vo.getDeviceId()).isEqualTo("device-abcdef-0001");
        assertThat(vo.getChannel()).isEqualTo("OPPO");
        assertThat(vo.getTokenHash()).isEqualTo("01234567****cdef");
    }

    @Test
    void taskVoKeepsIdsAndStatus() {
        PushTaskPo po = new PushTaskPo();
        po.setTaskId("80211efce14c4648ab1d3439766aded3");
        po.setReceiverId("100000000000000001");
        po.setStatus("SENT");

        PushTaskVo vo = converter.toVo(po);

        assertThat(vo.getTaskId()).isEqualTo("80211efce14c4648ab1d3439766aded3");
        assertThat(vo.getReceiverId()).isEqualTo("100000000000000001");
        assertThat(vo.getStatus()).isEqualTo("SENT");
    }
}
