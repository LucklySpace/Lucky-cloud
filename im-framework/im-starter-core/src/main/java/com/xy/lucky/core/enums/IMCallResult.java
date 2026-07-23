package com.xy.lucky.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 通话结果——通话记录气泡（{@link IMessageContentType#CALL_RECORD}）的展示依据。
 *
 * <p>对标微信：接通过的显示时长；没接通的要区分是谁放弃的（主叫取消 / 被叫拒绝 / 无人接听），
 * 因为同一通话在主叫和被叫会话里的文案是不同的（"已取消" vs "对方已取消"）。</p>
 *
 * <p>客户端 constants/CallResult.ts 必须与此逐码对齐。</p>
 */
@Getter
@AllArgsConstructor
public enum IMCallResult {

    COMPLETED(0, "已接通并正常结束"),
    CANCELED(1, "主叫在对方接听前取消"),
    REJECTED(2, "被叫拒绝"),
    NO_ANSWER(3, "无人接听/超时"),
    FAILED(4, "异常结束（断线等）"),
    /** 被叫忙线（已在其它通话中）——主叫视角「对方忙线中」，被叫视角「忙线未接听」（对齐微信）。 */
    BUSY(5, "对方忙线中");

    private static final Map<Integer, IMCallResult> CODE_MAP =
            Stream.of(values()).collect(Collectors.toMap(IMCallResult::getCode, e -> e));

    private final Integer code;
    private final String description;

    public static IMCallResult fromCode(Integer code) {
        return code == null ? FAILED : CODE_MAP.getOrDefault(code, FAILED);
    }
}
