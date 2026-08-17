package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.risk.AppealSubmitRequest;
import com.xy.lucky.business.api.dto.risk.ReportSubmitRequest;
import com.xy.lucky.business.config.SystemRuntimeConfigReader;
import com.xy.lucky.business.risk.BusinessRiskGuard;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.risk.RiskReportRpcService;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskPunishmentView;
import com.xy.lucky.rpc.api.risk.dto.RiskReportCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RiskReportService {

    /** 举报功能开关（im_config，scope=BOTH，随登录下发客户端）。 */
    private static final String CONFIG_REPORT_ENABLED = "im.risk.report.enabled";
    /** 申诉功能开关（im_config，scope=BOTH，随登录下发客户端）。 */
    private static final String CONFIG_APPEAL_ENABLED = "im.risk.appeal.enabled";

    private final BusinessRiskGuard riskGuard;
    private final SystemRuntimeConfigReader configReader;

    @DubboReference(check = false, timeout = 800, retries = 0)
    private RiskReportRpcService reportRpcService;

    public RiskReportReceipt submit(Long reporterId, ReportSubmitRequest request) {
        if (!configReader.getBoolean(CONFIG_REPORT_ENABLED, true)) {
            throw new GlobalException(ResultCode.FORBIDDEN, "举报功能当前已关闭");
        }
        riskGuard.check(RiskScene.REPORT_SUBMIT, reporterId,
                request.targetType().name() + ':' + request.targetId(),
                Map.of("targetType", request.targetType().name(), "reason", request.reason().name()));
        return reportRpcService.submit(new RiskReportCommand(
                request.requestId(), reporterId, request.targetType(), request.targetId(),
                request.reason(), request.description()));
    }

    public RiskAppealReceipt appeal(Long appellantId, AppealSubmitRequest request) {
        if (!configReader.getBoolean(CONFIG_APPEAL_ENABLED, true)) {
            throw new GlobalException(ResultCode.FORBIDDEN, "申诉功能当前已关闭");
        }
        return reportRpcService.appeal(new RiskAppealCommand(
                request.requestId(), request.punishmentId(), appellantId, request.reason()));
    }

    /** 用户查看自己当前生效的处罚，作为申诉入口的数据来源。 */
    public List<RiskPunishmentView> myPunishments(Long userId) {
        return reportRpcService.activePunishments(userId);
    }
}
