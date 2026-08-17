package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.exception.GlobalExceptionHandler;
import com.xy.lucky.database.web.service.ImGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：群数据库接口 {@link ImGroupController}。
 */
class ImGroupControllerTest {

    private ImGroupService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ImGroupService.class);
        ImGroupController controller = new ImGroupController();
        ReflectionTestUtils.setField(controller, "imGroupService", service);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void selectOneShouldDelegateAndWrapResult() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/database/group/selectOne")
                        .param("groupId", "1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(service).queryOne(1L);
    }

    @Test
    void selectOneShouldRejectMissingGroupId() throws Exception {
        mvc.perform(get("/api/v1/database/group/selectOne"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"));
    }
}
