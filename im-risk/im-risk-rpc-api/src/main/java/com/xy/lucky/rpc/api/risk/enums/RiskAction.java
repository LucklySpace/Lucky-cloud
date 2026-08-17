package com.xy.lucky.rpc.api.risk.enums;

public enum RiskAction {
    ALLOW(0),
    RECORD(10),
    CHALLENGE(30),
    REVIEW(40),
    THROTTLE(50),
    REJECT(80),
    BAN(100);

    private final int severity;

    RiskAction(int severity) {
        this.severity = severity;
    }

    public int severity() {
        return severity;
    }
}
