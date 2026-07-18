package com.xy.lucky.system.function.livekit.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_livekit_room")
public class ImLivekitRoomPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String roomName;
    private String roomSid;
    private Short roomType;
    private Short roomStatus;
    private Integer participantCount;
    private Integer maxParticipants;
    private Short recordingStatus;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private String metadata;
    private Long shardKey;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
