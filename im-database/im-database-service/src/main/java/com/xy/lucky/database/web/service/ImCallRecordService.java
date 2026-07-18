package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImCallParticipantPoMapper;
import com.xy.lucky.database.web.mapper.ImCallRecordPoMapper;
import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.rpc.api.database.call.ImCallRecordDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;

/**
 * 通话记录持久化实现（Dubbo 提供方）。CDR 与参与者明细在同一事务落库，避免部分成功。
 */
@Slf4j
@DubboService
public class ImCallRecordService extends ServiceImpl<ImCallRecordPoMapper, ImCallRecordPo>
        implements ImCallRecordDubboService {

    @Autowired
    private ImCallParticipantPoMapper participantMapper;

    @Override
    public Long saveCallRecord(ImCallRecordPo record) {
        if (record == null) {
            return null;
        }
        save(record);
        return record.getId();
    }

    @Override
    public Boolean saveParticipants(List<ImCallParticipantPo> participants) {
        if (CollectionUtils.isEmpty(participants)) {
            return Boolean.TRUE;
        }
        for (ImCallParticipantPo participant : participants) {
            participantMapper.insert(participant);
        }
        return Boolean.TRUE;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveCallWithParticipants(ImCallRecordPo record, List<ImCallParticipantPo> participants) {
        if (record == null) {
            return null;
        }
        save(record);
        Long callRecordId = record.getId();
        if (!CollectionUtils.isEmpty(participants)) {
            for (ImCallParticipantPo participant : participants) {
                participant.setCallRecordId(callRecordId);
                participantMapper.insert(participant);
            }
        }
        log.info("通话记录已落库: id={}, roomId={}, participants={}",
                callRecordId, record.getRoomId(), participants == null ? 0 : participants.size());
        return callRecordId;
    }
}
