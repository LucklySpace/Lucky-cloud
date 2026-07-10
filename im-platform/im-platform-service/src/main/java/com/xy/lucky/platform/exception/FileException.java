package com.xy.lucky.platform.exception;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;

/**
 * 文件异常
 */
public class FileException extends GlobalException {

    public FileException(String message) {
        super(ResultCode.FILE_OPERATION_FAILED, message);
    }

    public FileException(ResultCode resultEnum) {
        super(resultEnum);
    }

    public FileException(ResultCode resultEnum, String message) {
        super(resultEnum, message);
    }

}
