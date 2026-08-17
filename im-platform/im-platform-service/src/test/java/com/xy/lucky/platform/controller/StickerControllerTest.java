package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.StickerPackVo;
import com.xy.lucky.platform.domain.vo.StickerRespVo;
import com.xy.lucky.platform.service.StickerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link StickerController} HTTP 契约测试（WebFlux）。
 */
class StickerControllerTest {

    private StickerService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(StickerService.class);
        client = WebTestClient.bindToController(new StickerController(service)).build();
    }

    @Test
    void getPackId_返回表情包详情() {
        StickerRespVo vo = new StickerRespVo();
        vo.setPackId("p1");
        vo.setName("默认");
        when(service.getPackId("p1")).thenReturn(vo);

        client.get().uri("/api/v1/sticker/pack/p1").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.packId").isEqualTo("p1")
                .jsonPath("$.name").isEqualTo("默认");
    }

    @Test
    void upsertPack_合法请求_创建表情包() {
        StickerPackVo pack = new StickerPackVo();
        pack.setCode("c1");
        pack.setName("默认");
        when(service.upsertPack(any())).thenReturn(pack);

        client.post().uri("/api/v1/sticker/pack")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"code\":\"c1\",\"name\":\"默认\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("默认");
    }

    @Test
    void upsertPack_缺name_校验失败返回400() {
        client.post().uri("/api/v1/sticker/pack")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"code\":\"c1\"}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void getPackCode_返回表情包编码() {
        when(service.getPackCode(0)).thenReturn("CODE123");

        client.get().uri("/api/v1/sticker/pack/code").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("CODE123");
    }

    @Test
    void deleteSticker_删除表情_返回OK() {
        client.delete().uri("/api/v1/sticker/item/e1?removeObject=true").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("OK");
    }
}
