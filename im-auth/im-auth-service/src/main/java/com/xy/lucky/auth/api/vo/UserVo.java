package com.xy.lucky.auth.api.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 用户信息视图对象
 *
 * <p>面向客户端暴露的用户资料，仅包含展示所需字段，不含敏感信息（密码、手机号等）。
 * 字段为 null 时不参与 JSON 序列化（{@code @JsonInclude(NON_NULL)}）。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserVo {

    private String userId;

    private String name;

    private String avatar;

    private Integer gender;

    private String birthday;

    private String location;

    private String selfSignature;
}