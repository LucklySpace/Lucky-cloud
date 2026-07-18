package com.xy.lucky.system.framework.auth;

import com.xy.lucky.general.response.domain.Result;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.xy.lucky.system")
public class AdminSecurityExceptionHandler {

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<?> handleSecurity(SecurityException ex) {
        return Result.failed(HttpStatus.UNAUTHORIZED.value(), ex.getMessage());
    }
}
