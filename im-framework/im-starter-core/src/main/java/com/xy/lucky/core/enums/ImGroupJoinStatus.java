package com.xy.lucky.core.enums;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 群组加入状态
 * 0禁止申请，1需要审批，2允许自由加入
 */
@Getter
@NoArgsConstructor
public enum ImGroupJoinStatus {

    BAN(0, "禁止申请"),
    APPROVE(1, "需要审批"),
    FREE(2, "允许自由加入");

    private static final Map<Integer, ImGroupJoinStatus> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(ImGroupJoinStatus::getCode, e -> e));

    private Integer code;
    private String desc;

    ImGroupJoinStatus(Integer index, String desc) {
        this.code = index;
        this.desc = desc;
    }

    public static ImGroupJoinStatus getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<ImGroupJoinStatus> fromCode(Integer code) {
        return Optional.ofNullable(getByCode(code));
    }

}
