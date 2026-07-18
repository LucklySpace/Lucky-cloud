package com.xy.lucky.system.function.release.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_app")
public class ImAppPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String appCode;
    private String appName;
    private String appType;
    private String bundleId;
    private String description;
    private Short status;
    private String iconUrl;
    private String ownerName;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
