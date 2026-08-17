package com.xy.lucky.risk.rpc;

import com.xy.lucky.risk.report.RiskReportService;
import com.xy.lucky.rpc.api.risk.RiskReportRpcService;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskPunishmentView;
import com.xy.lucky.rpc.api.risk.dto.RiskReportCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService(interfaceClass = RiskReportRpcService.class, timeout = 500, retries = 0)
@RequiredArgsConstructor
public class RiskReportRpcServiceImpl implements RiskReportRpcService {

    private final RiskReportService reportService;

    @Override
    public RiskReportReceipt submit(RiskReportCommand command) {
        return reportService.submit(command);
    }

    @Override
    public RiskAppealReceipt appeal(RiskAppealCommand command) {
        return reportService.appeal(command);
    }

    @Override
    public List<RiskPunishmentView> activePunishments(Long userId) {
        return reportService.activePunishments(userId);
    }
}
