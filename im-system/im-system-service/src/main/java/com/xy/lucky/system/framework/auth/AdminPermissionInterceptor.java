package com.xy.lucky.system.framework.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.xy.lucky.system.function.audit.dto.AdminAuditRecord;
import com.xy.lucky.system.function.audit.service.SystemAuditLogService;
import io.swagger.v3.oas.annotations.Operation;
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
    private static final String START_NANOS = AdminPermissionInterceptor.class.getName() + ".startNanos";
    private static final String AUDIT_PERMISSION = AdminPermissionInterceptor.class.getName() + ".permission";
    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final JwtAdminTokenService jwtAdminTokenService;
    private final AdminPermissionService permissionService;
    private final SystemAuditLogService auditLogService;

    @Value("${lucky.im.system.security.allow-unsigned-user-header:false}")
    private boolean allowUnsignedUserHeader;

    @Value("${lucky.im.system.audit.log-read:false}")
    private boolean logRead;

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
        permissionService.requireAuthenticated(principal.userId(), principal.tokenVersion());
        AdminSecurityContext.set(principal);
        request.setAttribute(START_NANOS, System.nanoTime());
        if (required != null) {
            request.setAttribute(AUDIT_PERMISSION, required.value());
            permissionService.require(principal.userId(), principal.tokenVersion(), required.value());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        try {
            if (handler instanceof HandlerMethod method && shouldAudit(request)) {
                writeAudit(request, response, method, ex);
            }
        } finally {
            AdminSecurityContext.clear();
        }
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

    private boolean shouldAudit(HttpServletRequest request) {
        String method = request.getMethod();
        if (HttpMethod.OPTIONS.matches(method)) {
            return false;
        }
        if (!logRead && (HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method))) {
            return false;
        }
        String uri = request.getRequestURI();
        return uri == null || !uri.contains("/system/audit-logs");
    }

    private void writeAudit(HttpServletRequest request, HttpServletResponse response, HandlerMethod method, Exception ex) {
        AdminSecurityContext.AdminPrincipal principal = AdminSecurityContext.get();
        Long adminUserId = principal == null ? null : principal.userId();
        Object startValue = request.getAttribute(START_NANOS);
        long costMs = startValue instanceof Long started ? (System.nanoTime() - started) / 1_000_000 : 0L;
        String permission = String.valueOf(request.getAttribute(AUDIT_PERMISSION));
        if ("null".equals(permission)) {
            permission = null;
        }
        Operation operation = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), Operation.class);
        String actionType = operation != null && !operation.summary().isBlank()
                ? operation.summary()
                : method.getMethod().getName();
        String actionModule = permission == null ? method.getBeanType().getSimpleName() : permission.split(":")[0];

        auditLogService.record(new AdminAuditRecord(
                adminUserId,
                actionModule,
                actionType,
                permission,
                request.getMethod(),
                request.getRequestURI(),
                clientIp(request),
                request.getHeader(HttpHeaders.USER_AGENT),
                response.getStatus(),
                costMs,
                ex == null ? null : ex.getMessage(),
                firstNonBlank(request.getHeader(TRACE_ID_HEADER), request.getHeader(REQUEST_ID_HEADER))
        ));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        return realIp != null && !realIp.isBlank() ? realIp.trim() : request.getRemoteAddr();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }
}
