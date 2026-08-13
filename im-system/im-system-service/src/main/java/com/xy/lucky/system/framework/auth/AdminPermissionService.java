package com.xy.lucky.system.framework.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.rbac.domain.SysRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminPermissionService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final ObjectMapper objectMapper;

    public void require(Long userId, Integer tokenVersion, String permission) {
        if (!hasPermission(userId, tokenVersion, permission)) {
            throw new SecurityException("无权限: " + permission);
        }
    }

    public void requireAuthenticated(Long userId, Integer tokenVersion) {
        if (!isAuthenticated(userId, tokenVersion)) {
            throw new SecurityException("登录状态已失效");
        }
    }

    public boolean hasPermission(Long userId, Integer tokenVersion, String permission) {
        return isAuthenticated(userId, tokenVersion)
                && PermissionMatcher.hasPermission(loadPermissions(userId), permission);
    }

    private boolean isAuthenticated(Long userId, Integer tokenVersion) {
        if (userId == null) {
            return false;
        }
        SysUserPo user = userMapper.selectById(userId);
        if (user == null || Objects.equals(user.getDeleted(), 1) || !Objects.equals(user.getStatus(), 1)) {
            return false;
        }
        if (tokenVersion != null && user.getTokenVersion() != null && !Objects.equals(user.getTokenVersion(), tokenVersion)) {
            return false;
        }
        return true;
    }

    public Set<String> loadPermissions(Long userId) {
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRolePo>()
                        .eq(SysUserRolePo::getUserId, userId))
                .stream()
                .map(SysUserRolePo::getRoleId)
                .toList();
        if (roleIds.isEmpty()) {
            return Set.of();
        }
        Set<String> permissions = new LinkedHashSet<>();
        roleMapper.selectList(new LambdaQueryWrapper<SysRolePo>()
                        .in(SysRolePo::getId, roleIds)
                        .eq(SysRolePo::getDeleted, 0))
                .forEach(role -> permissions.addAll(parsePermissions(role.getPermissions())));
        return permissions;
    }

    private List<String> parsePermissions(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, STRING_LIST);
        } catch (Exception e) {
            throw new IllegalArgumentException("角色权限 JSON 格式错误", e);
        }
    }
}
