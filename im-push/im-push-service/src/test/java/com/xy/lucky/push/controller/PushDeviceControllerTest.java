package com.xy.lucky.push.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.push.api.dto.PushDeviceRegisterRequest;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.service.PushDeviceService;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link PushDeviceController} HTTP 契约测试。
 */
class PushDeviceControllerTest {

    private PushDeviceService service;
    private PushApiConverter converter;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PushDeviceService.class);
        converter = mock(PushApiConverter.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new PushDeviceController(service, converter))
                .setValidator(validator)
                .build();
    }

    @Test
    void register_合法请求且带userId头_注册成功() throws Exception {
        when(converter.toCommand(any(PushDeviceRegisterRequest.class), any())).thenReturn(mock(PushDeviceRegisterCommand.class));

        mvc.perform(post("/api/v1/push/devices/register")
                        .header("X-User-Id", "1001")
                        .contentType("application/json")
                        .content("{\"deviceId\":\"dev1\",\"platform\":\"IOS\",\"channel\":\"APNS\",\"token\":\"tok123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(service).register(any());
    }

    @Test
    void register_缺token_校验失败返回400() throws Exception {
        mvc.perform(post("/api/v1/push/devices/register")
                        .header("X-User-Id", "1001")
                        .contentType("application/json")
                        .content("{\"deviceId\":\"dev1\",\"platform\":\"IOS\",\"channel\":\"APNS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_缺userId头_返回未授权业务码() throws Exception {
        mvc.perform(post("/api/v1/push/devices/register")
                        .contentType("application/json")
                        .content("{\"deviceId\":\"dev1\",\"platform\":\"IOS\",\"channel\":\"APNS\",\"token\":\"tok123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void unregister_合法请求_注销成功() throws Exception {
        mvc.perform(delete("/api/v1/push/devices/unregister")
                        .header("X-User-Id", "1001")
                        .param("deviceId", "dev1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(service).unregister(any());
    }

    @Test
    void unregister_非法通道_返回参数错误业务码() throws Exception {
        mvc.perform(delete("/api/v1/push/devices/unregister")
                        .header("X-User-Id", "1001")
                        .param("deviceId", "dev1")
                        .param("channel", "NOT_A_CHANNEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void page_合法分页_返回IPage() throws Exception {
        when(service.pageDevices(any())).thenReturn(new Page<PushDeviceVo>(1, 20));
        mvc.perform(get("/api/v1/push/devices").param("current", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(1));
    }
}
