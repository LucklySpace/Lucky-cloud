package com.xy.lucky.system.function.organization.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.organization.dto.OrganizationRequest;
import com.xy.lucky.system.function.organization.dto.OrganizationVo;
import com.xy.lucky.system.function.organization.service.SystemOrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/organization")
@Tag(name = "SystemOrganization", description = "组织、部门与岗位管理")
@RequirePermission("system:organization")
public class SystemOrganizationController {

    private final SystemOrganizationService organizationService;

    @GetMapping("/departments/tree")
    @Operation(summary = "查询部门树")
    public List<OrganizationVo.Department> departmentTree(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        return organizationService.departmentTree(keyword, status);
    }

    @PostMapping("/departments")
    @Operation(summary = "创建部门")
    public OrganizationVo.Department createDepartment(
            @Valid @RequestBody OrganizationRequest.DepartmentSave request) {
        return organizationService.saveDepartment(request);
    }

    @PutMapping("/departments")
    @Operation(summary = "更新部门")
    public OrganizationVo.Department updateDepartment(
            @Valid @RequestBody OrganizationRequest.DepartmentSave request) {
        return organizationService.saveDepartment(request);
    }

    @DeleteMapping("/departments/{departmentId}")
    @Operation(summary = "删除部门")
    public Boolean deleteDepartment(@PathVariable @NotNull @Positive Long departmentId) {
        return organizationService.deleteDepartment(departmentId);
    }

    @GetMapping("/posts")
    @Operation(summary = "查询岗位")
    public List<OrganizationVo.Post> listPosts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @Positive Long departmentId,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        return organizationService.listPosts(keyword, departmentId, status);
    }

    @PostMapping("/posts")
    @Operation(summary = "创建岗位")
    public OrganizationVo.Post createPost(@Valid @RequestBody OrganizationRequest.PostSave request) {
        return organizationService.savePost(request);
    }

    @PutMapping("/posts")
    @Operation(summary = "更新岗位")
    public OrganizationVo.Post updatePost(@Valid @RequestBody OrganizationRequest.PostSave request) {
        return organizationService.savePost(request);
    }

    @DeleteMapping("/posts/{postId}")
    @Operation(summary = "删除岗位")
    public Boolean deletePost(@PathVariable @NotNull @Positive Long postId) {
        return organizationService.deletePost(postId);
    }

    @GetMapping("/users/{userId}")
    @Operation(summary = "查询用户组织归属")
    public OrganizationVo.UserAssignment getUserAssignment(
            @PathVariable @NotNull @Positive Long userId) {
        return organizationService.getUserAssignment(userId);
    }

    @PutMapping("/users")
    @Operation(summary = "设置用户部门与岗位")
    public OrganizationVo.UserAssignment assignUser(
            @Valid @RequestBody OrganizationRequest.UserAssignment request) {
        return organizationService.assignUser(request);
    }
}
