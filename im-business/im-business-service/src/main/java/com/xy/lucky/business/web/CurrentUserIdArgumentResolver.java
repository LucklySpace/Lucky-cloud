package com.xy.lucky.business.web;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.utils.JwtUtil;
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
 * 解析 {@link CurrentUserId} 参数：从已验证的 Bearer access token 取当前用户 ID。
 *
 * <p>网关注入的 {@code X-User-Id} 只能作为一致性校验，不能作为信任边界；否则直连业务服务时
 * 攻击者可以伪造该头。绝不回退到请求体里的 userId——那正是 IDOR 根因。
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
        String authorization = exchange.getRequest().getHeaders().getFirst(IMConstant.AUTH_TOKEN_HEADER);
        if (!StringUtils.startsWithIgnoreCase(authorization, IMConstant.BEARER_PREFIX)) {
            return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED,
                    "缺少有效访问令牌"));
        }
        String token = authorization.substring(IMConstant.BEARER_PREFIX.length()).trim();
        if (!JwtUtil.validateAccessToken(token)) {
            return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED, "访问令牌无效或已过期"));
        }
        String tokenUserId = JwtUtil.getUsername(token);
        try {
            Long userId = Long.valueOf(tokenUserId);
            String forwardedUserId = exchange.getRequest().getHeaders().getFirst(IMConstant.USER_ID_HEADER);
            if (StringUtils.hasText(forwardedUserId) && !String.valueOf(userId).equals(forwardedUserId.trim())) {
                return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED, "用户身份校验失败"));
            }
            return Mono.just(userId);
        } catch (NumberFormatException e) {
            return Mono.error(new GlobalException(ResultCode.AUTH_AUTHENTICATION_FAILED, "访问令牌用户身份非法"));
        }
    }
}
