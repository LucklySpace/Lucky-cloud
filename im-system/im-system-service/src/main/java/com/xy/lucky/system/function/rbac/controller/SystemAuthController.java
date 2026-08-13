package com.xy.lucky.system.function.rbac.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.system.framework.auth.AdminPasswordHashService;
import com.xy.lucky.system.framework.auth.AdminPermissionService;
import com.xy.lucky.system.framework.auth.AdminLoginRateLimiter;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.framework.auth.JwtAdminTokenService;
import com.xy.lucky.system.function.rbac.domain.SysRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.domain.SysUserRolePo;
import com.xy.lucky.system.function.rbac.dto.ChangePasswordRequest;
import com.xy.lucky.system.function.rbac.dto.LoginRequest;
import com.xy.lucky.system.function.rbac.dto.LoginResponse;
import com.xy.lucky.system.function.rbac.dto.LoginDeviceSnapshot;
import com.xy.lucky.system.function.rbac.dto.MeResponse;
import com.xy.lucky.system.function.rbac.dto.PermissionCatalogEntry;
import com.xy.lucky.system.function.rbac.mapper.SysRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserRoleMapper;
import com.xy.lucky.system.function.rbac.service.AuthLoginDeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/auth/api/v1/auth", "/system/auth/api/v1/auth"})
@Tag(name = "SystemAuth", description = "系统后台登录与会话")
public class SystemAuthController {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final AdminPermissionService permissionService;
    private final JwtAdminTokenService tokenService;
    private final AdminPasswordHashService passwordHashService;
    private final AuthLoginDeviceService loginDeviceService;
    private final AdminLoginRateLimiter loginRateLimiter;

