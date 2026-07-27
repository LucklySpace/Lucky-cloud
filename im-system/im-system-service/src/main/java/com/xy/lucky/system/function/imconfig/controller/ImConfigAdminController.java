package com.xy.lucky.system.function.imconfig.controller;

import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.service.ImConfigAdminService;
import com.xy.lucky.system.function.imconfig.service.ImConfigCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.xy.lucky.system.framework.auth.RequirePermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * IM 运行时配置后台管理（业务库 im_config 表，如短信渠道 sms.channels）。
 *
 * <p>与「系统参数」（管理库 sys_config）分属两张表两套快照契约；本表专存 IM 运行链路配置，
 * 保存即发布 Redis 快照 {@code im:config:all}，消费方（im-auth 等）约 30s 内生效。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/im-config")
@Tag(name = "ImConfigAdmin", description = "IM 运行时配置管理")
@RequirePermission("im:config")
public class ImConfigAdminController {

    private final ImConfigAdminService imConfigAdminService;
    private final ImConfigCacheService imConfigCacheService;

    @GetMapping("/list")
    @Operation(summary = "配置列表")
    public List<ImConfigVo> list() {
        return imConfigAdminService.list();
    }

    @PutMapping
    @Operation(summary = "更新配置", description = "按 configKey 更新；json 类型强校验，保存后自动发布快照")
    public ImConfigVo update(@Valid @RequestBody ImConfigRequest request) {
        return imConfigAdminService.update(request);
    }

    @PostMapping("/publish")
    @Operation(summary = "手动重发快照", description = "Redis 快照丢失/漂移时的运维兜底")
    public Boolean publish() {
        imConfigCacheService.publish();
        return true;
    }
}
