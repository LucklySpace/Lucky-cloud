package com.xy.lucky.push.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.push.api.dto.PushTestRequest;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link PushTaskController} HTTP 契约测试。
 */
class PushTaskControllerTest {

    private PushTaskService service;
    private PushApiConverter converter;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PushTaskService.class);
        converter = mock(PushApiConverter.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new PushTaskController(service, converter))
                .setValidator(validator)
                .build();
    }

    @Test
    void test_合法请求_入队并返回发送结果() throws Exception {
        when(converter.toCommand(any(PushTestRequest.class))).thenReturn(mock(OfflinePushCommand.class));
        when(service.enqueueOffline(any())).thenReturn(PushSendResult.accepted("task-1"));

        mvc.perform(post("/api/v1/push/tasks/test")
                        .contentType("application/json")
                        .content("{\"receiverIds\":[\"u1\"],\"title\":\"hi\",\"body\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.taskId").value("task-1"));
        verify(service).enqueueOffline(any());
    }

    @Test
    void test_空接收者_校验失败返回400() throws Exception {
        mvc.perform(post("/api/v1/push/tasks/test")
                        .contentType("application/json")
                        .content("{\"receiverIds\":[],\"title\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void page_合法分页参数_返回IPage() throws Exception {
        when(service.pageTasks(any())).thenReturn(new Page<PushTaskVo>(1, 20));
        mvc.perform(get("/api/v1/push/tasks").param("current", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(1));
    }

    @Test
    void page_超出每页上限_校验失败返回400() throws Exception {
        mvc.perform(get("/api/v1/push/tasks").param("current", "1").param("size", "500"))
                .andExpect(status().isBadRequest());
    }
}
