package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.user.UserCreateDto;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.business.service.UserService;
import com.xy.lucky.business.web.CurrentUserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.Executor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 用户接口 {@link UserController}（WebFlux）。
 * 重点验证：路由/绑定 + {@code @CurrentUserId} 可信身份注入（create/update/delete 只能操作自己，杜绝 IDOR）。
 */
class UserControllerTest {

    private UserService userService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        Executor direct = Runnable::run;
        UserController controller = new UserController(userService, direct);
        client = WebTestClient.bindToController(controller)
                .argumentResolvers(cfg -> cfg.addCustomResolver(fixedUserIdResolver()))
                .build();
    }

    private HandlerMethodArgumentResolver fixedUserIdResolver() {
        return new HandlerMethodArgumentResolver() {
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
    }

    @Test
    void listShouldDelegateAndReturnOk() {
        when(userService.list(any())).thenReturn(mock(com.xy.lucky.business.api.vo.user.UserProfileListVo.class));

        client.post().uri("/api/v1/user/list")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 1001 }
                        """)
                .exchange()
                .expectStatus().isOk();

        verify(userService).list(any());
    }

    @Test
    void createShouldInjectResolvedUserIdIntoTarget() {
        when(userService.create(any(UserCreateDto.class))).thenReturn(mock(UserProfileVo.class));

        client.post().uri("/api/v1/user/create")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 9999, "name": "Dennis", "gender": 1 }
                        """)
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<UserCreateDto> captor = ArgumentCaptor.forClass(UserCreateDto.class);
        verify(userService).create(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getUserId()).isEqualTo(1001L);
    }

    @Test
    void deleteShouldDelegateWithResolvedUserId() {
        when(userService.delete(1001L)).thenReturn(true);

        client.delete().uri("/api/v1/user/delete")
                .exchange()
                .expectStatus().isOk();

        verify(userService).delete(1001L);
    }
}
