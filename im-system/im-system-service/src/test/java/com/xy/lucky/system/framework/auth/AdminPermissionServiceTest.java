package com.xy.lucky.system.framework.auth;

import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminPermissionServiceTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final AdminPermissionService permissionService = new AdminPermissionService(
            userMapper,
            mock(SysUserRoleMapper.class),
            mock(SysRoleMapper.class),
            mock(ObjectMapper.class)
    );

    @Test
    void acceptsEnabledUserWithMatchingTokenVersion() {
        when(userMapper.selectById(1L)).thenReturn(user(1, 0, 1));

        assertThatCode(() -> permissionService.requireAuthenticated(1L, 1))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsRevokedAdminToken() {
        when(userMapper.selectById(1L)).thenReturn(user(2, 0, 1));

        assertThatThrownBy(() -> permissionService.requireAuthenticated(1L, 1))
                .isInstanceOf(SecurityException.class)
                .hasMessage("登录状态已失效");
    }

    private SysUserPo user(int tokenVersion, int deleted, int status) {
        SysUserPo user = new SysUserPo();
        user.setId(1L);
        user.setTokenVersion(tokenVersion);
        user.setDeleted(deleted);
        user.setStatus(status);
        return user;
    }
}
