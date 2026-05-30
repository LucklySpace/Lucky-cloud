package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.user.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.business.api.mapper.UserApiMapper;
import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import com.xy.lucky.business.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 用户 HTTP 接口：仅做协议适配与校验，业务规则在 {@link com.xy.lucky.business.service.UserService}。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/user", "/api/{version}/user"})
@Tag(name = "user", description = "用户")
public class UserController {

    @Resource
    private UserService userService;

    @Resource
    private UserApiMapper userApiMapper;

    @Resource
    @Qualifier("virtualThreadExecutor")
    private Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @PostMapping("/list")
    @Operation(summary = "查询用户列表", description = "根据条件查询用户列表（当前为单用户快照列表）")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<UserProfileListVo> list(@RequestBody @Validated(ValidationGroups.Query.class) UserListDto request) {
        return Mono.fromCallable(() -> userApiMapper.toListResponse(userService.list(userApiMapper.toUserDto(request))))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/one")
    @Operation(summary = "查询用户信息", description = "根据用户ID查询用户详情")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<UserProfileVo> one(@Valid @ModelAttribute UserOneDto request) {
        return Mono.fromCallable(() -> userApiMapper.toResponse(userService.one(request.getUserId())))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/create")
    @Operation(summary = "创建用户", description = "创建新用户资料")
    public Mono<UserProfileVo> create(@RequestBody @Validated(ValidationGroups.Create.class) UserCreateDto request) {
        return Mono.fromCallable(() -> userApiMapper.toResponse(userService.create(userApiMapper.toUserDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/update")
    @Operation(summary = "更新用户", description = "更新用户资料")
    public Mono<BooleanResultVo> update(@RequestBody @Validated(ValidationGroups.Update.class) UserUpdateDto request) {
        return Mono.fromCallable(() -> new BooleanResultVo(Boolean.TRUE.equals(userService.update(userApiMapper.toUserDto(request)))))
                .subscribeOn(getScheduler());
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除用户", description = "根据用户ID删除用户资料")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<BooleanResultVo> delete(@Valid @ModelAttribute UserDeleteDto request) {
        return Mono.fromCallable(() -> new BooleanResultVo(Boolean.TRUE.equals(userService.delete(request.getUserId()))))
                .subscribeOn(getScheduler());
    }
}
