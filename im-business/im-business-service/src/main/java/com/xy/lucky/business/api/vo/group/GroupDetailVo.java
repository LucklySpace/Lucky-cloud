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

    /** 群名称：全群共享，仅群主/管理员可改 */
    private String groupName;
    private Integer groupStatus;
    private Integer muteAll;
    private Integer joinType;
    private String groupAvatar;
    private Integer memberCount;

    /** 群简介：全群共享（对应 im_group_base.group_remark，名字虽叫 remark 但与下方群备注无关） */
    private String introduction;
    private String notification;
    private Long createTime;

    /**
     * 群备注：<b>请求者本人</b>的私有备注（im_group_member.remark），仅自己可见、任何成员都可改自己那份。
     * 展示时优先于 groupName（与主流 IM 一致）。null 表示未设置。
     */
    @Schema(description = "我的群备注（私有，仅本人可见）")
    private String remark;
}
