package com.xy.lucky.oss.scan;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.domain.po.OssScanTaskPo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.enums.ScanStatus;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.repository.OssScanTaskRepository;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * 文件病毒扫描编排（分布式任务台账模型，对齐文档「防毒」：隔离上传 + 异步扫描 + 结果幂等 + 故障恢复）。
 * <p>
 * 以 {@code im_oss_scan_task} 为权威任务台账，文件表 {@code scan_status} 为消费门控的反范式快照：
 * <ul>
 *   <li><b>隔离</b>：合并后文件即为 PENDING（不可下载/秒传），扫描通过才放行——把「可写入」与「可消费」拆开；</li>
 *   <li><b>分布式安全</b>：多实例通过对任务行的原子条件更新（{@code compareAndClaim}）独占领取，无需外部锁；</li>
 *   <li><b>幂等</b>：{@code event_id} 唯一 + 只在 PENDING→SCANNING 领取成功后执行，至少一次投递安全；</li>
 *   <li><b>有界重试</b>：扫描器错误在失败关闭下重试至上限再判 FAILED；</li>
 *   <li><b>故障恢复</b>：定时重认领疑似宕机（SCANNING 超时）的任务并重跑，且据文件终态避免重复扫描/误降级。</li>
 * </ul>
 * 主链路只建任务并异步触发，扫描在独立线程池执行，不阻塞上传接口。
 */
@Slf4j
@Service
public class FileScanService {

    private static final String FILE_CACHE_KEY_PREFIX = "im:oss:file:";
    private static final String RECOVERY_LOCK_KEY = "im:oss:scan:recovery:lock";
    private static final int RECOVERY_LOCK_SECONDS = 55;
    private static final String RECOVERY_NODE = "recovery";
    private static final String NODE_ID = computeNodeId();
    /** 未终态任务状态集合（建档去重 / 恢复扫描共用）。 */
    private static final List<String> ACTIVE_STATES = List.of(ScanStatus.PENDING.name(), ScanStatus.SCANNING.name());

    @Resource
    private VirusScanProperties properties;

    @Resource
    private VirusScanner virusScanner;

    @Resource
    private OssUtils ossUtils;

    @Resource
    private OssFileRepository ossFileRepository;

    @Resource
    private OssScanTaskRepository scanTaskRepository;

    @Resource
    private RedisUtils redisUtils;

    @Resource(name = "asyncServiceExecutor")
    private Executor scanExecutor;

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    /**
     * 合并完成时文件应落库的初始扫描状态：开启扫描则待扫（PENDING），否则直接可用（PASSED）。
     */
    public ScanStatus initialStatusForMerge() {
        return properties.isEnabled() ? ScanStatus.PENDING : ScanStatus.PASSED;
    }

    /**
     * 为已合并文件建立扫描任务并异步触发（未开启扫描时为空操作）。已有未终态任务则不重复建档（幂等）。
     *
     * @param ossFilePo 已合并的文件记录
     */
    public void submit(OssFilePo ossFilePo) {
        if (!properties.isEnabled() || ossFilePo == null) {
            return;
        }
        String identifier = ossFilePo.getIdentifier();
        // 去重键为全局唯一的物理对象键（identifier 在多属主下可重复，同 md5 的另一副本必须各自建档）
        if (scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(
                ossFilePo.getBucketName(), ossFilePo.getObjectKey(), ACTIVE_STATES)) {
            log.debug("扫描任务建档跳过: event=oss.virus_scan action=submit status=skipped identifier={} object={} reason=task_exists",
                    identifier, ossFilePo.getObjectKey());
            return;
        }
        OssScanTaskPo task = OssScanTaskPo.builder()
                .eventId(UUID.randomUUID().toString())
                .identifier(identifier)
                .bucketName(ossFilePo.getBucketName())
                .objectKey(ossFilePo.getObjectKey())
                .scanStatus(ScanStatus.PENDING.name())
                .retryCount(0)
                .build();
        scanTaskRepository.save(task);
        String eventId = task.getEventId();
        scanExecutor.execute(() -> runTask(eventId));
    }

