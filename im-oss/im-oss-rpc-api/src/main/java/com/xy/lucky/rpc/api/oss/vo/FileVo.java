package com.xy.lucky.rpc.api.oss.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "文件")
public class FileVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "文件md5")
    private String identifier;

    @Schema(description = "文件名称")
    private String name;

    @Schema(description = "文件大小")
    private Long size;

    @Schema(description = "文件类型")
    private String type;

    @Schema(description = "文件地址（扫描未通过时为空）")
    private String path;

    @Schema(description = "缩略图文件地址")
    private String thumbnailPath;

    @Schema(description = "病毒扫描状态：PENDING/SCANNING/PASSED/INFECTED/FAILED，null=未开启扫描")
    private String scanStatus;

    @Schema(description = "图片审核状态：SKIPPED/PASS/REVIEW/BLOCK/ERROR")
    private String reviewStatus;

    @Schema(description = "图片审核服务提供方")
    private String reviewProvider;

    @Schema(description = "图片审核最高风险标签")
    private String reviewLabel;

    @Schema(description = "图片审核最高风险分数")
    private Double reviewScore;

    @Schema(description = "图片审核时间")
    private LocalDateTime reviewTime;

}
