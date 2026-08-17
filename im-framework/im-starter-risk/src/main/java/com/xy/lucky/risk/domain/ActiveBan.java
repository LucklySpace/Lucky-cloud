package com.xy.lucky.risk.domain;

public record ActiveBan(long userId, int typeMask) {

    public boolean blocks(short type) {
        return type > 0 && type < Integer.SIZE && (typeMask & (1 << type)) != 0;
    }
}
