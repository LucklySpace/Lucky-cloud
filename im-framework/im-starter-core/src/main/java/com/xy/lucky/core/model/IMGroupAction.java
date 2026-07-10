package com.xy.lucky.core.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.xy.lucky.core.enums.IMessageType;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 通用群组操作 DTO —— 走 {@code GROUP_OPERATION(1005)} 信封，承载踢人/设管理员/禁言/移交/解散等。
 * 具体操作由消息体 GroupOperationMessageBody.operationType（IMessageContentType 400-420）区分。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class IMGroupAction extends IMessage implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * group id
     */
    @NotBlank(message = "群聊id不能为空")
    private String groupId;

    /**
     * group members
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> toList;

    /**
     * message type
     */
    private Integer messageType = IMessageType.GROUP_OPERATION.getCode();
}
