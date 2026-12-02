package com.xy.lucky.rpc.api.quartz.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.Serializable;
import java.util.Arrays;

/**
 * 触发来源(执行日志维度，对标 xxl-job 日志的「触发类型」)：本行日志是谁触发的。
 * 落库/序列化以 code 为契约(@JsonValue)，新增只追加、不重排。
 */
@Getter
@AllArgsConstructor
@Schema(description = "触发来源")
public enum TriggerSource implements BaseEnum, Serializable {
    @Schema(description = "调度")
    SCHEDULE(0, "调度"),
    @Schema(description = "手动")
    MANUAL(1, "手动"),
    @Schema(description = "重试")
    RETRY(2, "重试"),
    @Schema(description = "父任务")
    PARENT(3, "父任务"),
    @Schema(description = "过期补跑")
    MISFIRE(4, "过期补跑");

    @JsonValue
    private final Integer code;
    private final String desc;

    @JsonCreator
    public static TriggerSource of(Integer code) {
        return Arrays.stream(values())
                .filter(e -> e.code.equals(code))
                .findFirst()
                .orElse(SCHEDULE);
    }
}
