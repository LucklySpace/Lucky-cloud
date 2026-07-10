package com.xy.lucky.business.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 消息异常
 */
public class MessageException extends GlobalException {

    public MessageException(String message) {
        super(ResultCode.RELATION_OPERATION_FAILED, message);
    }

    public MessageException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public MessageException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
