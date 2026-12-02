package com.xy.lucky.live.persistence;

import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.live.util.BestEffortExecutor;
import com.xy.lucky.live.util.LiveIds;
import com.xy.lucky.rpc.api.database.call.ImCallRecordDubboService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 通话记录归档：把 {@link CallSnapshot} 落到 im-database（Dubbo）。
 *
 * <p>严格不阻塞信令：归档在 {@link BestEffortExecutor} 的独立线程执行（脱离 Netty 事件循环），任何失败只告警、
 * 绝不影响通话信令。Dubbo 引用 {@code check=false}（见 yml），im-database 不可用时调用抛异常被此处吞掉，通话不受影响。</p>
 *
 * <p><b>按 roomId 幂等</b>：Redis {@code SETNX} 一次性去重——状态机 ENDED 与媒体房间空房归档、多实例群通话
 * 各实例各自空房，都可能对同一 roomId 归档多次；命中已归档即跳过落库。Redis 不可用 fail-open（宁可重复不可漏记）。</p>
 */
@Slf4j
@Component
public class CallRecordArchiver {

    /** 已归档标记键 {@code im:live:call:archived:{roomId}}。TODO 收口 im-starter-core RedisKeys（与 CallParticipantRegistry 同批）。 */
    static final String ARCHIVED_KEY_PREFIX = "im:live:call:archived:";
    /** 与参与者登记 TTL 一致（覆盖最长通话窗口）。房间号每通带 uuid（call-p2p/call-group-…-uuid），窗口内不会复用。 */
    private static final Duration ARCHIVED_TTL = Duration.ofHours(6);

    @DubboReference
    private ImCallRecordDubboService callRecordDubboService;

    private final StringRedisTemplate stringRedisTemplate;

    private final BestEffortExecutor worker = new BestEffortExecutor("im-live-cdr-archiver");

    public CallRecordArchiver(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 异步归档一通通话（按 roomId 幂等，见 {@link #tryMarkArchived}）。 */
    public void archive(CallSnapshot snapshot) {
        if (snapshot != null) {
            worker.submit(() -> doArchive(snapshot));
        }
    }

    /** 归档本体（包内可见供单测同步断言；生产仅经 {@link #archive} 异步调用）。 */
    void doArchive(CallSnapshot s) {
        if (!tryMarkArchived(s.roomId())) {
            log.info("通话记录已归档，跳过: event=live.call-record action=archive status=skipped roomId={} reason=duplicate",
                    s.roomId());
            return;
        }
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

    /** SETNX 抢占归档权：true=本次首归档；false=已归档过。Redis 异常 fail-open 返回 true。 */
    private boolean tryMarkArchived(String roomId) {
        try {
            Boolean first = stringRedisTemplate.opsForValue()
                    .setIfAbsent(ARCHIVED_KEY_PREFIX + roomId, "1", ARCHIVED_TTL);
            return !Boolean.FALSE.equals(first);
        } catch (Exception e) {
            log.warn("归档去重标记失败，放行: event=live.call-record action=mark-archived status=degraded roomId={} reason={}",
                    roomId, e.getMessage());
            return true;
        }
    }

    @PreDestroy
    void shutdown() {
        worker.shutdown();
    }
}
