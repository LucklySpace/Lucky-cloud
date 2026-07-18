package com.xy.lucky.system.framework.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class AdminPermissionInterceptor implements HandlerInterceptor {

    private final JwtAdminTokenService jwtAdminTokenService;
    private final AdminPermissionService permissionService;

    @Value("${lucky.im.system.security.allow-unsigned-user-header:false}")
    private boolean allowUnsignedUserHeader;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RequirePermission.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequirePermission.class);
        }
        AdminSecurityContext.AdminPrincipal principal = resolvePrincipal(request);
        AdminSecurityContext.set(principal);
        if (required != null) {
            permissionService.require(principal.userId(), principal.tokenVersion(), required.value());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AdminSecurityContext.clear();
    }

    private AdminSecurityContext.AdminPrincipal resolvePrincipal(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith("Bearer ")) {
            return jwtAdminTokenService.parse(authorization);
        }
        if (allowUnsignedUserHeader) {
            String userId = request.getHeader("X-User-Id");
            if (userId != null && !userId.isBlank()) {
                return new AdminSecurityContext.AdminPrincipal(Long.parseLong(userId), 0);
            }
        }
        throw new SecurityException("未认证");
    }
}
