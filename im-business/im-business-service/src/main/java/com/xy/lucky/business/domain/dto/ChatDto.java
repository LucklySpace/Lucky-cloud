package com.xy.lucky.business.domain.dto;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 会话 DTO
 *
 * @author xy
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "会话入参")
public class ChatDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "会话 ID")
    private Long chatId;

    @NotNull(message = "会话类型不能为空", groups = {ValidationGroups.Create.class})
    @Schema(description = "会话类型，1000 单聊消息，1001 群聊消息")
    private Integer chatType;

    @NotNull(message = "发送人ID不能为空", groups = {ValidationGroups.Create.class, ValidationGroups.Query.class})
    @Schema(description = "发送人 ID")
    private Long fromId;

    @NotNull(message = "接收人ID不能为空", groups = {ValidationGroups.Create.class})
    @Schema(description = "接收人 ID")
    private Long toId;

    @Schema(description = "是否屏蔽，0 否，1 是")
    private Integer isMute;

    @Schema(description = "是否置顶，0 否，1 是")
    private Integer isTop;

    @Schema(description = "消息序列号（用于增量查询）")
    private Long sequence;
}
