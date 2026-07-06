package com.xy.lucky.database.web.utils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

public final class DateTimeUtils {

    private DateTimeUtils() {}

    public static LocalDateTime getUtcLocalDateTime() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
