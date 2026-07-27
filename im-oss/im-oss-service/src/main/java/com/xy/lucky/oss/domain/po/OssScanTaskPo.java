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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * 病毒扫描任务台账。
 * <p>
 * 作为分布式环境下扫描的<strong>权威记录与审计</strong>：一次扫描触发对应一行，记录领取节点、重试次数、
 * 结果与失败原因；文件表 {@code im_oss_file.scan_status} 仅是供下载/秒传热路径 O(1) 判定的反范式快照。
 * 多实例通过对本表的原子条件更新领取任务（见 {@code OssScanTaskRepository.compareAndClaim}），
 * {@code event_id} 唯一保证结果回写幂等（至少一次投递安全）。
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "病毒扫描任务")
@Entity
@Table(name = "im_oss_scan_task", indexes = {
        @Index(name = "uk_im_oss_scan_task_event_id", columnList = "event_id", unique = true),
        @Index(name = "idx_im_oss_scan_task_identifier", columnList = "identifier"),
        @Index(name = "idx_im_oss_scan_task_status_time", columnList = "scan_status,update_time")
})
public class OssScanTaskPo {

    @Schema(description = "id")
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Schema(description = "幂等事件id（唯一）")
    @Column(name = "event_id", length = 64, nullable = false)
    private String eventId;

    @Schema(description = "文件唯一标识（md5），关联 im_oss_file.identifier")
    @Column(name = "identifier", length = 64, nullable = false)
    private String identifier;

    @Schema(description = "扫描目标桶（冗余，便于审计与文件删除后回溯）")
    @Column(name = "bucket_name", length = 128)
    private String bucketName;

    @Schema(description = "扫描目标对象键（冗余）")
    @Column(name = "object_key", length = 512)
    private String objectKey;

    @Schema(description = "任务状态：PENDING/SCANNING/PASSED/INFECTED/FAILED")
    @Column(name = "scan_status", length = 16, nullable = false)
    private String scanStatus;

    @Schema(description = "命中的威胁特征名")
    @Column(name = "signature", length = 255)
    private String signature;

    @Schema(description = "已重试次数")
    @Column(name = "retry_count", nullable = false)
    @ColumnDefault("0")
    private Integer retryCount;

    @Schema(description = "领取并执行的节点标识")
    @Column(name = "scanner_node", length = 128)
    private String scannerNode;

    @Schema(description = "失败原因")
    @Column(name = "failure_reason", length = 512)
    private String failureReason;

    @Schema(description = "创建时间")
    @CreationTimestamp
    @Column(name = "create_time", nullable = false, updatable = false)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @UpdateTimestamp
    @Column(name = "update_time", nullable = false)
    private LocalDateTime updateTime;
}
