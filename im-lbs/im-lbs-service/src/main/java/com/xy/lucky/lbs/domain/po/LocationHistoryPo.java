package com.xy.lucky.lbs.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_lbs_location_history")
@Schema(description = "用户位置历史记录")
public class LocationHistoryPo {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    // 与 DDL 对齐：im_lbs_location_history.user_id 是 bigint。此前误用 String 导致 insert 报
    // "bigint vs character varying"，位置历史写入长期静默失败（异常被 catch 吞掉）。
    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "经度")
    private Double longitude;

    @Schema(description = "纬度")
    private Double latitude;

    @Schema(description = "GeoHash值")
    private String geohash;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @TableField(exist = false)
    @Schema(description = "距离(米)")
    private Double distance;
}
