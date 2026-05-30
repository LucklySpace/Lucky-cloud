package com.xy.lucky.business.api.dto.chat;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 会话列表查询请求（IM 会话列表增量同步）。
 */
@Data
@Schema(description = "会话列表查询请求")
public class ChatListDto implements Serializable {

    @NotNull(message = "发送人ID不能为空", groups = ValidationGroups.Query.class)
    @Schema(description = "当前用户（会话所有者）ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @Schema(description = "上次同步的最大序列号，可为空表示全量")
    private Long sequence;
}
