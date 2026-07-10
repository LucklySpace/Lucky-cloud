package com.xy.lucky.core.enums;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 群成员角色枚举
 */
@Getter
@NoArgsConstructor
public enum IMemberStatus {

    GROUP_OWNER(0, "群主"),
    ADMIN(1, "管理员"),
    NORMAL(2, "普通成员"),
    MUTED(3, "禁言成员"),
    REMOVED(4, "已移除成员");

    private static final Map<Integer, IMemberStatus> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(IMemberStatus::getCode, e -> e));

    private Integer code;
    private String desc;

    IMemberStatus(Integer status, String desc) {
        this.desc = desc;
        this.code = status;
    }

    public static IMemberStatus getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<IMemberStatus> fromCode(Integer code) {
        return Optional.ofNullable(getByCode(code));
    }

}
