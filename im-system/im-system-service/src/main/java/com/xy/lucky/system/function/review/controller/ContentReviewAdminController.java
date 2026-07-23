package com.xy.lucky.system.function.review.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.review.convert.ContentReviewAdminConvert;
import com.xy.lucky.system.function.review.dto.ContentReviewAdminRequest;
import com.xy.lucky.system.function.review.dto.ContentReviewAdminVo;
import com.xy.lucky.system.function.review.dto.ContentReviewQuery;
import com.xy.lucky.system.function.review.service.ContentReviewAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/review")
@Tag(name = "ContentReviewAdmin", description = "内容审核任务后台管理")
@RequirePermission("im:review")
public class ContentReviewAdminController {
    private final ContentReviewAdminService contentReviewAdminService;
    private final ContentReviewAdminConvert contentReviewAdminConvert;

    @PostMapping("/tasks/page")
    public Page<ContentReviewAdminVo.Task> pageTasks(@Valid @RequestBody ContentReviewQuery query) {
        return contentReviewAdminConvert.toTaskPage(contentReviewAdminService.pageTasks(query));
    }

    @PutMapping("/tasks")
    public Boolean saveTask(@RequestBody ContentReviewAdminRequest.SaveTask request) {
        return contentReviewAdminService.saveTask(contentReviewAdminConvert.toPo(request));
    }

    @DeleteMapping("/tasks/{id}")
    @Operation(summary = "删除内容审核任务")
    public Boolean deleteTask(@PathVariable @NotNull Long id) {
        return contentReviewAdminService.deleteTask(id);
    }

    @PostMapping("/tasks/batch-delete")
    @Operation(summary = "批量删除内容审核任务")
    public Boolean batchDeleteTasks(@Valid @RequestBody ContentReviewAdminRequest.BatchDelete request) {
        return contentReviewAdminService.deleteTasks(request.ids());
    }
}
