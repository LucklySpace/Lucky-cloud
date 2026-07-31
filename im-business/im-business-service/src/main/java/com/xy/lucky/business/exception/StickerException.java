package com.xy.lucky.business.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 表情包业务异常。原 im-platform StickerException 迁入 business，为 {@link GlobalException} 的薄封装。
 */
public class StickerException extends GlobalException {

    public StickerException(String message) {
        super(ResultCode.STICKER_OPERATION_FAILED, message);
    }

    public StickerException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public StickerException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }
}
