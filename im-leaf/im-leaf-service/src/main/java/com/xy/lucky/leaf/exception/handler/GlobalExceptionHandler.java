package com.xy.lucky.leaf.exception.handler;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice(basePackages = "com.xy.lucky.leaf")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    /** 业务异常（携带分类码，如 LEAF_ID_GENERATE_FAILED / LEAF_STRATEGY_NOT_FOUND） */
    @ExceptionHandler(GlobalException.class)
    public Result<?> handleGlobalException(GlobalException ex) {
        log.error("GlobalException[{}]: {}", ex.getCode(), ex.getMessage(), ex);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(BusinessException.class)
    public Result<?> handleBusinessException(BusinessException ex) {
        log.error("BusinessException[{}]: {}", ex.getCode(), ex.getMessage(), ex);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Result<?> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return Result.failed(ResultCode.AUTH_VALIDATION_INCOMPLETE, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public Result<?> handleIllegalState(IllegalStateException ex) {
        log.error("ID generation failed: {}", ex.getMessage(), ex);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR.getCode(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<?> handleGeneric(Exception ex) {
        log.error("Unhandled exception: {}", ex.getMessage(), ex);
        return Result.failed(ResultCode.INTERNAL_SERVER_ERROR);
    }
}
