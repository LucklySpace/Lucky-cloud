package com.xy.lucky.core.enums;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 拉黑来源，对应 {@code im_friend_blacklist.black_source}。
 */
@Getter
@NoArgsConstructor
public enum IMBlackSource {

    MANUAL((short) 1, "手动"),
    RISK_CONTROL((short) 2, "系统风控"),
    COMPLAINT((short) 3, "投诉触发");

    private static final Map<Short, IMBlackSource> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(IMBlackSource::getCode, e -> e));

    private Short code;
    private String desc;

    IMBlackSource(Short code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static IMBlackSource getByCode(Short code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<IMBlackSource> fromCode(Short code) {
        return Optional.ofNullable(getByCode(code));
    }
}
