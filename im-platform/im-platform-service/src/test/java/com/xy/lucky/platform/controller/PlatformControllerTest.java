package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.ReleaseVo;
import com.xy.lucky.platform.service.PlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link PlatformController} HTTP 契约测试（WebFlux）。
 */
class PlatformControllerTest {

    private PlatformService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(PlatformService.class);
        client = WebTestClient.bindToController(new PlatformController(service)).build();
    }

    @Test
    void publishRelease_合法请求_发布版本() {
        ReleaseVo vo = new ReleaseVo();
        vo.setAppId("my-app");
        vo.setVersion("1.0.0");
        vo.setReleaseId("r1");
        when(service.publishRelease(any())).thenReturn(vo);

        client.post().uri("/api/v1/platform/release")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"appId\":\"my-app\",\"version\":\"1.0.0\",\"notes\":\"修复bug\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.version").isEqualTo("1.0.0")
                .jsonPath("$.releaseId").isEqualTo("r1");
    }

    @Test
    void publishRelease_缺version_校验失败返回400() {
        client.post().uri("/api/v1/platform/release")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"appId\":\"my-app\"}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void publishAssets_缺multipart文件_返回400() {
        client.post().uri("/api/v1/platform/assets")
                .exchange()
                .expectStatus().isBadRequest();
    }
}
