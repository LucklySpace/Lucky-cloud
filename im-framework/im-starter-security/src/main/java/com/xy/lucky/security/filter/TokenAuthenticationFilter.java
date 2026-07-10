package com.xy.lucky.security.filter;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.SecurityAuthProperties;
import com.xy.lucky.security.exception.AuthenticationFailException;
import com.xy.lucky.security.policy.AccessTokenPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

@Slf4j
@Component
@RequiredArgsConstructor
public final class TokenAuthenticationFilter extends OncePerRequestFilter {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final SecurityAuthProperties securityAuthProperties;
    /** 可选；im-auth 等认证中心注册后对齐黑名单 / 令牌版本等业务校验 */
    private final ObjectProvider<AccessTokenPolicy> accessTokenPolicy;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String uri = request.getRequestURI();

        if (isIgnoredUrl(uri)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = resolveToken(request);

        if (!StringUtils.hasText(token)) {
            log.debug("Request [{}] missing token", uri);
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_NULL);
        }

        try {
            if (!JwtUtil.validate(token)) {
                log.debug("Invalid token for request [{}]", uri);
                throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
            }

            AccessTokenPolicy policy = accessTokenPolicy.getIfAvailable();
            if (policy != null && !policy.verify(token)) {
                log.debug("Access token failed policy check for [{}]", uri);
                throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
            }

            String username = JwtUtil.getUsername(token);

            if (!StringUtils.hasText(username)) {
                log.debug("Token contains no username for request [{}]", uri);
                throw new AuthenticationFailException(ResultCode.AUTH_AUTHENTICATION_FAILED);
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(username, null, Collections.emptyList());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);

            filterChain.doFilter(request, response);
        } catch (AuthenticationFailException ex) {
            SecurityContextHolder.clearContext();
            throw ex;
        } catch (Exception ex) {
            SecurityContextHolder.clearContext();
            log.error("Unexpected error while authenticating request [{}]: {}", uri, ex.getMessage(), ex);
            throw new AuthenticationFailException(ResultCode.AUTH_AUTHENTICATION_FAILED);
        }
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(IMConstant.AUTH_TOKEN_HEADER);
        if (StringUtils.hasText(header)) {
            return stripBearer(header);
        }
        String param = request.getParameter(IMConstant.ACCESS_TOKEN_PARAM);
        return StringUtils.hasText(param) ? stripBearer(param) : null;
    }

    private String stripBearer(String token) {
        if (token == null) {
            return null;
        }
        String prefix = securityAuthProperties.getHeader();
        return token.startsWith(prefix) ? token.substring(prefix.length()).trim() : token.trim();
    }

    private boolean isIgnoredUrl(String requestUri) {
        if (!StringUtils.hasText(requestUri) || securityAuthProperties == null) {
            return false;
        }

        String[] ignoreUrls = securityAuthProperties.getIgnore();
        if (ignoreUrls == null || ignoreUrls.length == 0) {
            return false;
        }

        return Arrays.stream(ignoreUrls)
                .filter(StringUtils::hasText)
                .anyMatch(pattern -> PATH_MATCHER.match(pattern.trim(), requestUri));
    }
}

