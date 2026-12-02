package com.xy.lucky.rpc.api.quartz.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.Serializable;
import java.util.Arrays;

/**
 * 调度过期策略(对标 xxl-job「调度过期策略」)：调度中心停机/集群整体不可用期间错过的触发，恢复后怎么办。
 *
 * <ul>
 *   <li>DO_NOTHING：忽略错过的窗口，只等下一次正常触发(Quartz withMisfireHandlingInstructionDoNothing)；</li>
 *   <li>FIRE_ONCE_NOW：立即补跑<b>一次</b>(多个错过窗口合并为一次，Quartz FireAndProceed)，不轰炸。</li>
 * </ul>
 * FIXED_RATE 对应 NextWithRemainingCount / NowWithRemainingCount；FIXED_DELAY 首枪 one-shot 不受影响。
 * 落库/序列化以 code 为契约(@JsonValue)，新增只追加、不重排。
 *
 * @author Lucky
 */
@Getter
@AllArgsConstructor
@Schema(description = "调度过期策略")
public enum MisfireStrategy implements BaseEnum, Serializable {
    @Schema(description = "忽略")
    DO_NOTHING(0, "忽略"),
    @Schema(description = "立即执行一次")
    FIRE_ONCE_NOW(1, "立即执行一次");

    @JsonValue
    private final Integer code;
    private final String desc;

    @JsonCreator
    public static MisfireStrategy of(Integer code) {
        return Arrays.stream(values())
                .filter(e -> e.code.equals(code))
                .findFirst()
                .orElse(FIRE_ONCE_NOW);
    }
}
