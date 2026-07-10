package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.typehandler.PgJsonTypeHandler;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.util.Map;

@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户扩展资料信息")
@TableName(value = "im_user_data", autoResultMap = true)
public class ImUserDataPo extends BasePo {

    /**
     * 用户ID
     */
    @TableId(value = "user_id")
    private Long userId;

    /**
     * 昵称
     */
    @TableField(value = "nickname")
    private String nickname;

    /**
     * 头像
     */
    @TableField(value = "avatar")
    private String avatar;

    /**
     * 性别
     */
    @TableField(value = "gender")
    private Short gender;

    /**
     * 生日
     */
    @TableField(value = "birthday")
    private LocalDate birthday;

    /**
     * 地址
     */
    @TableField(value = "location")
    private String location;

    /**
     * 个性签名
     */
    @TableField(value = "self_signature")
    private String selfSignature;

    /**
     * 加好友验证类型（1无需验证，2需要验证）
     */
    @TableField(value = "friend_allow_type")
    private Short friendAllowType;

    /**
     * 禁用标识（1禁用）
     */
    @TableField(value = "is_forbidden")
    private Short isForbidden;

    /**
     * 管理员禁止添加好友：0未禁用，1已禁用
     */
    @TableField(value = "disable_add_friend")
    private Short isAddFriendDisabled;

    /**
     * 禁言标识（1禁言）
     */
    @TableField(value = "is_silent")
    private Short isSilent;

    /**
     * 用户类型（1普通用户，2客服，3机器人）
     */
    @TableField(value = "user_type")
    private Short userType;

    /**
     * 扩展字段
     */
    @TableField(value = "user_extra", typeHandler = PgJsonTypeHandler.class)
    private Map<String, Object> userExtra;
}
