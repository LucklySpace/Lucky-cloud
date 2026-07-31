package com.xy.lucky.platform.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 表情包业务异常
 */
public class StickerException extends GlobalException {

    public StickerException(String message) {
        super(ResultCode.EMOJI_OPERATION_FAILED, message);
    }

    public StickerException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public StickerException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
