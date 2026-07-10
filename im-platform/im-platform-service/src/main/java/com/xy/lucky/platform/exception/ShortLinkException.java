package com.xy.lucky.platform.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 短链异常
 */
public class ShortLinkException extends GlobalException {

    public ShortLinkException(String message) {
        super(ResultCode.SHORT_LINK_OPERATION_FAILED, message);
    }

    public ShortLinkException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public ShortLinkException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
