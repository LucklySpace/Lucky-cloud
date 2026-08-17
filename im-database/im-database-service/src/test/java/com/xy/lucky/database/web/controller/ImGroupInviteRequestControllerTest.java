package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.exception.GlobalExceptionHandler;
import com.xy.lucky.database.web.service.ImGroupInviteRequestService;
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
 * HTTP 接口功能测试：群邀请请求数据库接口 {@link ImGroupInviteRequestController}。
 */
class ImGroupInviteRequestControllerTest {

    private ImGroupInviteRequestService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ImGroupInviteRequestService.class);
        ImGroupInviteRequestController controller = new ImGroupInviteRequestController();
        ReflectionTestUtils.setField(controller, "imGroupInviteRequestService", service);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void selectListShouldDelegateAndWrapResult() throws Exception {
        when(service.queryList(1L, null, null)).thenReturn(List.of());

        MvcResult result = mvc.perform(get("/api/v1/database/group/invite/selectList")
                        .param("groupId", "1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(service).queryList(1L, null, null);
    }

    @Test
    void selectOneShouldRejectMissingApplyId() throws Exception {
        mvc.perform(get("/api/v1/database/group/invite/selectOne"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"));
    }
}
