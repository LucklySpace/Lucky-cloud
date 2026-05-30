package com.xy.lucky.business.domain.dto;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 好友 DTO
 *
 * @author xy
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "好友查询与操作入参")
public class FriendDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "用户ID不能为空", groups = {ValidationGroups.Query.class, ValidationGroups.Update.class, ValidationGroups.Delete.class})
    @Schema(description = "当前用户 ID")
    private Long fromId;

    @NotNull(message = "好友ID不能为空", groups = {ValidationGroups.Query.class, ValidationGroups.Update.class, ValidationGroups.Delete.class})
    @Schema(description = "好友用户 ID")
    private Long toId;

    @Size(max = 50, message = "关键词长度不能超过50个字符")
    @Schema(description = "搜索关键词")
    private String keyword;

    @Size(max = 50, message = "备注长度不能超过50个字符")
    @Schema(description = "好友备注")
    private String remark;
}
