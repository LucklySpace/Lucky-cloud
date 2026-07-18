package com.xy.lucky.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 通话媒体类型——决定通话记录气泡显示摄像机还是听筒图标。
 *
 * <p>客户端 constants/CallResult.ts 必须与此逐码对齐。</p>
 */
@Getter
@AllArgsConstructor
public enum IMCallMediaType {

    VIDEO(1, "视频通话"),
    VOICE(2, "语音通话");

    private final Integer code;
    private final String description;
}
