package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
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
 * 通话参与者进出明细（每人一条），关联 {@link ImCallRecordPo}。
 * 记录每个成员的加入/离开时间与离开原因，支撑通话质量/时长审计。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "通话参与者进出明细持久化实体")
@TableName(value = "im_call_participant", autoResultMap = true)
public class ImCallParticipantPo extends BasePo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 关联的通话记录 id（{@link ImCallRecordPo#getId()}）。 */
    @TableField("call_record_id")
    private Long callRecordId;

    @TableField("room_id")
    private String roomId;

    @TableField("user_id")
    private Long userId;

    /** 加入时间（服务端时钟）。 */
    @TableField("join_time")
    private LocalDateTime joinTime;

    /** 离开时间（服务端时钟）。 */
    @TableField("leave_time")
    private LocalDateTime leaveTime;

    /** 在房时长（秒）。 */
    @TableField("duration_sec")
    private Integer durationSec;

    /** 离开原因：normal / timeout / disconnect。 */
    @TableField("leave_reason")
    private String leaveReason;
}
