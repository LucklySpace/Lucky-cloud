package com.xy.lucky.system.function.user.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.dto.AdminActionRequest;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.user.convert.ImUserAdminConvert;
import com.xy.lucky.system.function.user.dto.ImUserAdminRequest;
import com.xy.lucky.system.function.user.dto.ImUserAdminVo;
import com.xy.lucky.system.function.user.dto.ImUserPageQuery;
import com.xy.lucky.system.function.user.dto.ImUserStatusRequest;
import com.xy.lucky.system.function.user.dto.UserNamesRequest;
import com.xy.lucky.system.function.user.dto.UserSecurityQuery;
import com.xy.lucky.system.function.user.service.ImAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/users")
@Tag(name = "ImAdminUser", description = "IM 用户管理接口")
@RequirePermission("im:user")
public class ImAdminController {

    private final ImAdminService imAdminService;
    private final ImUserAdminConvert imUserAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询 IM 用户")
    public Page<ImUserAdminVo.User> page(@Valid @RequestBody ImUserPageQuery query) {
        log.debug("分页查询 IM 用户: event=system.im-user action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return imUserAdminConvert.toUserPage(imAdminService.pageUsers(query));
    }

    @GetMapping("/options")
    @Operation(summary = "搜索 IM 用户下拉选项")
    public List<LookupOption> options(@RequestParam(required = false) String keyword) {
        log.debug("搜索 IM 用户下拉选项: event=system.im-user action=options status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return imAdminService.lookupUsers(keyword);
    }

    @PostMapping("/names")
    @Operation(summary = "按 ID 批量查询用户名（表格 id→用户名 映射）")
    public List<LookupOption> names(@Valid @RequestBody UserNamesRequest request) {
        log.debug("按 ID 批量查询用户名: event=system.im-user action=names status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return imAdminService.namesByIds(request.ids());
    }

    @GetMapping("/{userId}")
    @Operation(summary = "查询 IM 用户基础信息")
    public ImUserAdminVo.User getUser(@PathVariable @NotNull @Positive Long userId) {
        log.debug("查询 IM 用户基础信息: event=system.im-user action=query status=received userId={}", userId);
        return imUserAdminConvert.toVo(imAdminService.getUser(userId));
    }

    @GetMapping("/{userId}/profile")
    @Operation(summary = "查询 IM 用户资料")
    public ImUserAdminVo.Profile getUserData(@PathVariable @NotNull @Positive Long userId) {
        log.debug("查询 IM 用户资料: event=system.im-user action=query-profile status=received userId={}", userId);
        return imUserAdminConvert.toVo(imAdminService.getUserData(userId));
    }

    @PutMapping
    @Operation(summary = "创建或更新 IM 用户基础信息")
    public Boolean saveUser(@Valid @RequestBody ImUserAdminRequest.SaveUser request) {
        log.info("创建或更新 IM 用户基础信息: event=system.im-user action=save status=received userId={} userStatus={}", request.userId(), request.userStatus());
        return imAdminService.saveUser(imUserAdminConvert.toPo(request));
    }

    @PutMapping("/status")
    @Operation(summary = "启用或禁用 IM 用户")
    public Boolean updateStatus(@Valid @RequestBody ImUserStatusRequest request) {
        log.info("启用或禁用 IM 用户: event=system.im-user action=update-status status=received userId={} userStatus={}", request.userId(), request.status());
        return imAdminService.updateUserStatus(request);
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "删除 IM 用户")
    public Boolean deleteUser(@PathVariable @NotNull @Positive Long userId) {
        log.info("删除 IM 用户: event=system.im-user action=delete status=received userId={}", userId);
        return imAdminService.deleteUser(userId);
    }

    @PutMapping("/profile")
    @Operation(summary = "更新 IM 用户资料")
    public Boolean saveUserData(@Valid @RequestBody ImUserAdminRequest.SaveProfile request) {
        log.info("更新 IM 用户资料: event=system.im-user action=save-profile status=received userId={}", request.userId());
        return imAdminService.saveUserData(imUserAdminConvert.toPo(request));
    }

    @PostMapping("/tokens/page")
    @Operation(summary = "分页查询用户登录令牌")
    public Page<ImUserAdminVo.Token> pageTokens(@Valid @RequestBody UserSecurityQuery query) {
        log.debug("分页查询用户登录令牌: event=system.im-user action=list-token status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return imUserAdminConvert.toTokenPage(imAdminService.pageTokens(query));
    }

    @PutMapping("/tokens/revoke")
    @Operation(summary = "撤销用户登录令牌")
    public Boolean revokeToken(@Valid @RequestBody AdminActionRequest request) {
        log.info("撤销用户登录令牌: event=system.im-user action=revoke-token status=received id={}", request.id());
        return imAdminService.revokeToken(request);
    }
}
