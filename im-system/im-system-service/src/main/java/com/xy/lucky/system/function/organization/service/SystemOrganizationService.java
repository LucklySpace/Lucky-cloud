package com.xy.lucky.system.function.organization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.function.organization.convert.SystemOrganizationConvert;
import com.xy.lucky.system.function.organization.domain.SysDepartmentPo;
import com.xy.lucky.system.function.organization.domain.SysPostPo;
import com.xy.lucky.system.function.organization.domain.SysUserPostPo;
import com.xy.lucky.system.function.organization.dto.OrganizationRequest;
import com.xy.lucky.system.function.organization.dto.OrganizationVo;
import com.xy.lucky.system.function.organization.mapper.SysDepartmentMapper;
import com.xy.lucky.system.function.organization.mapper.SysPostMapper;
import com.xy.lucky.system.function.organization.mapper.SysUserPostMapper;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SystemOrganizationService {

    private static final int ENABLED = 1;

    private final SysDepartmentMapper departmentMapper;
    private final SysPostMapper postMapper;
    private final SysUserPostMapper userPostMapper;
    private final SysUserMapper userMapper;
    private final SystemOrganizationConvert organizationConvert;

    public List<OrganizationVo.Department> departmentTree(String keyword, Integer status) {
        String normalizedKeyword = trim(keyword);
        List<SysDepartmentPo> departments = departmentMapper.selectList(
                new LambdaQueryWrapper<SysDepartmentPo>()
                        .eq(SysDepartmentPo::getDeleted, 0)
                        .eq(status != null, SysDepartmentPo::getStatus, status)
                        .and(StringUtils.hasText(normalizedKeyword), query -> query
                                .like(SysDepartmentPo::getCode, normalizedKeyword)
                                .or()
                                .like(SysDepartmentPo::getName, normalizedKeyword))
                        .orderByAsc(SysDepartmentPo::getSortOrder)
                        .orderByAsc(SysDepartmentPo::getId));
        return buildDepartmentTree(departments);
    }

    public List<OrganizationVo.Post> listPosts(String keyword, Long departmentId, Integer status) {
        String normalizedKeyword = trim(keyword);
        return postMapper.selectList(new LambdaQueryWrapper<SysPostPo>()
                        .eq(SysPostPo::getDeleted, 0)
                        .eq(departmentId != null, SysPostPo::getDepartmentId, departmentId)
                        .eq(status != null, SysPostPo::getStatus, status)
                        .and(StringUtils.hasText(normalizedKeyword), query -> query
                                .like(SysPostPo::getCode, normalizedKeyword)
                                .or()
                                .like(SysPostPo::getName, normalizedKeyword))
                        .orderByAsc(SysPostPo::getSortOrder)
                        .orderByAsc(SysPostPo::getId))
                .stream()
                .map(organizationConvert::toVo)
                .toList();
    }

    public OrganizationVo.UserAssignment getUserAssignment(Long userId) {
        SysUserPo user = requireUser(userId);
        List<Long> postIds = userPostMapper.selectList(new LambdaQueryWrapper<SysUserPostPo>()
                        .eq(SysUserPostPo::getUserId, userId)
                        .orderByAsc(SysUserPostPo::getPostId))
                .stream()
                .map(SysUserPostPo::getPostId)
                .toList();
        return new OrganizationVo.UserAssignment(user.getDepartmentId(), postIds);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public OrganizationVo.Department saveDepartment(OrganizationRequest.DepartmentSave request) {
        SysDepartmentPo department = request.id() == null
                ? new SysDepartmentPo()
                : requireDepartment(request.id(), false);
        validateDepartment(request);

        OffsetDateTime now = OffsetDateTime.now();
        department.setParentId(request.parentId());
        department.setCode(normalizeCode(request.code()));
        department.setName(trim(request.name()));
        department.setLeaderUserId(request.leaderUserId());
        department.setPhone(trim(request.phone()));
        department.setEmail(normalizeEmail(request.email()));
        department.setSortOrder(defaultValue(request.sortOrder(), 0));
        department.setStatus(defaultValue(request.status(), ENABLED));
        department.setUpdatedAt(now);
        department.setDeleted(0);
        if (department.getId() == null) {
            department.setCreatedAt(now);
            departmentMapper.insert(department);
        } else {
            departmentMapper.updateById(department);
        }
        return organizationConvert.toVo(department);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteDepartment(Long departmentId) {
        SysDepartmentPo department = requireDepartment(departmentId, false);
        if (departmentMapper.selectCount(new LambdaQueryWrapper<SysDepartmentPo>()
                .eq(SysDepartmentPo::getDeleted, 0)
                .eq(SysDepartmentPo::getParentId, departmentId)) > 0) {
            throw new IllegalArgumentException("请先删除或迁移子部门");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUserPo>()
                .eq(SysUserPo::getDeleted, 0)
                .eq(SysUserPo::getDepartmentId, departmentId)) > 0) {
            throw new IllegalArgumentException("部门下存在用户，不能删除");
        }
        if (postMapper.selectCount(new LambdaQueryWrapper<SysPostPo>()
                .eq(SysPostPo::getDeleted, 0)
                .eq(SysPostPo::getDepartmentId, departmentId)) > 0) {
            throw new IllegalArgumentException("部门下存在岗位，不能删除");
        }
        department.setDeleted(1);
        department.setUpdatedAt(OffsetDateTime.now());
        return departmentMapper.updateById(department) > 0;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public OrganizationVo.Post savePost(OrganizationRequest.PostSave request) {
        SysPostPo post = request.id() == null ? new SysPostPo() : requirePost(request.id(), false);
        String code = normalizeCode(request.code());
        validateUniquePostCode(request.id(), code);
        if (request.departmentId() != null) {
            requireDepartment(request.departmentId(), true);
        }

        OffsetDateTime now = OffsetDateTime.now();
        post.setDepartmentId(request.departmentId());
        post.setCode(code);
        post.setName(trim(request.name()));
        post.setDescription(trim(request.description()));
        post.setSortOrder(defaultValue(request.sortOrder(), 0));
        post.setStatus(defaultValue(request.status(), ENABLED));
        post.setUpdatedAt(now);
        post.setDeleted(0);
        if (post.getId() == null) {
            post.setCreatedAt(now);
            postMapper.insert(post);
        } else {
            postMapper.updateById(post);
        }
        return organizationConvert.toVo(post);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deletePost(Long postId) {
        SysPostPo post = requirePost(postId, false);
        if (userPostMapper.selectCount(new LambdaQueryWrapper<SysUserPostPo>()
                .eq(SysUserPostPo::getPostId, postId)) > 0) {
            throw new IllegalArgumentException("岗位已分配给用户，不能删除");
        }
        post.setDeleted(1);
        post.setUpdatedAt(OffsetDateTime.now());
        return postMapper.updateById(post) > 0;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public OrganizationVo.UserAssignment assignUser(OrganizationRequest.UserAssignment request) {
        return assignUser(request.userId(), request.departmentId(), request.postIds());
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public OrganizationVo.UserAssignment assignUser(Long userId, Long departmentId, List<Long> postIds) {
        SysUserPo user = requireUser(userId);
        SysDepartmentPo department = departmentId == null ? null : requireDepartment(departmentId, true);
        List<Long> normalizedPostIds = postIds == null
                ? List.of()
                : new ArrayList<>(new LinkedHashSet<>(postIds));
        List<SysPostPo> posts = normalizedPostIds.isEmpty()
                ? List.of()
                : postMapper.selectList(new LambdaQueryWrapper<SysPostPo>()
                        .eq(SysPostPo::getDeleted, 0)
                        .eq(SysPostPo::getStatus, ENABLED)
                        .in(SysPostPo::getId, normalizedPostIds));
        if (posts.size() != normalizedPostIds.size()) {
            throw new IllegalArgumentException("岗位不存在或已停用");
        }
        if (department == null && posts.stream().anyMatch(post -> post.getDepartmentId() != null)) {
            throw new IllegalArgumentException("选择部门岗位前必须先选择部门");
        }
        if (department != null && posts.stream().anyMatch(post -> post.getDepartmentId() != null
                && !Objects.equals(post.getDepartmentId(), department.getId()))) {
            throw new IllegalArgumentException("岗位不属于所选部门");
        }

        user.setDepartmentId(departmentId);
        user.setUpdatedAt(OffsetDateTime.now());
        userMapper.updateById(user);
        userPostMapper.delete(new LambdaQueryWrapper<SysUserPostPo>().eq(SysUserPostPo::getUserId, userId));
        OffsetDateTime now = OffsetDateTime.now();
        Long adminUserId = AdminSecurityContext.userId();
        normalizedPostIds.forEach(postId -> {
            SysUserPostPo relation = new SysUserPostPo();
            relation.setUserId(userId);
            relation.setPostId(postId);
            relation.setCreatedAt(now);
            relation.setCreatedBy(adminUserId);
            userPostMapper.insert(relation);
        });
        return new OrganizationVo.UserAssignment(departmentId, normalizedPostIds);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public void clearUserAssignment(Long userId) {
        userPostMapper.delete(new LambdaQueryWrapper<SysUserPostPo>().eq(SysUserPostPo::getUserId, userId));
    }

    private void validateDepartment(OrganizationRequest.DepartmentSave request) {
        String code = normalizeCode(request.code());
        Long duplicateCodeCount = departmentMapper.selectCount(new LambdaQueryWrapper<SysDepartmentPo>()
                .eq(SysDepartmentPo::getDeleted, 0)
                .eq(SysDepartmentPo::getCode, code)
                .ne(request.id() != null, SysDepartmentPo::getId, request.id()));
        if (duplicateCodeCount > 0) {
            throw new IllegalArgumentException("部门编码已存在");
        }
        if (request.leaderUserId() != null) {
            requireUser(request.leaderUserId());
        }
        if (request.parentId() == null) {
            return;
        }
        if (Objects.equals(request.id(), request.parentId())) {
            throw new IllegalArgumentException("上级部门不能选择自身");
        }
        requireDepartment(request.parentId(), true);
        if (request.id() != null && isDescendant(request.parentId(), request.id())) {
            throw new IllegalArgumentException("上级部门不能选择当前部门的子部门");
        }
    }

    private boolean isDescendant(Long candidateId, Long ancestorId) {
        Set<Long> visited = new LinkedHashSet<>();
        Long currentId = candidateId;
        while (currentId != null && visited.add(currentId)) {
            if (Objects.equals(currentId, ancestorId)) {
                return true;
            }
            SysDepartmentPo current = departmentMapper.selectById(currentId);
            currentId = current == null ? null : current.getParentId();
        }
        return false;
    }

    private void validateUniquePostCode(Long id, String code) {
        Long count = postMapper.selectCount(new LambdaQueryWrapper<SysPostPo>()
                .eq(SysPostPo::getDeleted, 0)
                .eq(SysPostPo::getCode, code)
                .ne(id != null, SysPostPo::getId, id));
        if (count > 0) {
            throw new IllegalArgumentException("岗位编码已存在");
        }
    }

    private List<OrganizationVo.Department> buildDepartmentTree(List<SysDepartmentPo> departments) {
        Comparator<SysDepartmentPo> comparator = Comparator
                .comparing(SysDepartmentPo::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysDepartmentPo::getId);
        Map<Long, OrganizationVo.Department> nodes = new LinkedHashMap<>();
        departments.stream().sorted(comparator).forEach(department ->
                nodes.put(department.getId(), organizationConvert.toVo(department)));
        List<OrganizationVo.Department> roots = new ArrayList<>();
        nodes.values().forEach(node -> {
            OrganizationVo.Department parent = nodes.get(node.parentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        });
        return roots;
    }

    private SysDepartmentPo requireDepartment(Long departmentId, boolean requireEnabled) {
        SysDepartmentPo department = departmentMapper.selectById(departmentId);
        if (department == null || Integer.valueOf(1).equals(department.getDeleted())) {
            throw new IllegalArgumentException("部门不存在");
        }
        if (requireEnabled && !Integer.valueOf(ENABLED).equals(department.getStatus())) {
            throw new IllegalArgumentException("部门已停用");
        }
        return department;
    }

    private SysPostPo requirePost(Long postId, boolean requireEnabled) {
        SysPostPo post = postMapper.selectById(postId);
        if (post == null || Integer.valueOf(1).equals(post.getDeleted())) {
            throw new IllegalArgumentException("岗位不存在");
        }
        if (requireEnabled && !Integer.valueOf(ENABLED).equals(post.getStatus())) {
            throw new IllegalArgumentException("岗位已停用");
        }
        return post;
    }

    private SysUserPo requireUser(Long userId) {
        SysUserPo user = userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw new IllegalArgumentException("系统用户不存在");
        }
        return user;
    }

    private String normalizeCode(String code) {
        return trim(code).toUpperCase(Locale.ROOT);
    }

    private String normalizeEmail(String email) {
        String value = trim(email);
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private int defaultValue(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }
}
