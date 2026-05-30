package com.xy.lucky.business.api.vo.group;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群操作文本结果（如群 ID、提示语）")
public class GroupTextResultVo implements Serializable {

    @Schema(description = "业务结果字符串")
    private String value;
}
