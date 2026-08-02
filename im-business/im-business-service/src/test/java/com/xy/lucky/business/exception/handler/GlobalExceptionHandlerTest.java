package com.xy.lucky.business.exception.handler;

import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void nullPointerShouldReturnInternalServerError() {
        Result<?> result = handler.handle(new NullPointerException("boom"), null);

        assertEquals(ResultCode.INTERNAL_SERVER_ERROR.getCode(), result.getCode());
    }
}
