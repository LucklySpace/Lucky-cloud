package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.group.GroupCreateDto;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.service.GroupService;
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
 * HTTP 接口功能测试：im-business 群聊接口 {@link GroupController}（WebFlux）。
 * 重点验证 {@code @CurrentUserId} 注入（操作者恒为可信本人，杜绝冒充群主/管理员提权）。
 */
class GroupControllerTest {

    private GroupService groupService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        groupService = mock(GroupService.class);
        Executor direct = Runnable::run;
        GroupController controller = new GroupController(groupService, direct);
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
    void createGroupShouldInjectResolvedUserIdAsOwner() {
        when(groupService.createGroup(any(GroupCreateDto.class))).thenReturn(mock(GroupTextResultVo.class));

        client.post().uri("/api/v1/group/create")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 9999, "memberIds": [2001, 2002], "groupName": "周末出游" }
                        """)
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<GroupCreateDto> captor = ArgumentCaptor.forClass(GroupCreateDto.class);
        verify(groupService).createGroup(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getUserId()).isEqualTo(1001L);
    }

    @Test
    void createGroupShouldRejectEmptyMembers() {
        client.post().uri("/api/v1/group/create")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 9999, "memberIds": [] }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }
}
