package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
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

import java.time.LocalDateTime;

/**
 * 通话记录（CDR，每通一条）。由 im-live 在房间结束时落库，对标主流 IM 的通话记录
 * （"通话时长 05:23 / 未接通"）。参与者进出明细见 {@link ImCallParticipantPo}。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "通话记录（CDR）持久化实体")
@TableName(value = "im_call_record", autoResultMap = true)
public class ImCallRecordPo extends BasePo {

    /** 主键（DB 自增，避免依赖发号服务）。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 房间号（1:1 为 p2p-<两 id 字典序>，群为 groupId）。 */
    @TableField("room_id")
    private String roomId;

    /** 媒体后端：livekit / srs。 */
    @TableField("provider")
    private String provider;

    /** 通话类型：1=单聊，2=群聊（由 roomId 前缀推断）。 */
    @TableField("chat_type")
    private Short chatType;

    /** 发起人（首个加入房间者）。 */
    @TableField("initiator_id")
    private Long initiatorId;

    /** 参与者 userId 列表（JSON，冗余便于展示，无需 join 明细表）。 */
    @TableField(value = "participant_ids", typeHandler = PgJsonTypeHandler.class)
    private Object participantIds;

    /** 峰值参与人数。 */
    @TableField("participant_count")
    private Integer participantCount;

    /** 通话开始（首个加入时间，服务端时钟）。 */
    @TableField("start_time")
    private LocalDateTime startTime;

    /** 通话结束（房间清空时间，服务端时钟）。 */
    @TableField("end_time")
    private LocalDateTime endTime;

    /** 通话时长（秒，服务端计算）。 */
    @TableField("duration_sec")
    private Integer durationSec;

    /** 状态：0=已完成，1=未接通，2=异常结束。 */
    @TableField("status")
    private Short status;
}
