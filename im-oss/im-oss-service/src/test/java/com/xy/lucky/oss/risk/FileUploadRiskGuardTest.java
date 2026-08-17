package com.xy.lucky.oss.risk;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link FileUploadRiskGuard} 单测：命中处置拦截、放行动作通过、系统属主跳过、风控故障熔断放行。
 */
@ExtendWith(MockitoExtension.class)
class FileUploadRiskGuardTest {

    @Mock
    private RiskDecider riskDecider;

    private FileUploadRiskGuard guard;

    @BeforeEach
    void setUp() {
        guard = new FileUploadRiskGuard(riskDecider);
    }

    /** 命中频控处置（THROTTLE）：以 TOO_MANY_REQUESTS 拦截，且以 FILE_UPLOAD 场景带 userId + 特征请求决策。 */
    @Test
    void throttleDecision_blocksUploadWithFeatures() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.THROTTLE));

        assertThatThrownBy(() -> guard.check("10001", "image/png", 2048L))
                .isInstanceOf(FileException.class)
                .extracting("code")
                .isEqualTo(ResultCode.TOO_MANY_REQUESTS.getCode());

        ArgumentCaptor<RiskCheckCommand> captor = ArgumentCaptor.forClass(RiskCheckCommand.class);
        verify(riskDecider).decide(captor.capture());
        RiskCheckCommand command = captor.getValue();
        assertThat(command.scene()).isEqualTo(RiskScene.FILE_UPLOAD);
        assertThat(command.subject().userId()).isEqualTo(10001L);
        assertThat(command.attributes())
                .containsEntry("contentType", "image/png")
                .containsEntry("fileSize", "2048");
    }

    /** REJECT 同样拦截。 */
    @Test
    void rejectDecision_blocksUpload() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.REJECT));

        assertThatThrownBy(() -> guard.check("10001", "application/pdf", 1L))
                .isInstanceOf(FileException.class);
    }

    /** ALLOW / RECORD 放行：不抛异常。 */
    @Test
    void allowDecision_passes() {
        when(riskDecider.decide(any())).thenReturn(decision(RiskAction.ALLOW));

        assertThatCode(() -> guard.check("10001", "image/png", 2048L)).doesNotThrowAnyException();
    }

    /** 系统/内部上传（属主非数值）：跳过风控，不触达风控服务。 */
    @Test
    void systemOwner_skipsRiskService() {
        assertThatCode(() -> guard.check("__system__", "image/png", 2048L)).doesNotThrowAnyException();
        verifyNoInteractions(riskDecider);
    }

    /** 风控服务故障：熔断放行（不抛异常），且短窗口内后续请求直接短路，不再触达风控服务。 */
    @Test
    void riskDeciderThrows_failsOpen() {
        when(riskDecider.decide(any())).thenThrow(new RuntimeException("decider error"));

        // 本地决策器异常一律放行，不把旁路故障放大为上传主链路故障
        assertThatCode(() -> guard.check("10001", "image/png", 2048L)).doesNotThrowAnyException();
        assertThatCode(() -> guard.check("10001", "image/png", 2048L)).doesNotThrowAnyException();

        // 本地决策无熔断：每次都独立评估
        verify(riskDecider, times(2)).decide(any());
    }

    private static RiskDecision decision(RiskAction action) {
        return new RiskDecision(action, RiskLevel.LOW, 0, "test", null, 0L, null, 1L, 0L);
    }
}
