package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 好友黑名单。
 * <p>
 * 拉黑是<b>单向</b>的：只写 (userId=拉黑人, targetId=被拉黑人) 一行，对方无感知（与微信一致）。
 * 与好友关系表 {@code im_friend_relation} 解耦——拉黑不影响好友关系本身，解除拉黑即恢复。
 * <p>
 * 注意：im-system 后台另有一份同名 PO（{@code system.function.security.domain.ImFriendBlacklistPo}），
 * 那是管理后台自用；业务链路（im-business）统一用本类。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "好友黑名单")
@TableName(value = "im_friend_blacklist")
public class ImFriendBlacklistPo extends BasePo {

    /**
     * 主键ID（雪花ID）
     */
    // int8 雪花代理主键：显式 ASSIGN_ID（否则继承全局 id-type:auto，id 会被排除出 INSERT 落库为 null）
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 拉黑人ID（分片键）
     */
    @TableField(value = "user_id")
    private Long userId;

    /**
     * 被拉黑人ID
     */
    @TableField(value = "target_id")
    private Long targetId;

    /**
     * 拉黑原因
     */
    @TableField(value = "black_reason")
    private String blackReason;

    /**
     * 来源：1手动/2系统风控/3投诉触发
     */
    @TableField(value = "black_source")
    private Short blackSource;

    /**
     * 拉黑截止时间，NULL 表示永久
     */
    @TableField(value = "black_until")
    private LocalDateTime blackUntil;
}
