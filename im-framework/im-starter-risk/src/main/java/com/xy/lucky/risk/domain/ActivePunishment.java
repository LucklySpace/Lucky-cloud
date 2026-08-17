package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;

public record ActivePunishment(long id, long sceneMask, RiskAction action, String tag) {

    public boolean matches(RiskScene scene) {
        return (sceneMask & 1L << scene.ordinal()) != 0;
    }
}
