package com.xy.lucky.rpc.api.risk;

import com.xy.lucky.rpc.api.risk.dto.RiskAppealCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskPunishmentView;
import com.xy.lucky.rpc.api.risk.dto.RiskReportCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;

import java.util.List;

public interface RiskReportRpcService {

    RiskReportReceipt submit(RiskReportCommand command);

    RiskAppealReceipt appeal(RiskAppealCommand command);

    /** 查询指定用户当前生效的处罚，供其本人在客户端查看限制与发起申诉。 */
    List<RiskPunishmentView> activePunishments(Long userId);
}
