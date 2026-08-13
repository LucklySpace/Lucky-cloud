package com.xy.lucky.system.function.organization.service;

import com.xy.lucky.system.function.organization.convert.SystemOrganizationConvert;
import com.xy.lucky.system.function.organization.domain.SysDepartmentPo;
import com.xy.lucky.system.function.organization.domain.SysPostPo;
import com.xy.lucky.system.function.organization.dto.OrganizationRequest;
import com.xy.lucky.system.function.organization.mapper.SysDepartmentMapper;
import com.xy.lucky.system.function.organization.mapper.SysPostMapper;
import com.xy.lucky.system.function.organization.mapper.SysUserPostMapper;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemOrganizationServiceTest {

    private SysDepartmentMapper departmentMapper;
    private SysPostMapper postMapper;
    private SysUserPostMapper userPostMapper;
    private SysUserMapper userMapper;
    private SystemOrganizationService service;

    @BeforeEach
    void setUp() {
        departmentMapper = mock(SysDepartmentMapper.class);
        postMapper = mock(SysPostMapper.class);
        userPostMapper = mock(SysUserPostMapper.class);
        userMapper = mock(SysUserMapper.class);
        service = new SystemOrganizationService(
                departmentMapper,
                postMapper,
                userPostMapper,
                userMapper,
                mock(SystemOrganizationConvert.class));
    }

    @Test
    void rejectsDepartmentUsingItselfAsParent() {
        SysDepartmentPo existing = department(10L, null, 1);
        when(departmentMapper.selectById(10L)).thenReturn(existing);
        when(departmentMapper.selectCount(any())).thenReturn(0L);

        OrganizationRequest.DepartmentSave request = new OrganizationRequest.DepartmentSave(
                10L, 10L, "TECH", "技术中心", null, null, null, 0, 1);

        assertThatThrownBy(() -> service.saveDepartment(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("自身");
        verify(departmentMapper, never()).updateById(any(SysDepartmentPo.class));
    }

    @Test
    void rejectsPostThatDoesNotBelongToAssignedDepartment() {
        SysUserPo user = new SysUserPo();
        user.setId(100L);
        user.setDeleted(0);
        when(userMapper.selectById(100L)).thenReturn(user);
        when(departmentMapper.selectById(10L)).thenReturn(department(10L, null, 1));

        SysPostPo post = new SysPostPo();
        post.setId(20L);
        post.setDepartmentId(11L);
        post.setStatus(1);
        post.setDeleted(0);
        when(postMapper.selectList(any())).thenReturn(List.of(post));

        assertThatThrownBy(() -> service.assignUser(100L, 10L, List.of(20L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不属于");
        verify(userMapper, never()).updateById(any(SysUserPo.class));
    }

    @Test
    void refusesToDeleteDepartmentWithChildren() {
        when(departmentMapper.selectById(10L)).thenReturn(department(10L, null, 1));
        when(departmentMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteDepartment(10L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("子部门");
        verify(departmentMapper, never()).updateById(any(SysDepartmentPo.class));
    }

    private SysDepartmentPo department(Long id, Long parentId, int status) {
        SysDepartmentPo department = new SysDepartmentPo();
        department.setId(id);
        department.setParentId(parentId);
        department.setStatus(status);
        department.setDeleted(0);
        return department;
    }
}
