package com.xy.lucky.message.domain.dto;

import com.xy.lucky.message.domain.dto.validation.ValidationGroups;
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
@Schema(description = "会话对象")
public class ChatDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "会话类型不能为空", groups = {ValidationGroups.Create.class})
    @Schema(description = "会话类型 (1: 单聊, 2: 群聊)")
    private Integer chatType;

    @NotNull(message = "会话ID不能为空", groups = {ValidationGroups.Query.class})
    @Schema(description = "会话ID")
    private Long sessionId;

    @Schema(description = "最小消息序列（用于增量查询）")
    private Long minSequence;

    @Schema(description = "拉取条数限制")
    private Integer limit;
}
