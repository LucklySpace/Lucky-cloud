package com.xy.lucky.business.api.vo.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户搜索列表响应")
public class FriendSearchListVo implements Serializable {

    private List<FriendProfileVo> items;
}
