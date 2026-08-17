package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.enums.RiskAction;

public record CompiledIpRule(long id, IpNetwork network, boolean whitelist, RiskAction action, String cidr) {
}
