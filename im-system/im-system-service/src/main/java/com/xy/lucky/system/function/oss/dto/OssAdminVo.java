package com.xy.lucky.system.function.oss.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class OssAdminVo {

    private OssAdminVo() {
    }

    @Schema(description = "OSS 文件")
    public record File(
            @Schema(description = "文件ID") String id,
            @Schema(description = "上传ID") String uploadId,
            @Schema(description = "桶名称") String bucketName,
            @Schema(description = "文件唯一标识") String identifier,
            @Schema(description = "文件名") String fileName,
            @Schema(description = "文件类型") String fileType,
            @Schema(description = "对象Key") String objectKey,
            @Schema(description = "Content-Type") String contentType,
            @Schema(description = "后缀") String suffix,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "分片大小") Long partSize,
            @Schema(description = "分片数量") Integer partNum,
            @Schema(description = "是否完成") Integer finish,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "OSS 图片文件")
    public record Image(
            @Schema(description = "图片ID") String id,
            @Schema(description = "上传ID") String uploadId,
            @Schema(description = "桶名称") String bucketName,
            @Schema(description = "文件唯一标识") String identifier,
            @Schema(description = "文件名") String fileName,
            @Schema(description = "文件类型") String fileType,
            @Schema(description = "对象Key") String objectKey,
            @Schema(description = "Content-Type") String contentType,
            @Schema(description = "后缀") String suffix,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "是否有缩略图") Boolean hasThumbnail,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime
    ) {
    }
}
