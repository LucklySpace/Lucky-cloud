package com.xy.lucky.message.domain.mapper;

import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.LocalDateTime;

/**
 * 离线消息 PO 与领域记录映射。
 */
@Mapper(componentModel = "spring")
public interface OfflineMessageMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", source = "userId")
    @Mapping(target = "messageId", source = "messageId")
    @Mapping(target = "payload", source = "record.payload")
    @Mapping(target = "deliveryStatus", constant = "0")
    @Mapping(target = "lockToken", ignore = true)
    @Mapping(target = "lockedUntil", ignore = true)
    @Mapping(target = "attempts", constant = "0")
    @Mapping(target = "lastError", ignore = true)
    @Mapping(target = "createdTime", source = "createdTime")
    @Mapping(target = "expireTime", source = "expireTime")
    ImOfflineMessagePo toPo(Long userId, Long messageId, OfflineMessageRecord record,
                            LocalDateTime createdTime, LocalDateTime expireTime);

    @Mapping(target = "offlineId", source = "id")
    @Mapping(target = "messageId", source = "messageId")
    @Mapping(target = "payload", expression = "java(String.valueOf(po.getPayload()))")
    @Mapping(target = "lockToken", source = "lockToken")
    OfflineMessageRecord toRecord(ImOfflineMessagePo po);
}
