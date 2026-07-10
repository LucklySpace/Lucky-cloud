package com.xy.lucky.general.exception;

import com.xy.lucky.general.response.domain.ResultCode;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 业务异常
 */
@Data
public class BusinessException extends RuntimeException implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private int code;

    private String message;

    public BusinessException(String message) {
        // 修复：此前 code 默认 0（无意义）；无明确分类码时归为通用失败码
        this.code = ResultCode.FAIL.getCode();
        this.message = message;
    }

    public BusinessException(ResultCode resultEnum) {
        this.code = resultEnum.getCode();
        this.message = resultEnum.getMessage();
    }

    /**
     * 分类码 + 人类可读明细：码用于分类/前端处理，明细用于展示与排查。
     */
    public BusinessException(ResultCode resultEnum, String message) {
        this.code = resultEnum.getCode();
        this.message = message;
    }
}
