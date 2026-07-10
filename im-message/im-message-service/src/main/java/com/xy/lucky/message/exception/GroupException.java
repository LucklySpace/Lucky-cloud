package com.xy.lucky.message.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 群组异常
 */
public class GroupException extends GlobalException {

    public GroupException(String message) {
        super(ResultCode.MSG_GROUP_OPERATION_FAILED, message);
    }

    public GroupException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public GroupException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
