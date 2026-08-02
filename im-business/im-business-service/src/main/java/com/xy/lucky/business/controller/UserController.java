package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.user.*;
import com.xy.lucky.business.api.validation.ValidationGroups;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.business.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

@Slf4j
@Validated
@RestController
@RequestMapping({"/api/user", "/api/{version}/user"})
@Tag(name = "user", description = "用户")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @PostMapping("/list")
    @Operation(summary = "查询用户列表", description = "根据条件查询用户列表（当前为单用户快照列表）")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<UserProfileListVo> list(@RequestBody @Validated(ValidationGroups.Query.class) UserListDto request) {
        log.debug("查询用户列表: event=business.user action=list status=received");
        return Mono.fromCallable(() -> userService.list(request)).subscribeOn(getScheduler());
    }

    @GetMapping("/one")
    @Operation(summary = "查询用户信息", description = "根据用户ID查询用户详情")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<UserProfileVo> one(@Valid @ModelAttribute UserOneDto request) {
        log.debug("查询用户信息: event=business.user action=query status=received userId={}", request.getUserId());
        return Mono.fromCallable(() -> userService.one(request.getUserId())).subscribeOn(getScheduler());
    }

    @PostMapping("/create")
    @Operation(summary = "创建用户", description = "创建新用户资料")
    public Mono<UserProfileVo> create(@com.xy.lucky.business.web.CurrentUserId Long currentUserId,
                                      @RequestBody @Validated(ValidationGroups.Create.class) UserCreateDto request) {
        log.info("创建用户: event=business.user action=create status=received");
        request.setUserId(currentUserId);
        return Mono.fromCallable(() -> userService.create(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/update")
    @Operation(summary = "更新用户", description = "更新用户资料")
    public Mono<BooleanResultVo> update(@com.xy.lucky.business.web.CurrentUserId Long currentUserId,
                                        @RequestBody @Validated(ValidationGroups.Update.class) UserUpdateDto request) {
        log.info("更新用户: event=business.user action=update status=received");
        request.setUserId(currentUserId); // 只能改自己的资料，杜绝越权改他人
        return Mono.fromCallable(() -> new BooleanResultVo(Boolean.TRUE.equals(userService.update(request))))
                .subscribeOn(getScheduler());
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除用户", description = "删除当前登录用户资料")
    public Mono<BooleanResultVo> delete(@com.xy.lucky.business.web.CurrentUserId Long currentUserId) {
        log.info("删除用户: event=business.user action=delete status=received");
        // 只能删自己：userId 恒取可信身份（原 request.getUserId() 可传他人 → 可删他人账号）
        return Mono.fromCallable(() -> new BooleanResultVo(Boolean.TRUE.equals(userService.delete(currentUserId))))
                .subscribeOn(getScheduler());
    }
}
