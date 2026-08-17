package com.xy.lucky.logging.controller;

import com.xy.lucky.logging.service.LogAnalysisService;
import com.xy.lucky.logging.service.LogIngestService;
import com.xy.lucky.logging.service.LogQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.Mockito.mock;

/**
 * HTTP 接口功能测试：im-logging 日志采集入口 {@link LogController}（WebFlux / WebTestClient 范式）。
 *
 * <p>三个服务协作者（采集/查询/分析）全部 mock，聚焦路由、{@code @Valid} 请求体校验与响应契约。
 * 校验失败走 WebFlux 默认 400。
 */
class LogControllerTest {

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        LogIngestService ingestService = mock(LogIngestService.class);
        LogQueryService queryService = mock(LogQueryService.class);
        LogAnalysisService analysisService = mock(LogAnalysisService.class);
        client = WebTestClient.bindToController(
                new LogController(ingestService, queryService, analysisService)).build();
    }

    @Test
    void ingestShouldReturnLogId() {
        client.post().uri("/api/v1/logs")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"id":"log-123","level":"ERROR","module":"im-server","service":"auth-service","message":"boom"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .isEqualTo("log-123");
    }

    @Test
    void ingestShouldRejectMissingLevel() {
        client.post().uri("/api/v1/logs")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"id":"log-456","module":"im-server","service":"auth-service","message":"boom"}
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }
}
