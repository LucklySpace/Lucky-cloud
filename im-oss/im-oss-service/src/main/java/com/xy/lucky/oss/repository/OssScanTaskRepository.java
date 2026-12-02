package com.xy.lucky.oss.repository;

import com.xy.lucky.oss.domain.po.OssScanTaskPo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OssScanTaskRepository extends JpaRepository<OssScanTaskPo, String> {

    Optional<OssScanTaskPo> findByEventId(String eventId);

    /**
     * 按物理对象键判定是否已有未终态任务：identifier 已非唯一（(owner_id, identifier) 各有副本行），
     * 建档去重必须以全局唯一的 (bucket_name, object_key) 为准，否则同 md5 的另一属主副本会被漏扫。
     */
    boolean existsByBucketNameAndObjectKeyAndScanStatusIn(String bucketName, String objectKey, Collection<String> scanStatus);

    List<OssScanTaskPo> findTop100ByScanStatusInAndUpdateTimeBeforeOrderByUpdateTimeAsc(
            Collection<String> scanStatus, LocalDateTime updateTime);

    /**
     * 原子条件领取：仅当任务当前处于 {@code from} 状态时，才置为 {@code to} 并记录领取节点。
     * 多实例并发下只有一个节点能使受影响行数为 1，从而独占执行，无需外部分布式锁。
     * 同一方法也用于把节点疑似宕机的 SCANNING 任务重认领回 PENDING。
     *
     * @return 受影响行数（1=领取成功，0=已被他人推进）
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update OssScanTaskPo t set t.scanStatus = :to, t.scannerNode = :node, t.updateTime = :now "
            + "where t.id = :id and t.scanStatus = :from")
    int compareAndClaim(@Param("id") String id,
                        @Param("from") String from,
                        @Param("to") String to,
                        @Param("node") String node,
                        @Param("now") LocalDateTime now);
}
