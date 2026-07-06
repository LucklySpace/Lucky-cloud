package com.xy.lucky.business.api.vo.group;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群详情响应")
public class GroupDetailVo implements Serializable {

    private Long groupId;
    private Long ownerId;
    private Integer groupType;
    private String groupName;
    private Integer groupStatus;
    private Integer muteAll;
    private Integer joinType;
    private String groupAvatar;
    private Integer memberCount;
    private String introduction;
    private String notification;
    private Long createTime;
}
