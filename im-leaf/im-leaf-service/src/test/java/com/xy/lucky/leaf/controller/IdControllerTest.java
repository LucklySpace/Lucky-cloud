package com.xy.lucky.leaf.controller;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.service.IdService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-leaf ID 生成入口 {@link IdController}（servlet，Mono 响应式返回类型）。
 * Mono 返回类型经 {@code ReactiveTypeHandler} 转为异步分派，故用 {@code asyncDispatch} 取最终响应。
 * 注：{@code count} 的 {@code @Min(1)/@Max(1000)} 属方法级校验，需完整 Spring 上下文的方法校验后置处理器，
 * standalone 不启用，此处只覆盖必填参数缺失的 400。
 */
class IdControllerTest {

    private IdService idService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        idService = mock(IdService.class);
        IdController controller = new IdController();
        ReflectionTestUtils.setField(controller, "idService", idService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void generateIdShouldReturnMetaId() throws Exception {
        when(idService.generateIdAsync(eq("snowflake"), eq("order")))
                .thenReturn(Mono.just(IMetaId.builder().stringId("12345").longId(12345L).build()));

        MvcResult result = mvc.perform(get("/api/v1/generator/id")
                        .param("type", "snowflake")
                        .param("key", "order"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stringId").value("12345"))
                .andExpect(jsonPath("$.longId").value(12345));

        verify(idService).generateIdAsync("snowflake", "order");
    }

    @Test
    void generateBatchIdsShouldReturnList() throws Exception {
        when(idService.generateIdsAsync(eq("snowflake"), eq("order"), eq(2)))
                .thenReturn(Mono.just(List.of(
                        IMetaId.builder().stringId("1").build(),
                        IMetaId.builder().stringId("2").build())));

        MvcResult result = mvc.perform(get("/api/v1/generator/ids")
                        .param("type", "snowflake")
                        .param("key", "order")
                        .param("count", "2"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].stringId").value("1"))
                .andExpect(jsonPath("$[1].stringId").value("2"));

        verify(idService).generateIdsAsync("snowflake", "order", 2);
    }

    @Test
    void generateIdShouldRejectMissingTypeParam() throws Exception {
        mvc.perform(get("/api/v1/generator/id").param("key", "order"))
                .andExpect(status().isBadRequest());
    }
}
