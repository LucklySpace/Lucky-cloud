package com.xy.lucky.system.function.relationship.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.relationship.convert.RelationshipAdminConvert;
import com.xy.lucky.system.function.relationship.dto.FriendRequestHandleRequest;
import com.xy.lucky.system.function.relationship.dto.FriendRequestQuery;
import com.xy.lucky.system.function.relationship.dto.RelationshipAdminRequest;
import com.xy.lucky.system.function.relationship.dto.RelationshipAdminVo;
import com.xy.lucky.system.function.relationship.dto.RelationshipQuery;
import com.xy.lucky.system.function.relationship.service.ImRelationshipAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/relationships")
@Tag(name = "ImRelationshipAdmin", description = "好友关系与好友申请后台管理")
@RequirePermission("im:relationship")
public class ImRelationshipAdminController {

    private final ImRelationshipAdminService relationshipAdminService;
    private final RelationshipAdminConvert relationshipAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询好友关系")
    public Page<RelationshipAdminVo.Friendship> pageFriendships(@Valid @RequestBody RelationshipQuery query) {
        log.debug("分页查询好友关系: event=system.relationship action=list-friendship status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return relationshipAdminConvert.toFriendshipPage(relationshipAdminService.pageFriendships(query));
    }

    @PutMapping
    @Operation(summary = "创建或更新好友关系")
    public Boolean updateFriendship(@Valid @RequestBody RelationshipAdminRequest.SaveFriendship request) {
        log.info("创建或更新好友关系: event=system.relationship action=save-friendship status=received id={}", request.id());
        return relationshipAdminService.updateFriendship(relationshipAdminConvert.toPo(request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除好友关系")
    public Boolean deleteFriendship(@PathVariable @NotNull @Positive Long id) {
        log.info("删除好友关系: event=system.relationship action=delete-friendship status=received id={}", id);
        return relationshipAdminService.deleteFriendship(id);
    }

    @PostMapping("/batch-delete")
    @Operation(summary = "批量删除好友关系")
    public Boolean batchDeleteFriendships(@Valid @RequestBody RelationshipAdminRequest.BatchDelete request) {
        log.info("批量删除好友关系: event=system.relationship action=delete-friendship status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return relationshipAdminService.deleteFriendships(request.ids());
    }

    @PostMapping("/requests/page")
    @Operation(summary = "分页查询好友申请")
    public Page<RelationshipAdminVo.FriendRequest> pageFriendRequests(@Valid @RequestBody FriendRequestQuery query) {
        log.debug("分页查询好友申请: event=system.relationship action=list-request status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return relationshipAdminConvert.toFriendRequestPage(relationshipAdminService.pageFriendRequests(query));
    }

    @PutMapping("/requests/handle")
    @Operation(summary = "后台处理好友申请")
    public Boolean handleFriendRequest(@Valid @RequestBody FriendRequestHandleRequest request) {
        log.info("后台处理好友申请: event=system.relationship action=handle-request status=received id={} handleStatus={}", request.id(), request.status());
        return relationshipAdminService.handleFriendRequest(request);
    }

    @DeleteMapping("/requests/{id}")
    @Operation(summary = "删除好友申请")
    public Boolean deleteFriendRequest(@PathVariable @NotNull @Positive Long id) {
        log.info("删除好友申请: event=system.relationship action=delete-request status=received id={}", id);
        return relationshipAdminService.deleteFriendRequest(id);
    }

    @PostMapping("/requests/batch-delete")
    @Operation(summary = "批量删除好友申请")
    public Boolean batchDeleteFriendRequests(@Valid @RequestBody RelationshipAdminRequest.BatchDelete request) {
        log.info("批量删除好友申请: event=system.relationship action=delete-request status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return relationshipAdminService.deleteFriendRequests(request.ids());
    }
}
