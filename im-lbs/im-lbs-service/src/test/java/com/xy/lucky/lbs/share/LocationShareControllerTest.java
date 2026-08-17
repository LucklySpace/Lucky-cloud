package com.xy.lucky.lbs.share;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-lbs 实时位置共享入口 {@link LocationShareController}（servlet / MockMvc 范式）。
 *
 * <p>身份取 {@link MDC} 中网关注入的 {@code userId}；服务层 mock。使用真实
 * {@link LocalValidatorFactoryBean} 触发 {@code @Valid} 校验（sessionId @NotBlank、lat/lng @DecimalMin/Max）。
 */
class LocationShareControllerTest {

    private LocationShareService locationShareService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        locationShareService = mock(LocationShareService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new LocationShareController(locationShareService))
                .setValidator(validator)
                .build();
        MDC.put("userId", "1001");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void updateShouldReturnRoomMembers() throws Exception {
        when(locationShareService.members("s1"))
                .thenReturn(List.of(new LocationShareService.MemberLocation("1001", 39.9, 116.4, 123L)));

        mvc.perform(post("/api/v1/lbs/share/update")
                        .contentType("application/json")
                        .content("{\"sessionId\":\"s1\",\"lat\":39.9,\"lng\":116.4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("1001"));
    }

    @Test
    void updateShouldRejectBlankSessionId() throws Exception {
        mvc.perform(post("/api/v1/lbs/share/update")
                        .contentType("application/json")
                        .content("{\"sessionId\":\"\",\"lat\":39.9,\"lng\":116.4}"))
                .andExpect(status().isBadRequest());
    }
}
