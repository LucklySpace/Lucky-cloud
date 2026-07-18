package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.device.DeviceLogoutDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.device.OnlineDeviceListVo;
import com.xy.lucky.business.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 「已登录设备」——列出本人此刻在线的端，并可将某一端踢下线（对标微信「已登录设备」）。
 *
 * <p>列表来自在线注册表，是<b>实时在线态</b>而非历史登录记录：对端断网/杀进程后即消失。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/device", "/api/{version}/device"})
@Tag(name = "device", description = "已登录设备")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @GetMapping("/list")
    @Operation(summary = "已登录设备列表",
            description = "本人此刻在线的端（含本机）。注册表按设备分组存、每组至多一台，故最多 3 条")
    public Mono<OnlineDeviceListVo> list(
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
            @RequestParam Long userId,
            @Parameter(name = "deviceType", description = "当前这一端的设备类型，用于标记「本机」", in = ParameterIn.QUERY)
            @RequestParam(required = false) String deviceType) {
        return Mono.fromCallable(() -> deviceService.listOnlineDevices(userId, deviceType))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/logout")
    @Operation(summary = "设备退出登录", description = "把本人的某一端踢下线；该端会收到 104 FORCE_LOGOUT 并断开")
    public Mono<BooleanResultVo> logout(@RequestBody @Validated DeviceLogoutDto request) {
        return Mono.fromCallable(() -> deviceService.logoutDevice(request))
                .subscribeOn(getScheduler());
    }
}
