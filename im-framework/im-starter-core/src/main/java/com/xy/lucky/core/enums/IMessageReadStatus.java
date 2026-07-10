package com.xy.lucky.core.enums;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Getter
@NoArgsConstructor
public enum IMessageReadStatus {

    UNREAD(0, "未读"),
    ALREADY_READ(1, "已读"),
    RECALL(2, "已撤回");

    private static final Map<Integer, IMessageReadStatus> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(IMessageReadStatus::getCode, e -> e));

    private Integer code;

    private String desc;

    IMessageReadStatus(Integer index, String desc) {
        this.code = index;
        this.desc = desc;
    }

    public static IMessageReadStatus getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<IMessageReadStatus> fromCode(Integer code) {
        return Optional.ofNullable(getByCode(code));
    }

}
