package com.xy.lucky.business.api.vo.group;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 群成员展示项。
 *
 * <p><b>三个名字的取值口径</b>（客户端按此优先级显示，向主流 IM 看齐）：
 * {@code friendRemark}（我给他起的）→ {@code groupNickname}（他在本群起的）→ {@code name}（他的用户昵称）。
 *
 * <p>注意 {@code friendRemark} 是<b>私有</b>字段：它是<i>请求者本人</i>对该成员的好友备注，
 * 只对请求者返回、逐人各不相同——绝不是「这个成员的公共属性」，不可缓存后复用给其他请求者。
 * 群备注（{@code im_group_member.remark}）同样私有，但它是「我对整个群」的备注，
 * 不属于成员项，故不在本 VO 内（读出口见 GroupDetailVo/GroupSummaryVo.remark）。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群成员展示项")
public class GroupMemberItemVo implements Serializable {

    private Long userId;

    @Schema(description = "该成员的用户昵称（公开）")
    private String name;

    private String avatar;
    private Integer gender;
    private String birthday;
    private String location;
    private String selfSignature;
    private Integer mute;

    @Schema(description = "该成员在本群的群昵称（公开，全群可见；他自己设置）")
    private String groupNickname;

    @Schema(description = "请求者本人给该成员设的好友备注（私有，仅对请求者返回；非好友或未设则为空）")
    private String friendRemark;

    private Integer role;
    private String joinType;
}
