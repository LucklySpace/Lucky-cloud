package com.xy.lucky.oss.scan;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.domain.po.OssScanTaskPo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.enums.ScanStatus;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.repository.OssScanTaskRepository;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileScanServiceTest {

    private static final String ID = "md5";
    private static final String EVENT = "evt-1";
    private static final String TASK_ID = "task-1";
    private static final String BUCKET = "2026-image";
    private static final String OBJECT = "2026/07/25/OBJ.bin";

    @Mock
    private VirusScanProperties properties;
    @Mock
    private VirusScanner virusScanner;
    @Mock
    private OssUtils ossUtils;
    @Mock
    private OssFileRepository ossFileRepository;
    @Mock
    private OssScanTaskRepository scanTaskRepository;
    @Mock
    private RedisUtils redisUtils;
    @Mock
    private Executor scanExecutor;

    private FileScanService service;

    @BeforeEach
    void setUp() {
        service = new FileScanService();
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "virusScanner", virusScanner);
        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
        ReflectionTestUtils.setField(service, "ossFileRepository", ossFileRepository);
        ReflectionTestUtils.setField(service, "scanTaskRepository", scanTaskRepository);
        ReflectionTestUtils.setField(service, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(service, "scanExecutor", scanExecutor);
    }

    // ---------- initialStatusForMerge / submit ----------

    @Test
    void initialStatusForMergeReflectsEnablement() {
        when(properties.isEnabled()).thenReturn(false);
        assertThat(service.initialStatusForMerge()).isEqualTo(ScanStatus.PASSED);

        when(properties.isEnabled()).thenReturn(true);
        assertThat(service.initialStatusForMerge()).isEqualTo(ScanStatus.PENDING);
    }

    @Test
    void submitIsNoOpWhenDisabled() {
        when(properties.isEnabled()).thenReturn(false);
        service.submit(file(ScanStatus.PENDING));
        verify(scanTaskRepository, never()).save(any());
        verify(scanExecutor, never()).execute(any());
    }

    @Test
    void submitCreatesTaskAndDispatchesWhenEnabled() {
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(eq(BUCKET), eq(OBJECT), any())).thenReturn(false);

        service.submit(file(ScanStatus.PENDING));

        verify(scanTaskRepository).save(any(OssScanTaskPo.class));
        verify(scanExecutor).execute(any());
    }

    @Test
    void submitSkipsWhenActiveTaskExists() {
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(eq(BUCKET), eq(OBJECT), any())).thenReturn(true);

        service.submit(file(ScanStatus.PENDING));

        verify(scanTaskRepository, never()).save(any());
        verify(scanExecutor, never()).execute(any());
    }

    @Test
    void submitDedupesByObjectKeyNotIdentifierSoAnotherOwnerCopyStillGetsTask() {
        // 同 md5 的另一属主副本落在不同对象键上：即使该 identifier 已有任务，也必须各自建档
        OssFilePo otherCopy = file(ScanStatus.PENDING);
        otherCopy.setObjectKey("2026/07/25/OTHER.bin");
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(eq(BUCKET), eq("2026/07/25/OTHER.bin"), any()))
                .thenReturn(false);

        service.submit(otherCopy);

        ArgumentCaptor<OssScanTaskPo> captor = ArgumentCaptor.forClass(OssScanTaskPo.class);
        verify(scanTaskRepository).save(captor.capture());
        assertThat(captor.getValue().getObjectKey()).isEqualTo("2026/07/25/OTHER.bin");
        assertThat(captor.getValue().getIdentifier()).isEqualTo(ID);
    }

    // ---------- recoverStuckScans ----------

    @Test
    void recoverBackfillsTaskForFinishedPendingFileWithoutActiveTask() {
        OssFilePo orphaned = file(ScanStatus.PENDING);
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getRecoveryStuckSeconds()).thenReturn(300L);
        when(redisUtils.setIfAbsent(eq("im:oss:scan:recovery:lock"), eq("1"), eq(55L))).thenReturn(true);
        when(scanTaskRepository.findTop100ByScanStatusInAndUpdateTimeBeforeOrderByUpdateTimeAsc(any(), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(ossFileRepository.findTop100ByIsFinishAndScanStatusInAndCreateTimeBefore(
                eq(BoolEnum.YES), any(), any(LocalDateTime.class))).thenReturn(List.of(orphaned));
        when(scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(eq(BUCKET), eq(OBJECT), any())).thenReturn(false);

        service.recoverStuckScans();

        // 文件维度回填：无活跃任务的 PENDING 文件被补建任务并触发执行
        verify(scanTaskRepository).save(any(OssScanTaskPo.class));
        verify(scanExecutor).execute(any());
        verify(redisUtils).del("im:oss:scan:recovery:lock");
    }

    @Test
    void recoverSkipsBackfillWhenFileAlreadyHasActiveTask() {
        OssFilePo tracked = file(ScanStatus.PENDING);
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getRecoveryStuckSeconds()).thenReturn(300L);
        when(redisUtils.setIfAbsent(eq("im:oss:scan:recovery:lock"), eq("1"), eq(55L))).thenReturn(true);
        when(scanTaskRepository.findTop100ByScanStatusInAndUpdateTimeBeforeOrderByUpdateTimeAsc(any(), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(ossFileRepository.findTop100ByIsFinishAndScanStatusInAndCreateTimeBefore(
                eq(BoolEnum.YES), any(), any(LocalDateTime.class))).thenReturn(List.of(tracked));
        when(scanTaskRepository.existsByBucketNameAndObjectKeyAndScanStatusIn(eq(BUCKET), eq(OBJECT), any())).thenReturn(true);

        service.recoverStuckScans();

        verify(scanTaskRepository, never()).save(any());
    }

    // ---------- runTask: claim + scan + apply ----------

    @Test
    void runTaskMarksPassedWhenClean() {
        OssScanTaskPo task = pendingTask();
        OssFilePo file = file(ScanStatus.PENDING);
        stubClaim(task);
        stubFile(file);
        stubScan(VirusScanResult.clean("clamav"));

        service.runTask(EVENT);

        assertThat(file.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
        verify(ossFileRepository).save(file);
        verify(scanTaskRepository).save(task);
        verify(ossUtils, never()).deleteObjectQuietly(anyString(), anyString());
    }

    @Test
    void runTaskQuarantinesAndDeletesWhenInfected() {
        OssScanTaskPo task = pendingTask();
        OssFilePo file = file(ScanStatus.PENDING);
        stubClaim(task);
        stubFile(file);
        stubScan(VirusScanResult.infected("clamav", "Eicar-Test-Signature"));

        service.runTask(EVENT);

        assertThat(file.getScanStatus()).isEqualTo(ScanStatus.INFECTED.name());
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.INFECTED.name());
        assertThat(task.getSignature()).isEqualTo("Eicar-Test-Signature");
        verify(ossUtils).deleteObjectQuietly(BUCKET, OBJECT);
    }

    @Test
    void runTaskRequeuesOnScannerErrorWithinRetryBudget() {
        OssScanTaskPo task = pendingTask(); // retryCount = 0
        OssFilePo file = file(ScanStatus.PENDING);
        stubClaim(task);
        stubFile(file);
        stubScan(VirusScanResult.error("clamav", "clamd unreachable"));
        when(properties.isFailClosed()).thenReturn(true);
        when(properties.getMaxRetries()).thenReturn(2);

        service.runTask(EVENT);

        // 预算内：任务回到 PENDING 且重试计数+1，文件仍被拦截（不写终态）
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.PENDING.name());
        assertThat(task.getRetryCount()).isEqualTo(1);
        verify(ossFileRepository, never()).save(any());
    }

    @Test
    void runTaskFailsWhenRetriesExhaustedAndFailClosed() {
        OssScanTaskPo task = pendingTask();
        task.setRetryCount(2);
        OssFilePo file = file(ScanStatus.PENDING);
        stubClaim(task);
        stubFile(file);
        stubScan(VirusScanResult.error("clamav", "clamd unreachable"));
        when(properties.isFailClosed()).thenReturn(true);
        when(properties.getMaxRetries()).thenReturn(2);

        service.runTask(EVENT);

        assertThat(file.getScanStatus()).isEqualTo(ScanStatus.FAILED.name());
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.FAILED.name());
    }

    @Test
    void runTaskPassesOnScannerErrorWhenFailOpen() {
        OssScanTaskPo task = pendingTask();
        OssFilePo file = file(ScanStatus.PENDING);
        stubClaim(task);
        stubFile(file);
        stubScan(VirusScanResult.error("clamav", "clamd unreachable"));
        when(properties.isFailClosed()).thenReturn(false);

        service.runTask(EVENT);

        assertThat(file.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
    }

    @Test
    void runTaskSkipsWhenClaimLostToAnotherInstance() {
        OssScanTaskPo task = pendingTask();
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.findByEventId(EVENT)).thenReturn(Optional.of(task));
        when(scanTaskRepository.compareAndClaim(eq(TASK_ID), eq(ScanStatus.PENDING.name()),
                eq(ScanStatus.SCANNING.name()), anyString(), any(LocalDateTime.class))).thenReturn(0);

        service.runTask(EVENT);

        verify(ossFileRepository, never()).findByBucketNameAndObjectKey(anyString(), anyString());
        verify(ossUtils, never()).readObject(anyString(), anyString(), any());
    }

    @Test
    void runTaskIsIdempotentWhenTaskAlreadyResolved() {
        OssScanTaskPo task = pendingTask();
        task.setScanStatus(ScanStatus.PASSED.name());
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.findByEventId(EVENT)).thenReturn(Optional.of(task));

        service.runTask(EVENT);

        verify(scanTaskRepository, never()).compareAndClaim(anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void runTaskReconcilesWithoutRescanWhenFileAlreadyTerminal() {
        OssScanTaskPo task = pendingTask();
        OssFilePo file = file(ScanStatus.PASSED); // 崩溃恢复：文件已决
        stubClaim(task);
        stubFile(file);

        service.runTask(EVENT);

        // 据文件终态对齐任务，不再重复扫描、不改文件
        assertThat(task.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
        verify(ossUtils, never()).readObject(anyString(), anyString(), any());
        verify(ossFileRepository, never()).save(any());
        verify(scanTaskRepository).save(task);
    }

    // ---------- helpers ----------

    private void stubClaim(OssScanTaskPo task) {
        when(properties.isEnabled()).thenReturn(true);
        when(scanTaskRepository.findByEventId(EVENT)).thenReturn(Optional.of(task));
        when(scanTaskRepository.compareAndClaim(eq(TASK_ID), eq(ScanStatus.PENDING.name()),
                eq(ScanStatus.SCANNING.name()), anyString(), any(LocalDateTime.class))).thenReturn(1);
    }

    private void stubFile(OssFilePo file) {
        when(ossFileRepository.findByBucketNameAndObjectKey(BUCKET, OBJECT)).thenReturn(Optional.of(file));
    }

    private void stubScan(VirusScanResult result) {
        when(ossUtils.<VirusScanResult>readObject(eq(BUCKET), eq(OBJECT), any())).thenReturn(result);
    }

    private OssScanTaskPo pendingTask() {
        return OssScanTaskPo.builder()
                .id(TASK_ID)
                .eventId(EVENT)
                .identifier(ID)
                .bucketName(BUCKET)
                .objectKey(OBJECT)
                .scanStatus(ScanStatus.PENDING.name())
                .retryCount(0)
                .build();
    }

    private OssFilePo file(ScanStatus scanStatus) {
        return OssFilePo.builder()
                .identifier(ID)
                .bucketName(BUCKET)
                .objectKey(OBJECT)
                .isFinish(BoolEnum.YES)
                .scanStatus(scanStatus == null ? null : scanStatus.name())
                .build();
    }
}
