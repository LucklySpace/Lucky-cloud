package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.UpdaterResponseVo;
import com.xy.lucky.platform.service.UpdaterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link UpdateController} HTTP 契约测试（WebFlux）。
 */
class UpdateControllerTest {

    private UpdaterService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(UpdaterService.class);
        client = WebTestClient.bindToController(new UpdateController(service)).build();
    }

    @Test
    void latest_返回最新版本信息() {
        when(service.latest()).thenReturn(new UpdaterResponseVo("1.0.3", "修复 bug", "2025-07-17", java.util.Map.of()));

        client.get().uri("/api/v1/update/tauri/latest").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.version").isEqualTo("1.0.3");
    }

    @Test
    void downloadFile_文件存在_返回200() {
        when(service.downloadFile("app.dmg")).thenReturn(ResponseEntity.ok().build());

        client.get().uri("/api/v1/update/download/app.dmg").exchange()
                .expectStatus().isOk();
    }

    @Test
    void downloadFile_文件不存在_返回404() {
        when(service.downloadFile("missing.dmg")).thenReturn(ResponseEntity.notFound().build());

        client.get().uri("/api/v1/update/download/missing.dmg").exchange()
                .expectStatus().isNotFound();
    }
}
