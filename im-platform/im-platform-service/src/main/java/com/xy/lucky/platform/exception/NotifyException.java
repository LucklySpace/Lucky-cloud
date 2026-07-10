package com.xy.lucky.platform.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

public class NotifyException extends GlobalException {

    public NotifyException(String message) {
        super(ResultCode.NOTIFY_OPERATION_FAILED, message);
    }

    public NotifyException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public NotifyException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }
}
