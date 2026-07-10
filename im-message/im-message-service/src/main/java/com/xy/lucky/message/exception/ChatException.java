package com.xy.lucky.message.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 会话异常
 */
public class ChatException extends GlobalException {

    public ChatException(String message) {
        super(ResultCode.MSG_CHAT_OPERATION_FAILED, message);
    }

    public ChatException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public ChatException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
