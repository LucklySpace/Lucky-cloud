package com.xy.lucky.oss.domain.po;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "文件")
@Entity
@Table(name = "im_oss_file", indexes = {
        // 对象级授权 + 租户维度去重：唯一键由 identifier 改为 (owner_id, identifier)，
        // 使每个属主拥有各自的物理副本行，跨属主无法命中彼此的记录（IDOR 从查询层杜绝）。
        @Index(name = "uk_im_oss_file_owner_identifier", columnList = "owner_id,identifier", unique = true),
        @Index(name = "idx_im_oss_file_identifier", columnList = "identifier"),
        @Index(name = "idx_im_oss_file_finish_time", columnList = "is_finish,create_time"),
        // 物理对象键全局唯一（服务端随机 token 生成），扫描链路据此精确定位文件行
        @Index(name = "uk_im_oss_file_bucket_object", columnList = "bucket_name,object_key", unique = true),
        @Index(name = "idx_im_oss_file_scan_status", columnList = "is_finish,scan_status")
})
public class OssFilePo {

    @Schema(description = "id")
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Schema(description = "属主用户id（文件所有者，对象级授权与租户维度去重的维度；系统/历史数据可为空）")
    @Column(name = "owner_id", length = 64)
    private String ownerId;

    @Schema(description = "分片上传的uploadId")
    @Column(name = "upload_id", length = 128)
    private String uploadId;

    @Schema(description = "桶名称")
    @Column(name = "bucket_name", length = 128)
    private String bucketName;

    @Schema(description = "文件唯一标识（md5）")
    @Column(name = "identifier", length = 64, nullable = false)
    @NotBlank
    private String identifier;

    @Schema(description = "文件名")
    @Column(name = "file_name", length = 512)
    @NotBlank
    private String fileName;

    @Schema(description = "文件类型")
    @Column(name = "file_type", length = 128)
    private String fileType;

    @Schema(description = "文件的key")
    @Column(name = "object_key", length = 512)
    private String objectKey;

    @Schema(description = "文件类型")
    @Column(name = "content_type", length = 128)
    private String contentType;

    @Schema(description = "文件后缀")
    @Column(name = "suffix", length = 10)
    private String suffix;

    @Schema(description = "文件大小")
    @Column(name = "file_size")
    private Long fileSize;

    @Schema(description = "每个分片大小")
    @Column(name = "part_size")
    private Long partSize;

    @Schema(description = "分片数量")
    @Column(name = "part_num")
    @NotNull
    @Min(1)
    private Integer partNum;

    @Schema(description = "是否已完成上传")
    @Column(name = "is_finish")
    @ColumnDefault("0")
    private Integer isFinish;

    @Schema(description = "病毒扫描状态：PENDING/SCANNING/PASSED/INFECTED/FAILED，null=未开启扫描/历史数据")
    @Column(name = "scan_status", length = 16)
    private String scanStatus;

    @Schema(description = "创建时间（插入时自动填充）")
    @CreationTimestamp
    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;

}
