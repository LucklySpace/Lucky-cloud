package com.xy.lucky.auth.controller;

import com.xy.lucky.auth.exception.handler.GlobalExceptionHandler;
import com.xy.lucky.auth.service.OAuth2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-auth OAuth2.1 授权码流程 {@link OAuth2Controller}。
 * 验证路由/参数绑定（@ModelAttribute + @BindParam snake_case）与 @NotBlank 校验 + Result 统一装裱。
 */
class OAuth2ControllerTest {

    private OAuth2Service oauth2Service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        oauth2Service = mock(OAuth2Service.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new OAuth2Controller(oauth2Service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void authorizeShouldDelegateAndWrapResult() throws Exception {
        when(oauth2Service.authorize(any(), any())).thenReturn(null);

        mvc.perform(get("/api/v1/oauth2/authorize")
                        .param("response_type", "code")
                        .param("client_id", "desktop-client")
                        .param("redirect_uri", "https://lucky.example/callback")
                        .param("code_challenge", "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
                        .param("code_challenge_method", "S256")
                        .param("state", "xyz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(oauth2Service).authorize(any(), any());
    }

    @Test
    void authorizeShouldRejectMissingResponseType() throws Exception {
        mvc.perform(get("/api/v1/oauth2/authorize")
                        .param("client_id", "desktop-client")
                        .param("redirect_uri", "https://lucky.example/callback"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400));
    }

    @Test
    void tokenShouldDelegateAndWrapResult() throws Exception {
        when(oauth2Service.token(any(), any())).thenReturn(null);

        mvc.perform(post("/api/v1/oauth2/token")
                        .param("grant_type", "authorization_code")
                        .param("code", "auth-code-001")
                        .param("redirect_uri", "https://lucky.example/callback")
                        .param("client_id", "desktop-client")
                        .param("code_verifier", "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(oauth2Service).token(any(), any());
    }

    @Test
    void tokenShouldRejectMissingGrantType() throws Exception {
        mvc.perform(post("/api/v1/oauth2/token")
                        .param("code", "auth-code-001")
                        .param("redirect_uri", "https://lucky.example/callback")
                        .param("client_id", "desktop-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400));
    }
}
