package com.xy.lucky.system.function.release.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_app_release_download")
public class ImAppReleaseDownloadPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long appId;
    private Long releaseId;
    private Long assetId;
    private String clientVersion;
    private String platform;
    private String arch;
    private String channel;
    private String clientIp;
    private String userAgent;
    private LocalDateTime createTime;
}
