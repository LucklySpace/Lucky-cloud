package com.xy.lucky.oss.domain.po;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "图片文件")
@Entity
@Table(name = "im_oss_file_image")
public class OssFileImagePo {

    @Schema(description = "主键")
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Schema(description = "分片上传的uploadId")
    @Column(name = "upload_id", length = 128)
    private String uploadId;

    @Schema(description = "桶名称")
    @Column(name = "bucket_name", length = 128)
    private String bucketName;

    @Schema(description = "文件唯一标识（md5）")
    @Column(name = "identifier", length = 64, unique = true, nullable = false)
    private String identifier;

    @Schema(description = "文件名")
    @Column(name = "file_name", length = 512)
    private String fileName;

    @Schema(description = "文件类型")
    @Column(name = "file_type", length = 128)
    private String fileType;

    @Schema(description = "文件的key")
    @Column(name = "object_key", length = 512)
    private String objectKey;

    @Schema(description = "文件内容类型")
    @Column(name = "content_type", length = 128)
    private String contentType;

    @Schema(description = "文件后缀")
    @Column(name = "suffix", length = 10)
    private String suffix;

    @Schema(description = "文件大小（byte）")
    @Column(name = "file_size")
    private Long fileSize;

    @Schema(description = "是否缩略图")
    @Column(name = "has_thumbnail")
    private Boolean hasThumbnail;

    @Schema(description = "图片审核状态：SKIPPED/PASS/REVIEW/BLOCK/ERROR")
    @Column(name = "review_status", length = 32)
    private String reviewStatus;

    @Schema(description = "图片审核服务提供方")
    @Column(name = "review_provider", length = 64)
    private String reviewProvider;

    @Schema(description = "图片审核最高风险标签")
    @Column(name = "review_label", length = 64)
    private String reviewLabel;

    @Schema(description = "图片审核最高风险分数")
    @Column(name = "review_score")
    private Double reviewScore;

    @Schema(description = "图片审核原始明细")
    @Column(name = "review_detail", columnDefinition = "text")
    private String reviewDetail;

    @Schema(description = "图片审核时间")
    @Column(name = "review_time")
    private LocalDateTime reviewTime;

    @Schema(description = "创建时间（插入时自动填充）")
    @CreationTimestamp
    @Column(name = "create_time", nullable = false, updatable = false)
    private LocalDateTime createTime;

}
