package com.xy.lucky.push.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.push.api.dto.PushTaskPageQuery;
import com.xy.lucky.push.api.dto.PushTestRequest;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequestMapping({"/api/push/tasks", "/api/{version}/push/tasks"})
@Tag(name = "push-task", description = "推送任务")
@RequiredArgsConstructor
public class PushTaskController {

    private final PushTaskService pushTaskService;
    private final PushApiConverter pushApiConverter;

    @PostMapping("/test")
    @Operation(summary = "测试离线推送", description = "后台人工触发一条离线推送，用于验证 Token、厂商通道与客户端路由")
    public Result<PushSendResult> test(@Valid @RequestBody PushTestRequest request) {
        log.info("测试离线推送: event=push.task action=test status=received receiverCount={} category={} priority={}",
                request.getReceiverIds() == null ? 0 : request.getReceiverIds().size(), request.getCategory(), request.getPriority());
        return Result.success(pushTaskService.enqueueOffline(pushApiConverter.toCommand(request)));
    }

    @GetMapping
    @Operation(summary = "分页查询推送任务", description = "按用户、消息、状态查询离线推送任务")
    public IPage<PushTaskVo> page(@Valid @ModelAttribute PushTaskPageQuery query) {
        log.info("分页查询推送任务: event=push.task action=page status=received");
        return pushTaskService.pageTasks(query);
    }
}
