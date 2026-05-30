package com.xy.lucky.database.web.exception;

import com.xy.lucky.general.response.domain.Result;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void beforeBodyWriteShouldWrapPojoIntoResult() {
        Object body = handler.beforeBodyWrite(Map.of("groupId", 1001L), null, null, null, null, null);

        Result<?> result = assertInstanceOf(Result.class, body);
        assertEquals(200, result.getCode());
        assertInstanceOf(Map.class, result.getData());
    }

    @Test
    void beforeBodyWriteShouldSerializeWrappedString() {
        Object body = handler.beforeBodyWrite("ok", null, null, null, null, null);

        String json = assertInstanceOf(String.class, body);
        assertTrue(json.contains("\"code\":200"));
        assertTrue(json.contains("\"data\":\"ok\""));
    }
}
