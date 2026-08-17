package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.exception.GlobalExceptionHandler;
import com.xy.lucky.database.web.service.ImGroupNoticeService;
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
 * HTTP 接口功能测试：群公告数据库接口 {@link ImGroupNoticeController}。
 */
class ImGroupNoticeControllerTest {

    private ImGroupNoticeService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ImGroupNoticeService.class);
        ImGroupNoticeController controller = new ImGroupNoticeController();
        ReflectionTestUtils.setField(controller, "imGroupNoticeService", service);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void selectListShouldDelegateAndWrapResult() throws Exception {
        when(service.queryList(1L)).thenReturn(List.of());

        MvcResult result = mvc.perform(get("/api/v1/database/group/notice/selectList")
                        .param("groupId", "1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(service).queryList(1L);
    }

    @Test
    void selectListShouldRejectMissingGroupId() throws Exception {
        mvc.perform(get("/api/v1/database/group/notice/selectList"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"));
    }
}
