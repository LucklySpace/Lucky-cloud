package com.xy.lucky.business.api.vo.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 布尔类写操作统一响应（便于网关与客户端做统一解析）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "布尔操作结果")
public class BooleanResultVo implements Serializable {

    @Schema(description = "是否成功")
    private boolean success;
}
