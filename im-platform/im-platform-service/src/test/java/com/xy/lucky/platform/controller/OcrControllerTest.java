package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.OcrResponseVo;
import com.xy.lucky.platform.service.OcrService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link OcrController} HTTP 契约测试（WebFlux）。
 */
class OcrControllerTest {

    private OcrService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(OcrService.class);
        client = WebTestClient.bindToController(new OcrController(service)).build();
    }

    private static OcrResponseVo okResponse() {
        OcrResponseVo resp = new OcrResponseVo();
        resp.setStatus("000");
        resp.setMsg("success");
        resp.setResults(List.of());
        return resp;
    }

    @Test
    void recognizeBase64_合法请求_返回识别结果() {
        when(service.recognizeBase64(anyList())).thenReturn(okResponse());

        client.post().uri("/api/v1/ocr/system")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"images\":[\"aGVsbG8=\"]}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("000");
    }

    @Test
    void recognizeBase64_空images_校验失败返回400() {
        client.post().uri("/api/v1/ocr/system")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"images\":[]}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void recognizeByUrls_合法请求_返回识别结果() {
        when(service.recognizeUrls(anyList())).thenReturn(okResponse());

        client.post().uri("/api/v1/ocr/url")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"urls\":[\"https://example.com/a.png\"]}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("000");
    }

    @Test
    void recognizeByUrls_空urls_校验失败返回400() {
        client.post().uri("/api/v1/ocr/url")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"urls\":[]}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void recognizeByUrl_GET单URL识别() {
        when(service.recognizeUrl("https://example.com/a.png")).thenReturn(okResponse());

        client.get().uri("/api/v1/ocr/url?url=https://example.com/a.png").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("000");
    }
}
