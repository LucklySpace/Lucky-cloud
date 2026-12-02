package com.xy.lucky.system.function.push.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "推送管理分页查询")
public record PushQuery(
        @JsonAlias("pageNo") @Min(1) @Schema(description = "页码") long pageNum,
        @Min(1) @Max(AdminPage.MAX_PAGE_SIZE) @Schema(description = "每页条数") long pageSize,
        @Schema(description = "关键字") String keyword,
        @Schema(description = "用户ID") String userId,
        @Schema(description = "应用编码") String appCode,
        @Schema(description = "设备ID") String deviceId,
        @Schema(description = "平台") String platform,
        @Schema(description = "推送通道 / 模板渠道") String channel,
        @Schema(description = "模板编码") String templateCode,
        @Schema(description = "设备/模板状态") Short status,
        @Schema(description = "是否允许通知") Boolean notificationEnabled,
        @Schema(description = "推送任务ID") String taskId,
        @Schema(description = "消息ID") String messageId,
        @Schema(description = "消息分类") String category,
        @Schema(description = "优先级") String priority,
        @Schema(description = "发送人ID") String senderId,
        @Schema(description = "接收人ID") String receiverId,
        @Schema(description = "会话ID") String sessionId,
        @Schema(description = "投递/任务状态") String taskStatus,
        @Schema(description = "语言区域") String locale,
        @Schema(description = "偏好开关") Boolean enabled
) implements AdminPage {
}
