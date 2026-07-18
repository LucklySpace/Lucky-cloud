package com.xy.lucky.business.api.vo.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 黑名单列表响应。条目复用 {@link FriendProfileVo}——被拉黑的仍是好友，只是被自己屏蔽。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "黑名单列表响应")
public class BlacklistVo implements Serializable {

    private List<FriendProfileVo> items;
}
