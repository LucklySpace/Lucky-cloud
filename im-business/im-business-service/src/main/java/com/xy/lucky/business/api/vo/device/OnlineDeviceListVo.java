package com.xy.lucky.business.api.vo.device;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 已登录设备列表。包成对象而非裸数组：便于后续加「总数/上限」等字段而不破坏客户端契约。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "已登录设备列表")
public class OnlineDeviceListVo implements Serializable {

    @Schema(description = "在线设备（含本机）。按登录时间倒序；无在线端时为空数组，不为 null")
    private List<OnlineDeviceVo> devices;

    public static OnlineDeviceListVo empty() {
        return new OnlineDeviceListVo(List.of());
    }
}
