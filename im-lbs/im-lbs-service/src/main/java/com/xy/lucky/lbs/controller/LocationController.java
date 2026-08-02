package com.xy.lucky.lbs.controller;

import com.xy.lucky.lbs.domain.dto.LocationUpdateDto;
import com.xy.lucky.lbs.domain.dto.NearbySearchDto;
import com.xy.lucky.lbs.domain.vo.LocationVo;
import com.xy.lucky.lbs.exception.LbsException;
import com.xy.lucky.lbs.service.LocationService;
import com.xy.lucky.general.response.domain.ResultCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 位置服务控制器
 * 提供位置上报和附近的人搜索接口
 */
@Slf4j
@RestController
@RequestMapping({"/api/lbs", "/api/{version}/lbs"})
@RequiredArgsConstructor
@Tag(name = "location", description = "位置服务接口")
public class LocationController {

    private final LocationService locationService;

    /**
     * 获取当前登录用户ID
     *
     * @return 用户ID
     */
    private String getCurrentUserId() {
        // 网关认证注入 X-User-Id → im-starter-logging TraceIdFilter 写入 MDC(修复:此前为占位实现恒返回空串)
        String userId = org.slf4j.MDC.get("userId");
        if (userId != null && !userId.isBlank()) {
            return userId;
        }
        throw new LbsException(ResultCode.LBS_CONTEXT_INVALID, "用户未认证或上下文为空");
    }

    /**
     * 上报用户位置
     *
     * @param dto 位置信息DTO
     * @return 操作结果
     */
    @PostMapping("/location")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功")
    })
    @Operation(summary = "上报用户位置")
    public void reportLocation(@RequestBody LocationUpdateDto dto) {
        // 热路径:周期上报,入口用 DEBUG;坐标为敏感定位数据,只记是否携带、不落明文经纬度
        log.debug("上报用户位置: event=lbs.location action=report status=received hasCoord={}",
                dto != null && dto.getLatitude() != null && dto.getLongitude() != null);
        String userId = getCurrentUserId();
        locationService.updateLocation(userId, dto);
    }

    /**
     * 搜索附近用户
     *
     * @param dto 搜索条件DTO
     * @return 附近用户列表
     */
    @PostMapping("/nearby")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LocationVo.class)))
    })
    @Operation(summary = "搜索附近用户")
    public List<LocationVo> searchNearby(@RequestBody NearbySearchDto dto) {
        // 只记非敏感检索参数(半径/条数/页码),不落发起方经纬度
        log.info("搜索附近用户: event=lbs.location action=nearby-search status=received radius={} limit={} page={}",
                dto == null ? null : dto.getRadius(), dto == null ? null : dto.getLimit(), dto == null ? null : dto.getPage());
        String userId = getCurrentUserId();
        return locationService.searchNearby(userId, dto);
    }
}
