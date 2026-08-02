package com.xy.lucky.push.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.push.api.dto.PushDevicePageQuery;
import com.xy.lucky.push.api.dto.PushDeviceRegisterRequest;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.service.PushDeviceService;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequestMapping({"/api/push/devices", "/api/{version}/push/devices"})
@Tag(name = "push-device", description = "推送设备")
@RequiredArgsConstructor
public class PushDeviceController {

    private final PushDeviceService pushDeviceService;
    private final PushApiConverter pushApiConverter;

    @PostMapping("/register")
    @Operation(summary = "注册/刷新设备推送 Token", description = "客户端登录成功、Token 刷新、通知权限变更时调用")
    public Result<?> register(@Valid @RequestBody PushDeviceRegisterRequest request,
                              @Parameter(description = "登录用户 ID")
                              @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        log.info("注册设备推送Token: event=push.device action=register status=received platform={} channel={} tokenLen={}",
                request.getPlatform(), request.getChannel(), request.getToken() == null ? 0 : request.getToken().length());
        if (!StringUtils.hasText(userId)) {
            return Result.failed(ResultCode.UNAUTHORIZED);
        }
        pushDeviceService.register(pushApiConverter.toCommand(request, userId));
        return Result.success();
    }

    @DeleteMapping("/unregister")
    @Operation(summary = "注销设备推送 Token", description = "客户端登出或关闭通知时调用；channel 为空则注销该设备全部通道")
    public Result<?> unregister(@Parameter(description = "客户端设备 ID") @RequestParam String deviceId,
                                @Parameter(description = "推送通道，为空时注销该设备全部通道") @RequestParam(required = false) String channel,
                                @Parameter(description = "登录用户 ID")
                                @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        log.info("注销设备推送Token: event=push.device action=unregister status=received channel={}", channel);
        if (!StringUtils.hasText(userId)) {
            return Result.failed(ResultCode.UNAUTHORIZED);
        }
        PushChannel pushChannel = PushChannel.of(channel);
        if (StringUtils.hasText(channel) && pushChannel == null) {
            log.warn("注销设备推送Token被拒: event=push.device action=unregister status=failed reason=invalid_channel channel={}", channel);
            return Result.failed(ResultCode.BAD_REQUEST.getCode(), "invalid push channel");
        }
        pushDeviceService.unregister(pushApiConverter.toUnregisterCommand(userId, deviceId, pushChannel));
        return Result.success();
    }

    @GetMapping
    @Operation(summary = "分页查询推送设备", description = "后台排查 Token、设备、厂商通道与失效原因")
    public IPage<PushDeviceVo> page(@Valid @ModelAttribute PushDevicePageQuery query) {
        log.info("分页查询推送设备: event=push.device action=page status=received");
        return pushDeviceService.pageDevices(query);
    }
}
