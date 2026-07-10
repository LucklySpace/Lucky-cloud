package com.xy.lucky.business.api.dto.user;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;

/**
 * 创建用户资料请求。
 */
@Data
@Schema(description = "创建用户请求")
public class UserCreateDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @Size(max = 50, message = "用户名称长度不能超过50个字符")
    @Schema(description = "昵称")
    private String name;

    @Size(max = 500, message = "用户头像URL长度不能超过500个字符")
    @Schema(description = "头像 URL")
    private String avatar;

    @NotNull(message = "性别不能为空", groups = ValidationGroups.Create.class)
    @Min(value = 0, message = "性别取值范围为0女/1男")
    @Max(value = 1, message = "性别取值范围为0女/1男")
    @Schema(description = "性别：0 女，1 男", requiredMode = Schema.RequiredMode.REQUIRED, defaultValue = "1")
    private Integer gender;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "生日 yyyy-MM-dd")
    private String birthday;

    @Size(max = 100, message = "用户地址长度不能超过100个字符")
    @Schema(description = "地区")
    private String location;

    @Size(max = 200, message = "用户签名长度不能超过200个字符")
    @Schema(description = "个性签名")
    private String selfSignature;
}