    /**
     * 领取并执行一次扫描任务（包可见，供恢复流程与测试直接调用；对外经 {@link #submit} 异步触发）。
     *
     * @param eventId 任务幂等事件id
     */
    void runTask(String eventId) {
        if (!properties.isEnabled() || !StringUtils.hasText(eventId)) {
            return;
        }
        OssScanTaskPo task = scanTaskRepository.findByEventId(eventId).orElse(null);
        if (task == null || !ScanStatus.PENDING.name().equals(task.getScanStatus())) {
            return; // 不存在或非可领取态：幂等跳过
        }
        // 原子领取：仅一个实例能把 PENDING 置为 SCANNING
        int claimed = scanTaskRepository.compareAndClaim(
                task.getId(), ScanStatus.PENDING.name(), ScanStatus.SCANNING.name(), NODE_ID, LocalDateTime.now());
        if (claimed == 0) {
            log.debug("扫描任务领取跳过: event=oss.virus_scan action=claim status=skipped eventId={} reason=claimed_by_other",
                    eventId);
            return;
        }
        OssScanTaskPo claimedTask = scanTaskRepository.findByEventId(eventId).orElse(null);
        if (claimedTask == null) {
            return;
        }
        try {
            executeScanAndApply(claimedTask);
        } catch (Exception e) {
            log.warn("扫描任务执行异常: event=oss.virus_scan action=execute status=failed eventId={} reason={}",
                    eventId, e.getMessage(), e);
            applyResult(claimedTask, null, VirusScanResult.error("system", e.getMessage()));
        }
    }

    /**
     * 定时恢复（多实例下 Redis 锁选主）：
     * <ol>
     *   <li>任务维度：重认领疑似宕机（SCANNING 长时间无更新）的任务并重跑积压的 PENDING 任务；</li>
     *   <li>文件维度：已合并且长期停留 PENDING/SCANNING 却没有任何未终态任务的文件（如落库后建档前崩溃、
     *       任务行被清理），补建任务，避免文件永久卡在不可消费态。</li>
     * </ol>
     */
    @Scheduled(fixedDelay = 60000, initialDelay = 120000)
    public void recoverStuckScans() {
        if (!properties.isEnabled()) {
            return;
        }
        if (!redisUtils.setIfAbsent(RECOVERY_LOCK_KEY, "1", RECOVERY_LOCK_SECONDS)) {
            return;
        }
        try {
            LocalDateTime deadline = LocalDateTime.now().minusSeconds(Math.max(60, properties.getRecoveryStuckSeconds()));
            List<OssScanTaskPo> stuck = scanTaskRepository.findTop100ByScanStatusInAndUpdateTimeBeforeOrderByUpdateTimeAsc(
                    ACTIVE_STATES, deadline);
            for (OssScanTaskPo task : stuck) {
                // 疑似执行节点宕机：把 SCANNING 重认领回 PENDING，交由后续领取重跑
                if (ScanStatus.SCANNING.name().equals(task.getScanStatus())) {
                    scanTaskRepository.compareAndClaim(task.getId(), ScanStatus.SCANNING.name(),
                            ScanStatus.PENDING.name(), RECOVERY_NODE, LocalDateTime.now());
                }
                runTask(task.getEventId());
            }
            // 文件维度回填：submit 内部按 (bucket, object) 去重，已有未终态任务的文件自然跳过
            List<OssFilePo> orphaned = ossFileRepository.findTop100ByIsFinishAndScanStatusInAndCreateTimeBefore(
                    BoolEnum.YES, ACTIVE_STATES, deadline);
            for (OssFilePo file : orphaned) {
                submit(file);
            }
        } catch (Exception e) {
            log.warn("恢复卡住扫描任务失败: event=oss.virus_scan action=recover status=failed reason={}",
                    e.getMessage(), e);
        } finally {
            redisUtils.del(RECOVERY_LOCK_KEY);
        }
    }

    private void executeScanAndApply(OssScanTaskPo task) {
        // 按全局唯一的物理对象键定位文件行（identifier 已非唯一：改为 (owner_id, identifier) 维度）
        OssFilePo file = ossFileRepository.findByBucketNameAndObjectKey(task.getBucketName(), task.getObjectKey()).orElse(null);
        if (file == null || !BoolEnum.YES.equals(file.getIsFinish())) {
            finishTask(task, ScanStatus.FAILED, null, "文件不存在或未完成合并");
            return;
        }
        // 崩溃恢复：文件已决则据其终态对齐任务，避免重复扫描与把 INFECTED 误降级
        if (ScanStatus.isTerminal(file.getScanStatus())) {
            finishTask(task, ScanStatus.valueOf(file.getScanStatus()), file.getScanStatus().equals(ScanStatus.INFECTED.name()) ? task.getSignature() : null, "对齐文件终态");
            return;
        }
        applyResult(task, file, scan(task));
    }

