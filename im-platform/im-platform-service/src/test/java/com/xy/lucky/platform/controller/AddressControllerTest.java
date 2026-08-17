package com.xy.lucky.platform.controller;

import com.xy.lucky.platform.domain.vo.AreaVo;
import com.xy.lucky.platform.service.AddressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link AddressController} HTTP 契约测试（WebFlux）。
 *
 * <p>校验均为方法级 {@code @NotBlank}/{@code @Min}（依赖 {@code @Validated} AOP，standalone 绑定不触发），
 * 故本类聚焦 happy path；负向由控制器无请求体 {@code @Valid} 的模块以 404/业务码覆盖。</p>
 */
class AddressControllerTest {

    private AddressService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(AddressService.class);
        client = WebTestClient.bindToController(new AddressController(service)).build();
    }

    @Test
    void queryByIp_返回IP对应区域并回填ip() {
        when(service.getAreaByIp("8.8.8.8")).thenReturn(new AreaVo().setName("美国"));

        client.get().uri("/api/v1/address/ip/8.8.8.8").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.ip").isEqualTo("8.8.8.8")
                .jsonPath("$.name").isEqualTo("美国");
    }

    @Test
    void queryById_返回区域节点() {
        when(service.getAreaById(5)).thenReturn(new AreaVo().setCode(5).setName("上海"));

        client.get().uri("/api/v1/address/area/5").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("上海");
    }

    @Test
    void parse_按路径解析区域() {
        when(service.parseArea("上海")).thenReturn(new AreaVo().setName("上海"));

        client.get().uri("/api/v1/address/area/parse?path=上海").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("上海");
    }

    @Test
    void format_格式化区域路径() {
        when(service.formatArea(5)).thenReturn("上海");

        client.get().uri("/api/v1/address/area/format/5").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("上海");
    }
}
