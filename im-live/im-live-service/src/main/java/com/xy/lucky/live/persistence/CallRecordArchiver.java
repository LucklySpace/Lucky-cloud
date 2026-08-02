package com.xy.lucky.live.persistence;

import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.live.util.BestEffortExecutor;
import com.xy.lucky.live.util.LiveIds;
import com.xy.lucky.rpc.api.database.call.ImCallRecordDubboService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 通话记录归档：把 {@link CallSnapshot} 落到 im-database（Dubbo）。
 *
 * <p>严格不阻塞信令：归档在 {@link BestEffortExecutor} 的独立线程执行（脱离 Netty 事件循环），任何失败只告警、
 * 绝不影响通话信令。Dubbo 引用 {@code check=false}（见 yml），im-database 不可用时调用抛异常被此处吞掉，通话不受影响。</p>
 */
@Slf4j
@Component
public class CallRecordArchiver {

    @DubboReference
    private ImCallRecordDubboService callRecordDubboService;

    private final BestEffortExecutor worker = new BestEffortExecutor("im-live-cdr-archiver");

    /** 异步归档一通通话（幂等由调用方保证：每通结束调一次）。 */
    public void archive(CallSnapshot snapshot) {
        if (snapshot != null) {
            worker.submit(() -> doArchive(snapshot));
        }
    }

    private void doArchive(CallSnapshot s) {
        try {
            ImCallRecordPo record = new ImCallRecordPo()
                    .setRoomId(s.roomId())
                    .setProvider(s.provider())
                    .setChatType(s.chatType())
                    .setInitiatorId(LiveIds.parseLongOrNull(s.initiatorId()))
                    .setParticipantIds(s.participantIds())
                    .setParticipantCount(s.peakParticipantCount())
                    .setStartTime(s.startTime())
                    .setEndTime(s.endTime())
                    .setDurationSec(s.durationSec())
                    .setStatus(s.status());

            List<ImCallParticipantPo> participants = new ArrayList<>();
            for (CallSnapshot.Participant p : s.participants()) {
                Long uid = LiveIds.parseLongOrNull(p.userId());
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
            log.info("通话记录归档完成: event=live.call-record action=archive status=success id={} roomId={} callStatus={} durationSec={} peakParticipantCount={}",
                    id, s.roomId(), s.status(), s.durationSec(), s.peakParticipantCount());
        } catch (Exception e) {
            // 落库失败只告警，不影响信令（表缺失/im-database 不可用等）
            log.warn("通话记录归档失败: event=live.call-record action=archive status=degraded roomId={} reason={}",
                    s.roomId(), e.getMessage(), e);
        }
    }

    @PreDestroy
    void shutdown() {
        worker.shutdown();
    }
}
