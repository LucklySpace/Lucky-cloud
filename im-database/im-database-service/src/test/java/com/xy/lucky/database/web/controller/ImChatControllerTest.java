package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.exception.GlobalExceptionHandler;
import com.xy.lucky.database.web.service.ImChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：用户会话数据库接口 {@link ImChatController}。
 */
class ImChatControllerTest {

    private ImChatService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ImChatService.class);
        ImChatController controller = new ImChatController();
        ReflectionTestUtils.setField(controller, "imChatService", service);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void selectListShouldDelegateAndWrapResult() throws Exception {
        when(service.queryList(1L, null)).thenReturn(List.of());

        MvcResult result = mvc.perform(get("/api/v1/database/chat/selectList")
                        .param("userId", "1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(service).queryList(1L, null);
    }

    @Test
    void selectListShouldRejectMissingUserId() throws Exception {
        mvc.perform(get("/api/v1/database/chat/selectList"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"));
    }
}