    private void applyResult(OssScanTaskPo task, OssFilePo file, VirusScanResult result) {
        if (result.infected()) {
            log.warn("病毒扫描命中: event=oss.virus_scan action=apply-result status=infected identifier={} engine={} signature={}",
                    task.getIdentifier(), result.engine(), result.signature());
            ossUtils.deleteObjectQuietly(task.getBucketName(), task.getObjectKey());
            updateFileScanStatus(file, ScanStatus.INFECTED);
            finishTask(task, ScanStatus.INFECTED, result.signature(), null);
            return;
        }
        if (result.error()) {
            if (properties.isFailClosed()) {
                if (task.getRetryCount() < Math.max(0, properties.getMaxRetries())) {
                    log.warn("病毒扫描未决重试: event=oss.virus_scan action=retry status=pending retry={}/{} identifier={} detail={}",
                            task.getRetryCount() + 1, properties.getMaxRetries(), task.getIdentifier(), result.detail());
                    requeueTask(task, result.detail());
                } else {
                    log.warn("病毒扫描失败并拦截: event=oss.virus_scan action=apply-result status=failed identifier={} detail={}",
                            task.getIdentifier(), result.detail());
                    updateFileScanStatus(file, ScanStatus.FAILED);
                    finishTask(task, ScanStatus.FAILED, null, result.detail());
                }
            } else {
                log.warn("病毒扫描失败但放行: event=oss.virus_scan action=apply-result status=degraded identifier={} detail={}",
                        task.getIdentifier(), result.detail());
                updateFileScanStatus(file, ScanStatus.PASSED);
                finishTask(task, ScanStatus.PASSED, null, result.detail());
            }
            return;
        }
        updateFileScanStatus(file, ScanStatus.PASSED);
        finishTask(task, ScanStatus.PASSED, null, null);
    }

    private VirusScanResult scan(OssScanTaskPo task) {
        try {
            return ossUtils.readObject(task.getBucketName(), task.getObjectKey(),
                    (stream, size) -> virusScanner.scan(stream, size));
        } catch (Exception e) {
            log.warn("读取对象供扫描失败: event=oss.virus_scan action=read-object status=failed identifier={} reason={}",
                    task.getIdentifier(), e.getMessage(), e);
            return VirusScanResult.error("system", e.getMessage());
        }
    }

    /**
     * 更新文件的消费门控快照。先于任务终态写入：崩溃于两者之间时，文件已决，恢复流程据文件终态对齐任务。
     */
    private void updateFileScanStatus(OssFilePo file, ScanStatus status) {
        if (file == null) {
            return;
        }
        file.setScanStatus(status.name());
        ossFileRepository.save(file);
        // 逐出服务层缓存，键须与 OssFileServiceS3Impl 的 (owner, identifier) 方案一致，避免脏读扫描状态
        redisUtils.del(fileCacheKey(file));
    }

    private String fileCacheKey(OssFilePo file) {
        String owner = StringUtils.hasText(file.getOwnerId()) ? file.getOwnerId() : "-";
        return FILE_CACHE_KEY_PREFIX + owner + ":" + file.getIdentifier();
    }

    private void finishTask(OssScanTaskPo task, ScanStatus status, String signature, String failureReason) {
        task.setScanStatus(status.name());
        task.setSignature(signature);
        task.setFailureReason(failureReason);
        scanTaskRepository.save(task);
    }

    private void requeueTask(OssScanTaskPo task, String failureReason) {
        task.setScanStatus(ScanStatus.PENDING.name());
        task.setRetryCount(task.getRetryCount() + 1);
        task.setScannerNode(null);
        task.setFailureReason(failureReason);
        scanTaskRepository.save(task);
    }

    private static String computeNodeId() {
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            host = "unknown";
        }
        return host + ":" + UUID.randomUUID().toString().substring(0, 8);
    }
}
