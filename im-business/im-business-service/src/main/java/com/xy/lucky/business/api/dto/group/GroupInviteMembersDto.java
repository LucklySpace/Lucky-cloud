package com.xy.lucky.business.api.dto.group;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.List;

/**
 * 邀请用户加入已有群聊 HTTP 请求体。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "邀请群成员请求")
public class GroupInviteMembersDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "群组ID不能为空")
    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "邀请人用户 ID（须在群内）")
    private Long userId;

    @NotEmpty(message = "被邀请用户列表不能为空")
    @Schema(description = "被邀请用户 ID 列表")
    private List<Long> memberIds;

    @Size(max = 500, message = "邀请信息长度不能超过500个字符")
    @Schema(description = "邀请附言")
    private String message;
}
