package com.xy.lucky.system.function.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.framework.auth.AdminPasswordHashService;
import com.xy.lucky.system.function.rbac.convert.SystemAdminConvert;
import com.xy.lucky.system.function.rbac.dto.AssignRolesRequest;
import com.xy.lucky.system.function.rbac.dto.MenuTreeVo;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import com.xy.lucky.system.function.rbac.dto.SysMenuRequest;
import com.xy.lucky.system.function.rbac.dto.SysRoleRequest;
import com.xy.lucky.system.function.rbac.dto.SysUserDetailVo;
import com.xy.lucky.system.function.rbac.dto.SysUserRequest;
import com.xy.lucky.system.function.rbac.domain.SysMenuPo;
import com.xy.lucky.system.function.rbac.domain.SysLoginDevicePo;
import com.xy.lucky.system.function.rbac.domain.SysRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserRolePo;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import com.xy.lucky.system.function.rbac.mapper.SysMenuMapper;
import com.xy.lucky.system.function.rbac.mapper.SysLoginDeviceMapper;
import com.xy.lucky.system.function.rbac.mapper.SysRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserRoleMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SystemAdminService {
    private static final String MENU_TYPE_GROUP = "GROUP";
    private static final String MENU_TYPE_MENU = "MENU";

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysMenuMapper menuMapper;
    private final SysLoginDeviceMapper loginDeviceMapper;
    private final ObjectMapper objectMapper;
    private final AdminPasswordHashService passwordHashService;
    private final SystemAdminConvert systemAdminConvert;

    public Page<SysUserPo> pageUsers(PageQuery query) {
        return userMapper.selectPage(new Page<>(query.current(), query.size()), userQuery(query));
    }

    public Page<SysLoginDevicePo> pageLoginDevices(PageQuery query) {
        String keyword = query.keyword() == null ? "" : query.keyword().trim();
        QueryWrapper<SysLoginDevicePo> wrapper = new QueryWrapper<SysLoginDevicePo>()
                .eq("deleted", 0)
                .and(StringUtils.hasText(keyword), q -> {
                    if (isLong(keyword)) {
                        q.eq("user_id", parseLong(keyword)).or();
                    }
                    q.like("client_ip", keyword)
                            .or()
                            .like("device_key", keyword)
                            .or()
                            .like("os_name", keyword)
                            .or()
                            .like("browser_name", keyword);
                })
                .orderByDesc("last_login_at");
        return loginDeviceMapper.selectPage(new Page<>(query.current(), query.size()), wrapper);
    }

    private LambdaQueryWrapper<SysUserPo> userQuery(PageQuery query) {
        return new LambdaQueryWrapper<SysUserPo>()
                .eq(SysUserPo::getDeleted, 0)
                .and(StringUtils.hasText(query.keyword()), q -> q
                        .like(SysUserPo::getUsername, query.keyword())
                        .or()
                        .like(SysUserPo::getEmail, query.keyword())
                        .or()
                        .like(SysUserPo::getNickname, query.keyword()))
                .orderByDesc(SysUserPo::getCreatedAt);
    }

    private boolean isLong(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        try {
            Long.parseLong(value.trim());
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private Long parseLong(String value) {
        return isLong(value) ? Long.parseLong(value.trim()) : -1L;
    }

    public SysUserDetailVo getUserDetail(Long userId) {
        SysUserPo user = userMapper.selectById(userId);
        if (user == null || Objects.equals(user.getDeleted(), 1)) {
            throw new IllegalArgumentException("用户不存在");
        }
        List<SysRolePo> roles = rolesByUserId(userId);
        List<String> permissions = permissionsFromRoles(roles);
        return new SysUserDetailVo(
                systemAdminConvert.toVo(user),
                roles.stream().map(systemAdminConvert::toVo).toList(),
                permissions,
                menuTreeByPermissions(permissions)
        );
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysUserPo saveUser(SysUserRequest request) {
        OffsetDateTime now = OffsetDateTime.now();
        SysUserPo po = request.id() == null ? new SysUserPo() : userMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        po.setUsername(request.username());
        po.setEmail(request.email());
        if (po.getId() == null && !StringUtils.hasText(request.password())) {
            throw new IllegalArgumentException("新建用户必须设置密码");
        }
        if (StringUtils.hasText(request.password())) {
            po.setPasswordHash(passwordHashService.encode(request.password()));
            po.setTokenVersion(po.getTokenVersion() == null ? 0 : po.getTokenVersion() + 1);
        }
        po.setNickname(request.nickname());
        po.setStatus(request.status() == null ? 1 : request.status());
        po.setUpdatedAt(now);
        po.setDeleted(0);
        if (po.getId() == null) {
            po.setTokenVersion(po.getTokenVersion() == null ? 0 : po.getTokenVersion());
            po.setCreatedAt(now);
            userMapper.insert(po);
        } else {
            userMapper.updateById(po);
        }
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteUser(Long userId) {
        SysUserPo po = userMapper.selectById(userId);
        if (po == null) {
            return false;
        }
        po.setDeleted(1);
        po.setUpdatedAt(OffsetDateTime.now());
        userMapper.updateById(po);
        return true;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteLoginDevices(List<Long> ids) {
        List<SysLoginDevicePo> records = loginDeviceMapper.selectBatchIds(ids);
        OffsetDateTime now = OffsetDateTime.now();
        records.stream()
                .filter(record -> !Integer.valueOf(1).equals(record.getDeleted()))
                .forEach(record -> {
                    record.setDeleted(1);
                    record.setUpdatedAt(now);
                    loginDeviceMapper.updateById(record);
                });
        return !records.isEmpty();
    }

    public Page<SysRolePo> pageRoles(PageQuery query) {
        return roleMapper.selectPage(new Page<>(query.current(), query.size()), roleQuery(query));
    }

    private LambdaQueryWrapper<SysRolePo> roleQuery(PageQuery query) {
        return new LambdaQueryWrapper<SysRolePo>()
                .eq(SysRolePo::getDeleted, 0)
                .and(StringUtils.hasText(query.keyword()), q -> q
                        .like(SysRolePo::getCode, query.keyword())
                        .or()
                        .like(SysRolePo::getName, query.keyword()))
                .orderByDesc(SysRolePo::getCreatedAt);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysRolePo saveRole(SysRoleRequest request) {
        OffsetDateTime now = OffsetDateTime.now();
        SysRolePo po = request.id() == null ? new SysRolePo() : roleMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("角色不存在");
        }
        po.setCode(request.code());
        po.setName(request.name());
        po.setPermissions(writePermissions(request.permissions()));
        po.setBuiltIn(request.builtIn() == null ? 0 : request.builtIn());
        po.setDeleted(0);
        po.setUpdatedAt(now);
        if (po.getId() == null) {
            po.setCreatedAt(now);
            roleMapper.insert(po);
        } else {
            roleMapper.updateById(po);
        }
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteRole(Long roleId) {
        SysRolePo po = roleMapper.selectById(roleId);
        if (po == null) {
            return false;
        }
        po.setDeleted(1);
        po.setUpdatedAt(OffsetDateTime.now());
        roleMapper.updateById(po);
        return true;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean assignRoles(AssignRolesRequest request) {
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRolePo>()
                .eq(SysUserRolePo::getUserId, request.userId()));
        OffsetDateTime now = OffsetDateTime.now();
        for (Long roleId : request.roleIds()) {
            SysUserRolePo po = new SysUserRolePo();
            po.setUserId(request.userId());
            po.setRoleId(roleId);
            po.setCreatedAt(now);
            po.setCreatedBy(request.createdBy());
            userRoleMapper.insert(po);
        }
        return true;
    }

    public List<SysMenuPo> listMenus(String keyword) {
        return menuMapper.selectList(new LambdaQueryWrapper<SysMenuPo>()
                .eq(SysMenuPo::getDeleted, 0)
                .and(StringUtils.hasText(keyword), q -> q
                        .like(SysMenuPo::getCode, keyword)
                        .or()
                        .like(SysMenuPo::getName, keyword)
                        .or()
                        .like(SysMenuPo::getPermission, keyword))
                .orderByAsc(SysMenuPo::getSortOrder)
                .orderByAsc(SysMenuPo::getId));
    }

    public List<MenuTreeVo> menuTree() {
        return buildMenuTree(listMenus(null));
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysMenuPo saveMenu(SysMenuRequest request) {
        OffsetDateTime now = OffsetDateTime.now();
        SysMenuPo po = request.id() == null ? new SysMenuPo() : menuMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("菜单不存在");
        }
        validateMenuHierarchy(request);
        po.setParentId(request.parentId());
        po.setCode(request.code());
        po.setName(request.name());
        po.setMenuType(request.menuType());
        po.setPermission(request.permission());
        po.setRoutePath(request.routePath());
        po.setIcon(request.icon());
        po.setGroupCode(request.groupCode());
        po.setScope(StringUtils.hasText(request.scope()) ? request.scope() : "system");
        po.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        po.setStatus(request.status() == null ? 1 : request.status());
        po.setDeleted(0);
        po.setUpdatedAt(now);
        if (po.getId() == null) {
            po.setCreatedAt(now);
            menuMapper.insert(po);
        } else {
            menuMapper.updateById(po);
        }
        return po;
    }

    private void validateMenuHierarchy(SysMenuRequest request) {
        String menuType = normalizeMenuType(request.menuType());
        Long parentId = request.parentId();
        if (MENU_TYPE_GROUP.equals(menuType)) {
            if (parentId != null) {
                throw new IllegalArgumentException("分组必须是顶级节点");
            }
            return;
        }
        if (MENU_TYPE_MENU.equals(menuType) && parentId == null) {
            throw new IllegalArgumentException("菜单必须选择父级分组");
        }
        if (parentId != null) {
            if (Objects.equals(request.id(), parentId)) {
                throw new IllegalArgumentException("父级不能选择自身");
            }
            SysMenuPo parent = menuMapper.selectById(parentId);
            if (parent == null || Objects.equals(parent.getDeleted(), 1)) {
                throw new IllegalArgumentException("父级菜单不存在");
            }
            if (!MENU_TYPE_GROUP.equals(normalizeMenuType(parent.getMenuType()))) {
                throw new IllegalArgumentException("父级必须是分组");
            }
            if (request.id() != null && isDescendant(parentId, request.id())) {
                throw new IllegalArgumentException("父级不能选择当前菜单的子级");
            }
        }
        if (request.id() != null && !MENU_TYPE_GROUP.equals(menuType) && hasActiveChildren(request.id())) {
            throw new IllegalArgumentException("存在子级的节点不能改为非分组类型");
        }
    }

    private boolean hasActiveChildren(Long menuId) {
        return menuMapper.selectCount(new LambdaQueryWrapper<SysMenuPo>()
                .eq(SysMenuPo::getDeleted, 0)
                .eq(SysMenuPo::getParentId, menuId)) > 0;
    }

    private boolean isDescendant(Long candidateId, Long ancestorId) {
        SysMenuPo current = menuMapper.selectById(candidateId);
        while (current != null && current.getParentId() != null) {
            if (Objects.equals(current.getParentId(), ancestorId)) {
                return true;
            }
            current = menuMapper.selectById(current.getParentId());
        }
        return false;
    }

    private String normalizeMenuType(String menuType) {
        return menuType == null ? "" : menuType.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean deleteMenu(Long menuId) {
        SysMenuPo po = menuMapper.selectById(menuId);
        if (po == null) {
            return false;
        }
        po.setDeleted(1);
        po.setUpdatedAt(OffsetDateTime.now());
        menuMapper.updateById(po);
        return true;
    }

    private List<SysRolePo> rolesByUserId(Long userId) {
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

    private List<String> permissionsFromRoles(List<SysRolePo> roles) {
        LinkedHashSet<String> permissions = new LinkedHashSet<>();
        for (SysRolePo role : roles) {
            permissions.addAll(readPermissions(role.getPermissions()));
        }
        return new ArrayList<>(permissions);
    }

    private List<MenuTreeVo> menuTreeByPermissions(List<String> permissions) {
        if (permissions.isEmpty()) {
            return List.of();
        }
        Set<String> permissionSet = new LinkedHashSet<>(permissions);
        List<SysMenuPo> menus = menuMapper.selectList(new LambdaQueryWrapper<SysMenuPo>()
                .eq(SysMenuPo::getDeleted, 0)
                .eq(SysMenuPo::getStatus, 1)
                .and(q -> q.isNull(SysMenuPo::getPermission).or().in(SysMenuPo::getPermission, permissionSet))
                .orderByAsc(SysMenuPo::getSortOrder)
                .orderByAsc(SysMenuPo::getId));
        return buildMenuTree(menus);
    }

    private List<MenuTreeVo> buildMenuTree(List<SysMenuPo> menus) {
        Map<Long, MenuTreeVo> nodes = menus.stream()
                .sorted(Comparator.comparing(SysMenuPo::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(SysMenuPo::getId, Comparator.nullsLast(Long::compareTo)))
                .collect(Collectors.toMap(SysMenuPo::getId, MenuTreeVo::of, (a, b) -> a));
        List<MenuTreeVo> roots = new ArrayList<>();
        for (MenuTreeVo node : nodes.values()) {
            Long parentId = node.menu().getParentId();
            if (parentId != null && nodes.containsKey(parentId)) {
                nodes.get(parentId).children().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    private String writePermissions(List<String> permissions) {
        try {
            return objectMapper.writeValueAsString(permissions == null ? List.of() : permissions);
        } catch (Exception e) {
            throw new IllegalArgumentException("权限编码序列化失败", e);
        }
    }

    private List<String> readPermissions(String permissions) {
        if (!StringUtils.hasText(permissions)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(permissions, STRING_LIST);
        } catch (Exception e) {
            throw new IllegalArgumentException("权限编码格式错误", e);
        }
    }

}
