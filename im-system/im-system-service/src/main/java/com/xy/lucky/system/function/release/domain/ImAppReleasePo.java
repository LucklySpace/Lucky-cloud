package com.xy.lucky.system.function.release.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_app_release")
public class ImAppReleasePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long appId;
    private String version;
    private String tagName;
    private String releaseName;
    private String targetCommitish;
    private Integer buildNumber;
    private String channel;
    private Short releaseStatus;
    private Boolean draft;
    private Boolean prerelease;
    private Boolean forceUpdate;
    private Boolean allowDowngrade;
    private Integer rolloutPercent;
    private String minOsVersion;
    private String minAppVersion;
    private String releaseNotes;
    private LocalDateTime publishTime;
    private LocalDateTime expireTime;
    private String grayStrategy;
    private String sourceCodeUrl;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
