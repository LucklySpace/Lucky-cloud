package com.xy.lucky.translation.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.translation.api.vo.TranslationVo;
import com.xy.lucky.translation.converter.TranslationConverter;
import com.xy.lucky.translation.service.TranslationFacadeService;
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
 * {@link TranslationController} HTTP 契约测试（Boot 4 / servlet MockMvc 范式）。
 *
 * <p>happy path 断言 Result.success 的 {@code code=200} + 关键 data 字段；
 * {@code @Valid} 校验失败走裸 HTTP 400（不注册 @ControllerAdvice）。</p>
 */
class TranslationControllerTest {

    private TranslationFacadeService facade;
    private TranslationConverter converter;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        facade = mock(TranslationFacadeService.class);
        converter = mock(TranslationConverter.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new TranslationController(facade, converter))
                .setValidator(validator)
                .build();
    }

    @Test
    void translate_合法请求_返回翻译结果() throws Exception {
        TranslationResult result = new TranslationResult();
        result.setTranslatedText("你好");
        result.setTargetLang("zh-CN");
        when(converter.toCommand(any())).thenReturn(mock(TranslationCommand.class));
        when(facade.translate(any())).thenReturn(result);

        mvc.perform(post("/api/v1/translations/translate")
                        .contentType("application/json")
                        .content("{\"text\":\"hello\",\"targetLang\":\"zh-CN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.translatedText").value("你好"));
    }

    @Test
    void translate_缺text和targetLang_校验失败返回400() throws Exception {
        mvc.perform(post("/api/v1/translations/translate")
                        .contentType("application/json")
                        .content("{\"messageId\":\"m1\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delete_按id删除_返回成功() throws Exception {
        mvc.perform(delete("/api/v1/translations/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(facade).delete(1L);
    }

    @Test
    void deleteBatch_批量删除_返回成功() throws Exception {
        mvc.perform(delete("/api/v1/translations/batch")
                        .contentType("application/json")
                        .content("[1,2,3]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(facade).deleteBatch(any());
    }

    @Test
    void page_分页查询_返回IPage() throws Exception {
        when(facade.page(any())).thenReturn(new Page<TranslationVo>(1, 20));
        mvc.perform(get("/api/v1/translations").param("current", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(1));
    }
}
