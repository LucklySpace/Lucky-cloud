package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.ShortLinkVo;
import com.xy.lucky.platform.service.ShortLinkService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ShortLinkController} HTTP 契约测试（WebFlux）。
 */
class ShortLinkControllerTest {

    private ShortLinkService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(ShortLinkService.class);
        client = WebTestClient.bindToController(new ShortLinkController(service)).build();
    }

    @Test
    void createShortLink_合法请求_返回短码() {
        when(service.createShortLink(any())).thenReturn(
                ShortLinkVo.builder().shortCode("a1B2c3").shortUrl("https://s.example.com/r/a1B2c3").build());

        client.post().uri("/api/v1/short/link/create")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"originalUrl\":\"https://example.com/docs/123\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.shortCode").isEqualTo("a1B2c3");
    }

    @Test
    void createShortLink_缺originalUrl_校验失败返回400() {
        client.post().uri("/api/v1/short/link/create")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void info_查询短链信息() {
        when(service.info("a1B2c3")).thenReturn(
                ShortLinkVo.builder().shortCode("a1B2c3").originalUrl("https://example.com").visitCount(10).build());

        client.get().uri("/api/v1/short/link/info/a1B2c3").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.originalUrl").isEqualTo("https://example.com")
                .jsonPath("$.visitCount").isEqualTo(10);
    }

    @Test
    void disable_禁用短链_返回OK() {
        client.post().uri("/api/v1/short/link/disable/a1B2c3").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("OK");
        verify(service).disable("a1B2c3");
    }
}
