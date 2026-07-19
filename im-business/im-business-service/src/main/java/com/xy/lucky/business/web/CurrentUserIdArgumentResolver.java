package com.xy.lucky.business.web;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 解析 {@link CurrentUserId} 参数：从可信头 {@code X-User-Id}（网关鉴权后写入）取当前用户 ID。
 *
 * <p>fail-closed：缺头（未经网关 / 直连）或非数值一律拒绝（{@code AUTH_AUTHENTICATION_FAILED}），
 * 绝不回退到请求体里的 userId——那正是 IDOR 根因。真实流量全经网关、必带该头。
 */
@Component
public class CurrentUserIdArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUserId.class)
                && Long.class.equals(parameter.getParameterType());
    }

    @Override
    public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                        ServerWebExchange exchange) {
        String raw = exchange.getRequest().getHeaders().getFirst(IMConstant.USER_ID_HEADER);
        if (!StringUtils.hasText(raw)) {
            return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED,
                    "缺少可信用户身份，请求须经网关鉴权"));
        }
        try {
            return Mono.just(Long.parseLong(raw.trim()));
        } catch (NumberFormatException e) {
            return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED, "可信用户身份非法"));
        }
    }
}
