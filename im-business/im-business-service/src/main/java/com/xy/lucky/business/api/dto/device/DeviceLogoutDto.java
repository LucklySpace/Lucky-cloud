package com.xy.lucky.business.api.dto.device;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 踢某台设备下线。
 *
 * <p>只能踢<b>自己的</b>设备：userId 恒取当前登录者，deviceType 指定要踢哪一端。
 */
@Data
@Schema(description = "设备退出登录请求")
public class DeviceLogoutDto implements Serializable {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @NotBlank(message = "设备类型不能为空")
    @Schema(description = "要踢下线的设备类型：android/ios/mac/win/linux/web", requiredMode = Schema.RequiredMode.REQUIRED)
    private String deviceType;
}
