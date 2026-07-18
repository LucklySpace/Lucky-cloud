package com.xy.lucky.system.framework.auth;

public final class AdminSecurityContext {

    private static final ThreadLocal<AdminPrincipal> PRINCIPAL = new ThreadLocal<>();

    private AdminSecurityContext() {
    }

    public static void set(AdminPrincipal principal) {
        PRINCIPAL.set(principal);
    }

    public static AdminPrincipal get() {
        return PRINCIPAL.get();
    }

    public static Long userId() {
        AdminPrincipal principal = get();
        return principal == null ? null : principal.userId();
    }

    public static void clear() {
        PRINCIPAL.remove();
    }

    public record AdminPrincipal(Long userId, Integer tokenVersion) {
    }
}
