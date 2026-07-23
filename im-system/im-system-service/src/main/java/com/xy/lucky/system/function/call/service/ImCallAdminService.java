package com.xy.lucky.system.function.call.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.system.function.call.dto.CallRecordQuery;
import com.xy.lucky.system.function.call.mapper.ImCallParticipantAdminMapper;
import com.xy.lucky.system.function.call.mapper.ImCallRecordAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ImCallAdminService {

    private final ImCallRecordAdminMapper callRecordMapper;
    private final ImCallParticipantAdminMapper callParticipantMapper;

    public Page<ImCallRecordPo> pageCalls(CallRecordQuery query) {
        QueryWrapper<ImCallRecordPo> wrapper = new QueryWrapper<ImCallRecordPo>()
                .eq(query.roomId() != null, "room_id", query.roomId())
                .eq(query.chatType() != null, "chat_type", query.chatType())
                .eq(query.status() != null, "status", query.status())
                .orderByDesc("start_time");
        return AdminPageSupport.page(callRecordMapper, wrapper, query);
    }

    public Page<ImCallParticipantPo> pageParticipants(CallRecordQuery query) {
        QueryWrapper<ImCallParticipantPo> wrapper = new QueryWrapper<ImCallParticipantPo>()
                .eq(query.roomId() != null, "room_id", query.roomId())
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByDesc("join_time");
        return AdminPageSupport.page(callParticipantMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteCall(Long id) {
        return callRecordMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteCalls(List<Long> ids) {
        return callRecordMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteParticipant(Long id) {
        return callParticipantMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteParticipants(List<Long> ids) {
        return callParticipantMapper.deleteBatchIds(ids) > 0;
    }
}
