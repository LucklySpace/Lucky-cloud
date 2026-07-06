package com.xy.lucky.business.api.vo.group;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群申请列表响应")
public class GroupInviteRequestListVo implements Serializable {

    @Schema(description = "申请列表")
    private List<GroupInviteRequestItemVo> items;

    public static GroupInviteRequestListVo empty() {
        return new GroupInviteRequestListVo().setItems(Collections.emptyList());
    }
}
