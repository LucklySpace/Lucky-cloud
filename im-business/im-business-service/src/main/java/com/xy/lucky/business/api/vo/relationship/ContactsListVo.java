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
@Schema(description = "好友列表响应")
public class ContactsListVo implements Serializable {

    private List<FriendProfileVo> items;
}
