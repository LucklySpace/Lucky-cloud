package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.risk.AppealSubmitRequest;
import com.xy.lucky.business.api.dto.risk.ReportSubmitRequest;
import com.xy.lucky.business.service.RiskReportService;
import com.xy.lucky.business.web.CurrentUserId;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.Executor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 举报/申诉/我的处罚入口 {@link RiskReportController}（WebFlux 响应式）。
 *
 * <p>通过 WebTestClient 绑定真实控制器，验证真实 URL 路由、@Valid 请求体校验与 Mono 响应序列化。
 * {@code @CurrentUserId} 以固定解析器 mock（返回 1001L）注册，聚焦控制器契约层；
 * JWT 解析逻辑由 {@code CurrentUserIdArgumentResolverTest} 单独覆盖。
 */
class RiskReportControllerTest {

    private RiskReportService reportService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        reportService = mock(RiskReportService.class);
        Executor direct = Runnable::run;
        RiskReportController controller = new RiskReportController(reportService, direct);
        HandlerMethodArgumentResolver fixedUserIdResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(CurrentUserId.class);
            }

            @Override
            public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                                ServerWebExchange exchange) {
                return Mono.just(1001L);
            }
        };
        client = WebTestClient.bindToController(controller)
                .argumentResolvers(configurer -> configurer.addCustomResolver(fixedUserIdResolver))
                .build();
    }

    @Test
    void submitShouldDelegateWithResolvedUserIdAndReturnReceipt() {
        when(reportService.submit(eq(1001L), any(ReportSubmitRequest.class)))
                .thenReturn(new RiskReportReceipt(10L, 5L, "PENDING"));

        client.post().uri("/api/v1/risk/reports")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "requestId": "req-001",
                          "targetType": "USER",
                          "targetId": "2001",
                          "reason": "FRAUD",
                          "description": "涉嫌诈骗"
                        }
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reportId").isEqualTo(10)
                .jsonPath("$.caseId").isEqualTo(5)
                .jsonPath("$.status").isEqualTo("PENDING");

        verify(reportService).submit(eq(1001L), any(ReportSubmitRequest.class));
    }

    @Test
    void submitShouldRejectBlankRequestId() {
        client.post().uri("/api/v1/risk/reports")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "requestId": "",
                          "targetType": "USER",
                          "targetId": "2001",
                          "reason": "SPAM"
                        }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void submitShouldRejectNullTargetType() {
        client.post().uri("/api/v1/risk/reports")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "requestId": "req-002",
                          "targetType": null,
                          "targetId": "2001",
                          "reason": "SPAM"
                        }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void appealShouldDelegateAndReturnReceipt() {
        when(reportService.appeal(eq(1001L), any(AppealSubmitRequest.class)))
                .thenReturn(new RiskAppealReceipt(7L, "PENDING"));

        client.post().uri("/api/v1/risk/appeals")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "requestId": "app-001", "punishmentId": 99, "reason": "处罚有误，申请复核" }
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.appealId").isEqualTo(7)
                .jsonPath("$.status").isEqualTo("PENDING");

        verify(reportService).appeal(eq(1001L), any(AppealSubmitRequest.class));
    }

    @Test
    void myPunishmentsShouldReturnEmptyList() {
        when(reportService.myPunishments(1001L)).thenReturn(List.of());

        client.get().uri("/api/v1/risk/punishments/mine")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(0);

        verify(reportService).myPunishments(1001L);
    }
}
