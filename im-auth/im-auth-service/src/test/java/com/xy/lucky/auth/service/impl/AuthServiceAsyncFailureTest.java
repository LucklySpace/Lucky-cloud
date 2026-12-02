package com.xy.lucky.auth.service.impl;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthServiceAsyncFailureTest {

    @Test
    @DisplayName("登录并行前置任务应保留认证业务异常")
    void awaitAllShouldUnwrapAuthenticationFailure() {
        AuthenticationFailException expected =
                new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
        CompletableFuture<Void> failed = CompletableFuture.failedFuture(expected);

        AuthenticationFailException actual = assertThrows(
                AuthenticationFailException.class,
                () -> AuthServiceImpl.awaitAll(failed));

        assertSame(expected, actual);
    }
}
