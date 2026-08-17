package com.xy.lucky.auth.controller;

import com.xy.lucky.auth.exception.handler.GlobalExceptionHandler;
import com.xy.lucky.auth.security.config.RSAKeyProperties;
import com.xy.lucky.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-auth 统一认证入口 {@link AuthController}。
 *
 * <p>通过 standalone MockMvc + 真实 LocalValidatorFactoryBean + 真实 {@link GlobalExceptionHandler}
 * 验证：URL 路由、请求体绑定、Bean Validation（@NotBlank）、以及 Result 统一响应装裱
 * （成功包装 {@code code=200}、校验失败映射 {@code code=201400}）。
 */
class AuthControllerTest {

    private AuthService authService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        RSAKeyProperties rsaKeyProperties = mock(RSAKeyProperties.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, rsaKeyProperties))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void loginShouldDelegateAndWrapSuccessResult() throws Exception {
        when(authService.login(any(), any())).thenReturn(null);

        mvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                {
                                  "principal": "13800000000",
                                  "credentials": "encrypted-password",
                                  "authType": "sms",
                                  "deviceType": "mobile"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("result.success"))
                .andExpect(jsonPath("$.data").doesNotExist());

        verify(authService).login(any(), any());
    }

    @Test
    void loginShouldRejectBlankAuthType() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                { "principal": "13800000000", "credentials": "pwd" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.containsString("认证类型")));
    }

    @Test
    void loginShouldRejectBlankPrincipalAndCredentials() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                { "principal": "", "credentials": "", "authType": "form" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.containsString("认证主体")))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.containsString("认证凭证")));
    }

    @Test
    void publicKeyShouldReturnWrappedMap() throws Exception {
        when(authService.getPublicKey()).thenReturn(Map.of("publicKey", "MIIBIjANBg...", "keyId", "k1"));

        mvc.perform(get("/api/v1/auth/publickey"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.publicKey").value("MIIBIjANBg..."))
                .andExpect(jsonPath("$.data.keyId").value("k1"));
    }

    @Test
    void unknownRouteShouldReturn404() throws Exception {
        mvc.perform(get("/api/v1/auth/nonexistent"))
                .andExpect(status().isNotFound());
    }
}
