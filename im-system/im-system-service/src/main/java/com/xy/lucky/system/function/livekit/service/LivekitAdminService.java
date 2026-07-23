package com.xy.lucky.system.function.livekit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.livekit.domain.ImLivekitRoomPo;
import com.xy.lucky.system.function.livekit.dto.LivekitRoomQuery;
import com.xy.lucky.system.function.livekit.mapper.ImLivekitRoomAdminMapper;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LivekitAdminService {
    private final ImLivekitRoomAdminMapper roomMapper;

    public Page<ImLivekitRoomPo> pageRooms(LivekitRoomQuery query) {
        QueryWrapper<ImLivekitRoomPo> wrapper = new QueryWrapper<ImLivekitRoomPo>()
                .eq("deleted", false)
                .eq(query.roomType() != null, "room_type", query.roomType())
                .eq(query.roomStatus() != null, "room_status", query.roomStatus())
                .eq(query.recordingStatus() != null, "recording_status", query.recordingStatus())
                .orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "room_name", "room_sid");
        return AdminPageSupport.page(roomMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveRoom(ImLivekitRoomPo request) {
        LocalDateTime now = LocalDateTime.now();
        request.setUpdateTime(now);
        if (request.getId() == null) {
            request.setCreateTime(now);
            request.setDeleted(false);
            return roomMapper.insert(request) > 0;
        }
        return roomMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteRoom(Long id) {
        ImLivekitRoomPo po = roomMapper.selectById(id);
        if (po == null) return false;
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return roomMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteRooms(List<Long> ids) {
        List<ImLivekitRoomPo> records = roomMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            roomMapper.updateById(record);
        });
        return !records.isEmpty();
    }
}
