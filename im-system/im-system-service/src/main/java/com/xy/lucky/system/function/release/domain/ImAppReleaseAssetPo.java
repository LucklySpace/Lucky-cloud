package com.xy.lucky.system.function.release.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_app_release_asset")
public class ImAppReleaseAssetPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long appId;
    private Long releaseId;
    private String platform;
    private String arch;
    private String target;
    private String assetKind;
    private String distributionType;
    private String variant;
    private String packageType;
    private String fileName;
    private String bucketName;
    private String objectKey;
    private String downloadUrl;
    private String contentType;
    private Long fileSize;
    private String checksumType;
    private String checksum;
    private String signature;
    private String metadata;
    private Integer downloadCount;
    private Short status;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
