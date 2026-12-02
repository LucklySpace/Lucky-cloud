package com.xy.lucky.rpc.api.quartz.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.Serializable;
import java.util.Arrays;

/**
 * 并发/阻塞处理策略(对标 xxl-job「阻塞处理策略」)：同一任务上一轮尚未结束时，新一轮触发怎么办。
 *
 * <ul>
 *   <li>SERIAL：集群级串行(Quartz @DisallowConcurrentExecution)，新触发排队等待；</li>
 *   <li>PARALLEL：不管，直接并发跑；</li>
 *   <li>DISCARD_LATER：丢弃本次触发(记一行跳过日志)——集群级判定，依据 qrtz_fired_triggers 中同任务的在途执行；</li>
 *   <li>COVER_EARLY：覆盖之前——中断本节点上仍在跑的上一轮后再执行；上一轮在其它节点时只能并行(记日志说明)，
 *       调度中心无法跨节点中断，与 xxl-job 的「杀执行器线程」在语义上等价、在跨节点时退化。</li>
 * </ul>
 * 落库/序列化以 code 为契约(@JsonValue)，新增只追加、不重排。
 *
 * @author Lucky
 */
@Getter
@AllArgsConstructor
@Schema(description = "并发策略")
public enum ConcurrencyStrategy implements BaseEnum, Serializable {

    @Schema(description = "串行")
    SERIAL(0, "串行"),

    @Schema(description = "并行")
    PARALLEL(1, "并行"),
    @Schema(description = "丢弃后续")
    DISCARD_LATER(2, "丢弃后续"),
    @Schema(description = "覆盖之前")
    COVER_EARLY(3, "覆盖之前");

    @JsonValue
    private final Integer code;
    private final String desc;

    @JsonCreator
    public static ConcurrencyStrategy of(Integer code) {
        return Arrays.stream(values())
                .filter(e -> e.code.equals(code))
                .findFirst()
                .orElse(null);
    }
}
