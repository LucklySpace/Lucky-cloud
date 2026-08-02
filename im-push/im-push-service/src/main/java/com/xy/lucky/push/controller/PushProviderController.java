package com.xy.lucky.push.controller;

import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.push.api.vo.PushProviderVo;
import com.xy.lucky.push.service.PushProviderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@RequestMapping({"/api/push/providers", "/api/{version}/push/providers"})
@Tag(name = "push-provider", description = "推送通道")
@RequiredArgsConstructor
public class PushProviderController {

    private final PushProviderService pushProviderService;

    @GetMapping
    @Operation(summary = "查询推送通道配置状态", description = "只返回配置状态，不返回 appSecret、Token、p8 或 service-account 内容")
    public Result<List<PushProviderVo>> list() {
        log.info("查询推送通道配置状态: event=push.provider action=list status=received");
        return Result.success(pushProviderService.listProviders());
    }
}
