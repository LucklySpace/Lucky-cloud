package com.xy.lucky.push.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "推送通道配置状态")
public record PushProviderVo(
        @Schema(description = "通道") String channel,
        @Schema(description = "全局推送是否启用") boolean globalEnabled,
        @Schema(description = "通道是否启用") boolean enabled,
        @Schema(description = "通道配置是否完整") boolean configured,
        @Schema(description = "是否 dry-run") boolean dryRun,
        @Schema(description = "是否生产环境") boolean production,
        @Schema(description = "是否已配置 endpoint") boolean endpointConfigured,
        @Schema(description = "是否已配置 AppId") boolean appIdConfigured,
        @Schema(description = "是否已配置 AppKey") boolean appKeyConfigured,
        @Schema(description = "是否已配置密钥") boolean secretConfigured,
        @Schema(description = "是否已配置项目 ID") boolean projectIdConfigured,
        @Schema(description = "Topic / Bundle ID") String topic,
        @Schema(description = "包名") String packageName,
        @Schema(description = "区域") String region
) {
}
