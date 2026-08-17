package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.business.api.vo.sticker.UserStickerVo;
import com.xy.lucky.business.service.StickerService;
import com.xy.lucky.business.web.CurrentUserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 表情包使用端接口 {@link StickerController}（WebFlux）。
 * 验证路由 + {@code @CurrentUserId} 注入（收藏/我的收藏恒为本人，杜绝越权看他人收藏）。
 */
class StickerControllerTest {

    private StickerService stickerService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        stickerService = mock(StickerService.class);
        StickerController controller = new StickerController(stickerService);
        client = WebTestClient.bindToController(controller)
                .argumentResolvers(cfg -> cfg.addCustomResolver(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(CurrentUserId.class);
                    }

                    @Override
                    public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                                        ServerWebExchange exchange) {
                        return Mono.just(1001L);
                    }
                }))
                .build();
    }

    @Test
    void listPacksShouldReturnOk() {
        when(stickerService.listPacks()).thenReturn(List.of(mock(StickerPackVo.class)));

        client.get().uri("/api/v1/sticker/pack/list")
                .exchange()
                .expectStatus().isOk();

        verify(stickerService).listPacks();
    }

    @Test
    void listFavoritesShouldDelegateWithResolvedUserId() {
        when(stickerService.listFavorites(eq(1001L))).thenReturn(List.of(mock(UserStickerVo.class)));

        client.get().uri("/api/v1/sticker/favorite/list")
                .exchange()
                .expectStatus().isOk();

        verify(stickerService).listFavorites(eq(1001L));
    }

    /** 批量查表情：单次上限 200 个 id，超限直接 400，不打到服务层。 */
    @Test
    void listItemsBatchShouldRejectMoreThan200Ids() {
        String ids = String.join(",", java.util.Collections.nCopies(201, "\"s\""));
        client.post().uri("/api/v1/sticker/items/batch")
                .header("Content-Type", "application/json")
                .bodyValue("{\"ids\":[" + ids + "]}")
                .exchange()
                .expectStatus().isBadRequest();
        verify(stickerService, org.mockito.Mockito.never()).getStickers(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void listItemsBatchShouldAcceptUpTo200Ids() {
        when(stickerService.getStickers(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of());
        String ids = String.join(",", java.util.Collections.nCopies(200, "\"s\""));
        client.post().uri("/api/v1/sticker/items/batch")
                .header("Content-Type", "application/json")
                .bodyValue("{\"ids\":[" + ids + "]}")
                .exchange()
                .expectStatus().isOk();
    }
}
