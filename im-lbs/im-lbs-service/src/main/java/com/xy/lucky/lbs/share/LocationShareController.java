package com.xy.lucky.lbs.share;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.lbs.exception.LbsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 实时位置共享接口(会话维度房间;参照微信「共享实时位置」)。
 *
 * <p>身份取网关注入的 {@code X-User-Id}(经 im-starter-logging TraceIdFilter 入 MDC)——
 * /lbs 路由不在网关鉴权白名单,未认证请求到不了这里。上报即在场:无显式 join,
 * 停止上报 15s 即自动离场,全员离场房间消亡(TTL,见 {@link LocationShareService})。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/lbs/share", "/api/{version}/lbs/share"})
@Tag(name = "location-share", description = "实时位置共享")
public class LocationShareController {

    private final LocationShareService locationShareService;

    /** 上报请求(2~5s 周期)。 */
    public record UpdateRequest(
            @NotBlank String sessionId,
            @DecimalMin("-90") @DecimalMax("90") double lat,
            @DecimalMin("-180") @DecimalMax("180") double lng) {
    }

    @PostMapping("/update")
    @Operation(summary = "上报实时位置", description = "首次上报即加入房间;返回当前房间全部在场成员位置(省一次拉取)")
    public List<LocationShareService.MemberLocation> update(@Valid @RequestBody UpdateRequest request) {
        // 热路径:2~5s 周期上报,入口用 DEBUG;坐标敏感不落明文,仅记会话房间号
        log.debug("上报实时位置: event=lbs.share action=update status=received sessionId={}", request.sessionId());
        String userId = currentUserId();
        locationShareService.update(request.sessionId(), userId, request.lat(), request.lng());
        return locationShareService.members(request.sessionId());
    }

    @PostMapping("/leave")
    @Operation(summary = "退出位置共享")
    public Boolean leave(@RequestParam String sessionId) {
        log.info("退出位置共享: event=lbs.share action=leave status=received sessionId={}", sessionId);
        locationShareService.leave(sessionId, currentUserId());
        return true;
    }

    @GetMapping("/members")
    @Operation(summary = "拉取房间成员位置", description = "未上报的旁观成员用此轮询;房间不活跃返回空列表")
    public List<LocationShareService.MemberLocation> members(@RequestParam String sessionId) {
        // 热路径:旁观成员轮询,入口用 DEBUG
        log.debug("拉取房间成员位置: event=lbs.share action=members status=received sessionId={}", sessionId);
        return locationShareService.members(sessionId);
    }

    private String currentUserId() {
        String userId = MDC.get("userId");
        if (!StringUtils.hasText(userId)) {
            throw new LbsException(ResultCode.LBS_CONTEXT_INVALID, "用户未认证或上下文为空");
        }
        return userId;
    }
}
