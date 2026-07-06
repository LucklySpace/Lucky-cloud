package com.xy.lucky.business.api.vo.group;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群成员展示项")
public class GroupMemberItemVo implements Serializable {

    private Long userId;
    private String name;
    private String avatar;
    private Integer gender;
    private String birthday;
    private String location;
    private String selfSignature;
    private Integer mute;
    private String alias;
    private Integer role;
    private String joinType;
}
