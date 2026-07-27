package com.xy.lucky.system.function.quartz.controller;

import com.xy.lucky.rpc.api.quartz.dto.TaskInfoDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskLogQueryDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskQueryDto;
import com.xy.lucky.rpc.api.quartz.task.TaskDubboService;
import com.xy.lucky.rpc.api.quartz.vo.TaskInfoVo;
import com.xy.lucky.rpc.api.quartz.vo.TaskLogVo;
import com.xy.lucky.system.framework.auth.RequirePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分布式任务调度后台管理(对标 xxl-job admin;数据面在 im-quartz,经 Dubbo 调用)。
 *
 * <p>分页返回 {@code {list,total}} 结构(前端表格通用契约);
 * 状态机与定义校验在 im-quartz 侧强约束,此处只做透传与权限。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/quartz")
@Tag(name = "QuartzAdmin", description = "分布式任务调度管理")
@RequirePermission("im:quartz")
public class QuartzAdminController {

    @DubboReference(check = false)
    private TaskDubboService taskDubboService;

    @PostMapping("/tasks/page")
    @Operation(summary = "任务分页")
    public Map<String, Object> pageTasks(@RequestBody TaskQueryDto query) {
        List<TaskInfoVo> list = taskDubboService.findByPage(query);
        Long total = taskDubboService.countByQuery(query);
        return page(list, total);
    }

    @GetMapping("/tasks/{id}")
    @Operation(summary = "任务详情")
    public TaskInfoVo getTask(@PathVariable Long id) {
        return taskDubboService.findById(id);
    }

    @PostMapping("/tasks")
    @Operation(summary = "新建任务", description = "新建为停止态,需显式启动(对标 xxl-job)")
    public Long addTask(@Valid @RequestBody TaskInfoDto dto) {
        return taskDubboService.addTask(dto);
    }

    @PutMapping("/tasks")
    @Operation(summary = "更新任务", description = "运行中任务立即按新定义重建调度")
    public Boolean updateTask(@Valid @RequestBody TaskInfoDto dto) {
        return taskDubboService.updateTask(dto);
    }

    @DeleteMapping("/tasks/{id}")
    @Operation(summary = "删除任务", description = "先摘调度再删元数据;执行日志保留审计")
    public Boolean deleteTask(@PathVariable Long id) {
        return taskDubboService.deleteTask(id);
    }

    @PostMapping("/tasks/{id}/start")
    @Operation(summary = "启动任务")
    public Boolean startTask(@PathVariable Long id) {
        return taskDubboService.startTask(id);
    }

    @PostMapping("/tasks/{id}/stop")
    @Operation(summary = "停止任务")
    public Boolean stopTask(@PathVariable Long id) {
        return taskDubboService.stopTask(id);
    }

    @PostMapping("/tasks/{id}/pause")
    @Operation(summary = "暂停任务")
    public Boolean pauseTask(@PathVariable Long id) {
        return taskDubboService.pauseTask(id);
    }

    @PostMapping("/tasks/{id}/resume")
    @Operation(summary = "恢复任务")
    public Boolean resumeTask(@PathVariable Long id) {
        return taskDubboService.resumeTask(id);
    }

    @PostMapping("/tasks/{id}/trigger")
    @Operation(summary = "执行一次", description = "仅运行中任务;手动触发同样落执行日志")
    public Boolean triggerTask(@PathVariable Long id) {
        return taskDubboService.triggerTask(id);
    }

    @PostMapping("/tasks/batch-start")
    @Operation(summary = "批量启动")
    public Integer batchStart(@RequestBody List<Long> ids) {
        return taskDubboService.batchStart(ids);
    }

    @PostMapping("/tasks/batch-stop")
    @Operation(summary = "批量停止")
    public Integer batchStop(@RequestBody List<Long> ids) {
        return taskDubboService.batchStop(ids);
    }

    @PostMapping("/logs/page")
    @Operation(summary = "执行日志分页")
    public Map<String, Object> pageLogs(@RequestBody TaskLogQueryDto query) {
        List<TaskLogVo> list = taskDubboService.findLogsByPage(query);
        Long total = taskDubboService.countLogs(query);
        return page(list, total);
    }

    private static Map<String, Object> page(List<?> list, Long total) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("list", list);
        body.put("total", total == null ? 0L : total);
        return body;
    }
}
