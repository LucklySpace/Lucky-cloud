package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.relationship.FriendAddDto;
import com.xy.lucky.business.api.dto.relationship.FriendSearchDto;
import com.xy.lucky.business.api.vo.relationship.ContactsListVo;
import com.xy.lucky.business.api.vo.relationship.FriendSearchListVo;
import com.xy.lucky.business.service.RelationshipService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 用户关系接口 {@link RelationshipController}（WebFlux）。
 * 重点验证 {@code @CurrentUserId} 可信身份注入（申请人/操作者恒为本人，杜绝 IDOR）。
 */
class RelationshipControllerTest {

    private RelationshipService relationshipService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        relationshipService = mock(RelationshipService.class);
        RelationshipController controller = new RelationshipController(relationshipService, Runnable::run);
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
    void contactsShouldDelegateWithResolvedUserId() {
        when(relationshipService.contacts(eq(1001L), any())).thenReturn(mock(ContactsListVo.class));

        client.get().uri("/api/v1/relationship/contacts/list?userId=2001&sequence=5")
                .exchange()
                .expectStatus().isOk();

        // 恒查本人好友列表，忽略客户端自报 userId=2001
        verify(relationshipService).contacts(eq(1001L), any());
    }

    @Test
    void addFriendShouldInjectResolvedUserIdAsFromId() {
        when(relationshipService.addFriend(any(FriendAddDto.class))).thenReturn("req-123");

        client.post().uri("/api/v1/relationship/requestContact")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "fromId": 9999, "toId": 2001 }
                        """)
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<FriendAddDto> captor = ArgumentCaptor.forClass(FriendAddDto.class);
        verify(relationshipService).addFriend(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getFromId()).isEqualTo(1001L);
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getToId()).isEqualTo(2001L);
    }

    @Test
    void addFriendShouldRejectMissingTarget() {
        client.post().uri("/api/v1/relationship/requestContact")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "fromId": 9999 }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }

    /** 搜索用户须经可信身份解析（与其它接口一致），关键词照常透传给服务。 */
    @Test
    void searchShouldResolveCurrentUserAndDelegateKeyword() {
        when(relationshipService.getFriendInfoList(any(FriendSearchDto.class))).thenReturn(new FriendSearchListVo(java.util.List.of()));

        client.post().uri("/api/v1/relationship/search/getFriendInfoList")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "keyword": "ab" }
                        """)
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<FriendSearchDto> captor = ArgumentCaptor.forClass(FriendSearchDto.class);
        verify(relationshipService).getFriendInfoList(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getKeyword()).isEqualTo("ab");
    }

    /** 关键词最短 2 个字符：单字符会退化成近似全表 LIKE。 */
    @Test
    void searchShouldRejectSingleCharKeyword() {
        client.post().uri("/api/v1/relationship/search/getFriendInfoList")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "keyword": "a" }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }
}
