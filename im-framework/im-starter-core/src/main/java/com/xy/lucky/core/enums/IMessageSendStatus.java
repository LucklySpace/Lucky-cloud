package com.xy.lucky.core.enums;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Getter
@NoArgsConstructor
public enum IMessageSendStatus {

    SUCCESS(0, "成功"),
    FAILED(1, "失败"),
    SENDING(2, "发送中"),
    OTHER(3, "其它异常");

    private static final Map<Integer, IMessageSendStatus> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(IMessageSendStatus::getCode, e -> e));

    private Integer code;

    private String desc;

    IMessageSendStatus(Integer index, String status) {
        this.code = index;
        this.desc = status;
    }

    public static IMessageSendStatus getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<IMessageSendStatus> fromCode(Integer code) {
        return Optional.ofNullable(getByCode(code));
    }

}
