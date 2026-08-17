package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;

import java.util.Locale;

/** 频控维度在规则加载期完成解析，决策热路径只执行枚举分支。 */
public enum RateDimension {
    USER,
    ACCOUNT,
    DEVICE,
    IP,
    TARGET,
    USER_TARGET,
    USER_CONTENT;

    public static RateDimension parse(String value) {
        if (value == null || value.isBlank()) {
            return USER;
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    }

    public String subjectKey(RiskCheckCommand command) {
        RiskSubject subject = command.subject();
        return switch (this) {
            case USER -> value("u", subject.userId());
            case ACCOUNT -> value("a", subject.account());
            case DEVICE -> value("d", subject.deviceId());
            case IP -> value("i", subject.ip());
            case TARGET -> value("t", subject.targetId());
            case USER_TARGET -> composite(value("u", subject.userId()), value("t", subject.targetId()));
            case USER_CONTENT -> composite(value("u", subject.userId()), value("c", command.attributes().get("contentHash")));
        };
    }

    private static String composite(String left, String right) {
        return left == null || right == null ? null : left + ':' + right;
    }

    private static String value(String prefix, Object value) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        return prefix + ':' + value;
    }
}
