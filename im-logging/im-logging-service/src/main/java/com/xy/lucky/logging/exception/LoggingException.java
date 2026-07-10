package com.xy.lucky.logging.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 日志异常
 */
public class LoggingException extends GlobalException {

    public LoggingException(String message) {
        super(ResultCode.LOGGING_ERROR, message);
    }

    public LoggingException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public LoggingException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
