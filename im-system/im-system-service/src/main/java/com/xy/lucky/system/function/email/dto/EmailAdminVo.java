package com.xy.lucky.system.function.email.dto;

import com.xy.lucky.rpc.api.push.dto.EmailChannelStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 邮件管理后台视图对象。
 */
public final class EmailAdminVo {

    public static final String SECRET_MASK = "******";

    private EmailAdminVo() {
    }

    @Schema(description = "邮件发送记录（不含 email_hash 与正文）")
    public record Record(
            Long id, String taskId, String emailMasked, String templateCode, String scene, String subject,
            String status, String errorMsg, LocalDateTime sentAt, LocalDateTime createTime
    ) {
    }

    @Schema(description = "统计概览")
    public record Overview(long total, long sent, long failed, double successRate) {
    }

    @Schema(description = "按模板分布")
    public record TemplateStat(String templateCode, long total, long sent, double successRate) {
    }

    @Schema(description = "日趋势点")
    public record TrendPoint(String date, long total, long sent) {
    }

    @Schema(description = "统计看板")
    public record Dashboard(Overview overview, List<TemplateStat> templates, List<TrendPoint> trend) {
    }

    /**
     * 邮件渠道配置（im_config {@code notify.email}，字段级覆盖 im-push yml；密码 write-only：
     * 回显掩码 / 保存留空或掩码 = 沿用已存值）。
     */
    @Data
    @Schema(description = "邮件渠道配置")
    public static class ChannelConfig {
        private Boolean enabled;
        private String host;
        private Integer port;
        private Boolean ssl;
        private String username;
        private String password;
        private String from;
    }

    @Schema(description = "邮件渠道配置视图")
    public record ChannelView(
            @Schema(description = "im_config 中的配置（密码掩码）") ChannelConfig config,
            @Schema(description = "im-push 实时生效状态；不可达时为 null") EmailChannelStatus status,
            boolean statusAvailable
    ) {
    }
}