    @PostMapping("/login")
    @Operation(summary = "系统后台登录")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        log.info("系统后台登录: event=system.auth action=login status=received");
        loginRateLimiter.check(request.email(), servletRequest.getRemoteAddr());
        SysUserPo user = userMapper.selectOne(new LambdaQueryWrapper<SysUserPo>()
                .eq(SysUserPo::getDeleted, 0)
                .and(q -> q.eq(SysUserPo::getEmail, request.email()).or().eq(SysUserPo::getUsername, request.email()))
                .last("limit 1"));
        if (user == null || !Objects.equals(user.getStatus(), 1)
                || !passwordHashService.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(request.email(), servletRequest.getRemoteAddr());
            throw new SecurityException("账号或密码错误");
        }
        if (passwordHashService.isLegacy(user.getPasswordHash())) {
            user.setPasswordHash(passwordHashService.encode(request.password()));
            user.setUpdatedAt(OffsetDateTime.now());
            userMapper.updateById(user);
        }
        List<String> permissions = permissionService.loadPermissions(user.getId()).stream().toList();
        List<String> roles = rolesByUser(user.getId()).stream().map(SysRolePo::getCode).toList();
        loginDeviceService.recordSuccess(buildLoginDeviceSnapshot(user.getId(), servletRequest));
        return new LoginResponse(tokenService.issue(user.getId(), user.getTokenVersion()), user.getId(), permissions, roles);
    }

    @GetMapping("/me")
    @Operation(summary = "当前登录用户")
    public MeResponse me(HttpServletRequest request) {
        log.debug("查询当前登录用户: event=system.auth action=me status=received");
        Long userId = currentUserId(request);
        SysUserPo user = userMapper.selectById(userId);
        if (user == null || Objects.equals(user.getDeleted(), 1)) {
            throw new SecurityException("用户不存在");
        }
        List<String> permissions = permissionService.loadPermissions(userId).stream().toList();
        List<String> roles = rolesByUser(userId).stream().map(SysRolePo::getCode).toList();
        return new MeResponse(user.getId(), user.getEmail(), user.getNickname(), user.getStatus(), roles, permissions);
    }

    @GetMapping("/permissions/catalog")
    @Operation(summary = "权限点目录")
    public List<PermissionCatalogEntry> permissionCatalog() {
        log.debug("查询权限点目录: event=system.auth action=permission-catalog status=received");
        return List.of(
                new PermissionCatalogEntry("im:user", "IM 用户管理"),
                new PermissionCatalogEntry("im:relationship", "关系链管理"),
                new PermissionCatalogEntry("im:group", "群管理"),
                new PermissionCatalogEntry("im:message", "消息审计"),
                new PermissionCatalogEntry("im:notice", "通知公告"),
                new PermissionCatalogEntry("im:sticker", "表情管理"),
                new PermissionCatalogEntry("im:user-sticker", "用户表情管理"),
                new PermissionCatalogEntry("im:sensitive", "敏感词管理"),
                new PermissionCatalogEntry("im:review", "内容审核"),
                new PermissionCatalogEntry("im:security", "安全风控"),
                new PermissionCatalogEntry("im:risk", "风控规则"),
                new PermissionCatalogEntry("im:monitor", "服务监控"),
                new PermissionCatalogEntry("im:call", "通话管理"),
                new PermissionCatalogEntry("im:livekit", "LiveKit 房间"),
                new PermissionCatalogEntry("im:oss", "OSS 管理"),
                new PermissionCatalogEntry("im:leaf", "Leaf 发号管理"),
                new PermissionCatalogEntry("im:analytics", "数据分析"),
                new PermissionCatalogEntry("im:release", "应用发布"),
                new PermissionCatalogEntry("im:i18n", "国际化配置"),
                new PermissionCatalogEntry("im:push", "离线推送管理"),
                new PermissionCatalogEntry("system:user", "系统用户"),
                new PermissionCatalogEntry("system:role", "系统角色"),
                new PermissionCatalogEntry("system:menu", "系统菜单"),
                new PermissionCatalogEntry("system:organization", "组织架构"),
                new PermissionCatalogEntry("system:dictionary", "数据字典"),
                new PermissionCatalogEntry("system:config", "系统参数"),
                new PermissionCatalogEntry("system:audit", "审计日志")
        );
    }

    @PostMapping("/change-password")
    @Operation(summary = "修改当前用户密码")
    @Transactional(transactionManager = "systemTransactionManager")
    public Boolean changePassword(@Valid @RequestBody ChangePasswordRequest body, HttpServletRequest request) {
        log.info("修改当前用户密码: event=system.auth action=change-password status=received");
        if (!Objects.equals(body.newPassword(), body.confirmPassword())) {
            throw new IllegalArgumentException("两次输入的密码不一致");
        }
        SysUserPo user = userMapper.selectById(currentUserId(request));
        if (user == null || !passwordHashService.matches(body.oldPassword(), user.getPasswordHash())) {
            throw new SecurityException("旧密码错误");
        }
        user.setPasswordHash(passwordHashService.encode(body.newPassword()));
        user.setTokenVersion(user.getTokenVersion() == null ? 1 : user.getTokenVersion() + 1);
        user.setUpdatedAt(OffsetDateTime.now());
        userMapper.updateById(user);
        return true;
    }

    private Long currentUserId(HttpServletRequest request) {
        AdminSecurityContext.AdminPrincipal principal = AdminSecurityContext.get();
        if (principal != null && principal.userId() != null) {
            return principal.userId();
        }
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authorization)) {
            return tokenService.parse(authorization).userId();
        }
        throw new SecurityException("未认证");
    }

    private List<SysRolePo> rolesByUser(Long userId) {
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRolePo>()
                        .eq(SysUserRolePo::getUserId, userId))
                .stream()
                .map(SysUserRolePo::getRoleId)
                .toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectList(new LambdaQueryWrapper<SysRolePo>()
                .in(SysRolePo::getId, roleIds)
                .eq(SysRolePo::getDeleted, 0));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private LoginDeviceSnapshot buildLoginDeviceSnapshot(Long userId, HttpServletRequest request) {
        String clientIp = limit(resolveClientIp(request), 64);
        String userAgent = limit(request.getHeader(HttpHeaders.USER_AGENT), 500);
        String deviceKey = firstNonBlank(
                request.getHeader("X-Device-Id"),
                request.getHeader("X-Client-Id"),
                userAgent
        );
        String fingerprint = sha256Hex(userId + "|" + String.valueOf(deviceKey));
        return new LoginDeviceSnapshot(
                userId,
                clientIp,
                userAgent,
                limit(deviceKey, 128),
                fingerprint,
                detectDeviceType(userAgent),
                detectOs(userAgent),
                detectBrowser(userAgent),
                OffsetDateTime.now()
        );
    }

    private String detectDeviceType(String userAgent) {
        String ua = String.valueOf(userAgent).toLowerCase();
        if (ua.contains("mobile") || ua.contains("iphone") || ua.contains("android")) {
            return "mobile";
        }
        if (ua.contains("ipad") || ua.contains("tablet")) {
            return "tablet";
        }
        return "desktop";
    }

    private String detectOs(String userAgent) {
        String ua = String.valueOf(userAgent).toLowerCase();
        if (ua.contains("windows")) return "Windows";
        if (ua.contains("mac os") || ua.contains("macintosh")) return "macOS";
        if (ua.contains("android")) return "Android";
        if (ua.contains("iphone") || ua.contains("ipad")) return "iOS";
        if (ua.contains("linux")) return "Linux";
        return "Unknown";
    }

    private String detectBrowser(String userAgent) {
        String ua = String.valueOf(userAgent).toLowerCase();
        if (ua.contains("edg/")) return "Edge";
        if (ua.contains("chrome/") || ua.contains("crios/")) return "Chrome";
        if (ua.contains("safari/") && !ua.contains("chrome/")) return "Safari";
        if (ua.contains("firefox/")) return "Firefox";
        return "Unknown";
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return "unknown";
    }

    private String limit(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

}
