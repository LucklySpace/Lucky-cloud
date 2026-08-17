package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.service.ShortLinkService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link RedirectController} HTTP 契约测试（WebFlux）。
 *
 * <p>短链重定向关键行为：命中 302 + Location，未命中 404。</p>
 */
class RedirectControllerTest {

    private ShortLinkService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(ShortLinkService.class);
        client = WebTestClient.bindToController(new RedirectController(service)).build();
    }

    @Test
    void redirect_短码命中_返回302并带Location() {
        when(service.redirect("abc")).thenReturn(
                ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, "https://example.com/target").build());

        client.get().uri("/r/abc").exchange()
                .expectStatus().isFound()
                .expectHeader().valueEquals(HttpHeaders.LOCATION, "https://example.com/target");
    }

    @Test
    void redirect_短码不存在_返回404() {
        when(service.redirect("nope")).thenReturn(ResponseEntity.notFound().build());

        client.get().uri("/r/nope").exchange()
                .expectStatus().isNotFound();
    }
}
