package com.xy.lucky.business.api.vo.device;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 一台「已登录设备」。
 *
 * <p>数据源是 connect 层写入 Redis 的在线注册表，故它是<b>「此刻还连着的端」</b>而非历史登录记录：
 * 对端杀进程/断网后即从列表消失，无需也不会有「离线设备」这一状态。
 *
 * <p><b>为什么最多 3 条、且没有设备名</b>：注册表按设备分组（MOBILE/DESKTOP/WEB）为键、每组只留
 * 最后登录的一台（同组互踢即由此而来），且客户端尚未上报稳定设备标识与设备名。
 * 要做到「同时挂两台 Mac」「显示 Dennis 的 MacBook Pro」，需改注册表为按 deviceId 存 —— 那会动到多端
 * broker 路由，是另一个量级的改动。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "已登录设备")
public class OnlineDeviceVo implements Serializable {

    @Schema(description = "设备分组：MOBILE 手机端 / DESKTOP 电脑端 / WEB 网页端。每组至多一台，故它也是本条的唯一键")
    private String deviceGroup;

    @Schema(description = "设备类型：android/ios/mac/win/linux/web。踢下线按它定位")
    private String deviceType;

    @Schema(description = "登录时刻（epoch 毫秒）。灰度期老连接的注册表记录无此字段，会是 null")
    private Long loginTime;

    @Schema(description = "是否为当前这一端（客户端据此标「本机」并禁用踢下线）")
    private Boolean current;
}
