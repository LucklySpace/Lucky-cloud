package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.LanguagePackVo;
import com.xy.lucky.platform.service.LanguageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link LanguageController} HTTP 契约测试（WebFlux）。
 *
 * <p>{@code LanguagePackVo} 无 bean 校验约束；负向用非法 JSON 触发解码 400。</p>
 */
class LanguageControllerTest {

    private LanguageService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(LanguageService.class);
        client = WebTestClient.bindToController(new LanguageController(service)).build();
    }

    @Test
    void upsert_合法请求_创建语言包() {
        when(service.upsert(any())).thenReturn(LanguagePackVo.builder().locale("zh-CN").name("简体中文").version("1.0.0").build());

        client.post().uri("/api/v1/lang/pack")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"locale\":\"zh-CN\",\"name\":\"简体中文\",\"version\":\"1.0.0\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.locale").isEqualTo("zh-CN");
    }

    @Test
    void upsert_非法JSON_返回400() {
        client.post().uri("/api/v1/lang/pack")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{not-valid-json")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void list_返回语言包列表() {
        when(service.listAll()).thenReturn(List.of(LanguagePackVo.builder().locale("zh-CN").build()));

        client.get().uri("/api/v1/lang/pack/list").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$[0].locale").isEqualTo("zh-CN");
    }

    @Test
    void download_按locale下载语言包() {
        when(service.download("zh-CN")).thenReturn(ResponseEntity.ok().build());

        client.get().uri("/api/v1/lang/pack/zh-CN/download").exchange()
                .expectStatus().isOk();
    }
}
