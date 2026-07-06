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
 * 创建群聊 HTTP 请求体。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "创建群聊请求")
public class GroupCreateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "群主用户 ID")
    private Long userId;

    @NotEmpty(message = "被邀请用户列表不能为空")
    @Schema(description = "初始群成员用户 ID 列表（不含群主）")
    private List<Long> memberIds;

    @Size(max = 50, message = "群名称长度不能超过50个字符")
    @Schema(description = "群名称，为空时服务端生成默认名称")
    private String groupName;

    @Schema(description = "群类型")
    private Integer groupType;
}
