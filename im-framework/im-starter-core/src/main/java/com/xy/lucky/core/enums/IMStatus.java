package com.xy.lucky.core.enums;


import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 好友关系的状态:1表示正常，0表示删除。可以为空，表示状态未知或未记录。
 * 拉黑标志:     1表示正常，0表示拉黑。可以为空，表示拉黑状态未知或未记录。
 * 阅读状态:     1表示已读，0表示未读。可以为空，表示阅读状态未知或未记录。
 * 审批状态:     1表示同意，0表示拒绝
 * 群组类型：    1表示私有群（类似微信），0表示公开群（类似QQ）
 * 全员禁言：    1表示不禁言，0表示禁言
 * 群组状态：    1表示正常，0表示解散
 */
@Getter
@NoArgsConstructor
public enum IMStatus {

    YES(1, "yes"),
    NO(0, "no");

    private static final Map<Integer, IMStatus> CODE_MAP =
            Stream.of(values()).collect(Collectors.toUnmodifiableMap(IMStatus::getCode, e -> e));

    private Integer code;
    private String desc;

    IMStatus(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static IMStatus getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    public static Optional<IMStatus> fromCode(Integer code) {
        return Optional.ofNullable(getByCode(code));
    }
}
