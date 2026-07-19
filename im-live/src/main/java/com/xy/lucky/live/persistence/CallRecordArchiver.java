package com.xy.lucky.live.persistence;

import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.rpc.api.database.call.ImCallRecordDubboService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 通话记录归档：把 {@link CallSnapshot} 落到 im-database（Dubbo）。
 *
 * <p>严格不阻塞信令：归档在独立单线程池执行（脱离 Netty 事件循环），任何失败只告警、
 * 绝不影响通话信令。Dubbo 引用 {@code check=false}（见 yml），im-database 不可用时
 * 调用抛异常被此处吞掉，通话不受影响。</p>
 */
@Slf4j
@Component
public class CallRecordArchiver {

    @DubboReference
    private ImCallRecordDubboService callRecordDubboService;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(daemon("im-live-cdr-archiver"));

    /** 异步归档一通通话（幂等由调用方保证：每通结束调一次）。 */
    public void archive(CallSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        try {
            executor.submit(() -> doArchive(snapshot));
        } catch (Exception e) {
            log.warn("提交通话记录归档任务失败: roomId={}", snapshot.roomId(), e);
        }
    }

    private void doArchive(CallSnapshot s) {
        try {
            ImCallRecordPo record = new ImCallRecordPo()
                    .setRoomId(s.roomId())
                    .setProvider(s.provider())
                    .setChatType(s.chatType())
                    .setInitiatorId(parseLong(s.initiatorId()))
                    .setParticipantIds(s.participantIds())
                    .setParticipantCount(s.peakParticipantCount())
                    .setStartTime(s.startTime())
                    .setEndTime(s.endTime())
                    .setDurationSec(s.durationSec())
                    .setStatus(s.status());

            List<ImCallParticipantPo> participants = new ArrayList<>();
            for (CallSnapshot.Participant p : s.participants()) {
                Long uid = parseLong(p.userId());
                if (uid == null) {
                    continue; // 非数值 userId 跳过明细，不影响 CDR
                }
                participants.add(new ImCallParticipantPo()
                        .setRoomId(s.roomId())
                        .setUserId(uid)
                        .setJoinTime(p.joinTime())
                        .setLeaveTime(p.leaveTime())
                        .setDurationSec(p.durationSec())
                        .setLeaveReason(p.leaveReason()));
            }

            Long id = callRecordDubboService.saveCallWithParticipants(record, participants);
            log.info("通话记录已归档: id={}, roomId={}, status={}, durationSec={}, peak={}",
                    id, s.roomId(), s.status(), s.durationSec(), s.peakParticipantCount());
        } catch (Exception e) {
            // 落库失败只告警，不影响信令（表缺失/im-database 不可用等）
            log.warn("通话记录归档失败（不影响通话）: roomId={}, err={}", s.roomId(), e.getMessage());
        }
    }

    private Long parseLong(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ThreadFactory daemon(String name) {
        return runnable -> {
            Thread t = new Thread(runnable, name);
            t.setDaemon(true);
            return t;
        };
    }

    @PreDestroy
    void shutdown() {
        // 排干队列再走：否则停机瞬间已提交未执行的 CDR 归档会被静默丢弃
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) {
                log.warn("停机 5s 内归档队列未清空，剩余任务将丢失");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
