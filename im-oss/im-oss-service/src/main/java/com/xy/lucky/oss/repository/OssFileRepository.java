package com.xy.lucky.oss.repository;

import com.xy.lucky.oss.domain.po.OssFilePo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OssFileRepository extends JpaRepository<OssFilePo, String> {

    /**
     * 属主维度定位文件（对象级授权的核心）：调用者只能查到自己属主下的记录，
     * 天然杜绝「凭 identifier 读他人文件」的 IDOR。
     */
    Optional<OssFilePo> findByOwnerIdAndIdentifier(String ownerId, String identifier);

    /** 通过全局唯一的物理对象键定位文件行（扫描链路回写状态用，与属主无关）。 */
    Optional<OssFilePo> findByBucketNameAndObjectKey(String bucketName, String objectKey);

    /**
     * 按 identifier 取任意一条匹配（identifier 已非唯一：唯一键为 (owner_id, identifier)）。
     * 供媒体/头像等无属主上下文的旁路做尽力而为的元数据回填，不用于对象级授权。
     */
    Optional<OssFilePo> findFirstByIdentifierOrderByCreateTimeAsc(String identifier);

    long deleteByOwnerIdAndIdentifier(String ownerId, String identifier);

    List<OssFilePo> findTop200ByIsFinishAndCreateTimeBeforeOrderByCreateTimeAsc(Integer isFinish, LocalDateTime createTime);

    List<OssFilePo> findTop100ByIsFinishAndScanStatusInAndCreateTimeBefore(
            Integer isFinish, Collection<String> scanStatus, LocalDateTime createTime);
}
