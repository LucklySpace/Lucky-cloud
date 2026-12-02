package com.xy.lucky.system.framework.auth;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 后台业务/参数异常 → HTTP 400 + {@code {code,message}}，让前端把可操作的错误文案（如「国内链不得包含 console」）
 * 原样提示给管理员，而不是落到 Spring 默认 500 白页（无 message，前端只能显示 Internal Server Error）。
 *
 * <p>只接管预期内异常（{@link BusinessException} / {@link IllegalArgumentException}）；未预期异常仍走默认 500 便于排查。</p>
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.xy.lucky.system")
public class AdminBusinessExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleBusiness(BusinessException ex) {
        log.warn("event=system.admin action=business-error code={} message={}", ex.getCode(), ex.getMessage());
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("event=system.admin action=illegal-argument message={}", ex.getMessage());
        return Result.failed(HttpStatus.BAD_REQUEST.value(), ex.getMessage());
    }
}
