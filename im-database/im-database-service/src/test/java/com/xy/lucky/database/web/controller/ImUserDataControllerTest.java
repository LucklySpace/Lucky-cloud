package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.exception.GlobalExceptionHandler;
import com.xy.lucky.database.web.service.ImUserDataService;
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
 * HTTP 接口功能测试：用户数据数据库接口 {@link ImUserDataController}。
 */
class ImUserDataControllerTest {

    private ImUserDataService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ImUserDataService.class);
        ImUserDataController controller = new ImUserDataController();
        ReflectionTestUtils.setField(controller, "imUserDataService", service);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void selectListShouldDelegateAndWrapResult() throws Exception {
        when(service.queryByKeyword("ab")).thenReturn(List.of());

        MvcResult result = mvc.perform(get("/api/v1/database/user/data/selectList")
                        .param("keyword", "ab"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(service).queryByKeyword("ab");
    }

    @Test
    void selectListShouldRejectMissingKeyword() throws Exception {
        mvc.perform(get("/api/v1/database/user/data/selectList"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201400))
                .andExpect(jsonPath("$.message").value("auth.validation_incomplete"));
    }
}
