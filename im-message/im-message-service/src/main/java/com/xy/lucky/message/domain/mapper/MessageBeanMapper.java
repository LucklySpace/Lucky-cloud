package com.xy.lucky.message.domain.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.ImMessagePo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * 消息实体映射器。
 * 统一面向新 `im_message` 表，避免继续依赖已删除的单聊/群聊旧表 PO。
 */
@Mapper(componentModel = "spring")
public interface MessageBeanMapper {

    ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * 单聊消息映射为统一消息表 PO。
     */
    @Mappings({
            @Mapping(source = "fromId", target = "fromUserId", qualifiedByName = "stringToLong"),
            @Mapping(source = "messageId", target = "messageId", qualifiedByName = "stringToLong"),
            @Mapping(source = "messageContentType", target = "messageType", qualifiedByName = "integerToShort"),
            @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "epochMilliToLocalDateTime"),
            @Mapping(source = "messageBody", target = "messageBody", qualifiedByName = "messageBodyToObject"),
            @Mapping(source = "extra", target = "ext", qualifiedByName = "mapToObject"),
            @Mapping(source = "messageTempId", target = "clientMessageId"),
            @Mapping(source = "sequence", target = "sequence"),
            @Mapping(target = "sessionId", ignore = true),
            @Mapping(target = "replyToMessageId", ignore = true)
    })
    ImMessagePo toImSingleMessagePo(IMSingleMessage imSingleMessage);

    /**
     * 统一消息表 PO 转换为单聊消息对象。
     */
    @Mappings({
            @Mapping(source = "fromUserId", target = "fromId", qualifiedByName = "longToString"),
            @Mapping(source = "messageId", target = "messageId", qualifiedByName = "longToString"),
            @Mapping(source = "messageType", target = "messageContentType", qualifiedByName = "shortToInteger"),
            @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(source = "messageBody", target = "messageBody", qualifiedByName = "objectToMessageBody"),
            @Mapping(source = "ext", target = "extra", qualifiedByName = "objectToMap"),
            @Mapping(source = "clientMessageId", target = "messageTempId"),
            @Mapping(target = "readStatus", ignore = true),
            @Mapping(source = "sequence", target = "sequence"),
            @Mapping(target = "toId", ignore = true),
            @Mapping(target = "messageType", constant = "1000")
    })
    IMSingleMessage toIMSingleMessage(ImMessagePo imSingleMessagePo);

    /**
     * 群聊消息映射为统一消息表 PO。
     */
    @Mappings({
            @Mapping(source = "fromId", target = "fromUserId", qualifiedByName = "stringToLong"),
            @Mapping(source = "messageId", target = "messageId", qualifiedByName = "stringToLong"),
            @Mapping(source = "messageContentType", target = "messageType", qualifiedByName = "integerToShort"),
            @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "epochMilliToLocalDateTime"),
            @Mapping(source = "messageBody", target = "messageBody", qualifiedByName = "messageBodyToObject"),
            @Mapping(source = "extra", target = "ext", qualifiedByName = "mapToObject"),
            @Mapping(source = "messageTempId", target = "clientMessageId"),
            @Mapping(source = "sequence", target = "sequence"),
            @Mapping(target = "sessionId", ignore = true),
            @Mapping(target = "replyToMessageId", ignore = true)
    })
    ImMessagePo toImGroupMessagePo(IMGroupMessage imGroupMessage);

    /**
     * 统一消息表 PO 转换为群聊消息对象。
     */
    @Mappings({
            @Mapping(source = "fromUserId", target = "fromId", qualifiedByName = "longToString"),
            @Mapping(source = "messageId", target = "messageId", qualifiedByName = "longToString"),
            @Mapping(source = "messageType", target = "messageContentType", qualifiedByName = "shortToInteger"),
            @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(source = "messageBody", target = "messageBody", qualifiedByName = "objectToMessageBody"),
            @Mapping(source = "ext", target = "extra", qualifiedByName = "objectToMap"),
            @Mapping(source = "clientMessageId", target = "messageTempId"),
            @Mapping(target = "readStatus", ignore = true),
            @Mapping(source = "sequence", target = "sequence"),
            @Mapping(target = "groupId", ignore = true),
            @Mapping(target = "toList", ignore = true),
            @Mapping(target = "messageType", constant = "1001")
    })
    IMGroupMessage toIMGroupMessage(ImMessagePo imGroupMessagePo);

    /**
     * 视频消息落库时仍写入统一消息表。
     */
    @Mappings({
            @Mapping(source = "fromId", target = "fromUserId", qualifiedByName = "stringToLong"),
            @Mapping(target = "messageId", ignore = true),
            @Mapping(target = "messageType", constant = "1005"),
            @Mapping(target = "messageTime", expression = "java(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC))"),
            @Mapping(target = "messageBody", ignore = true),
            @Mapping(target = "ext", ignore = true),
            @Mapping(target = "sequence", ignore = true),
            @Mapping(target = "clientMessageId", ignore = true),
            @Mapping(target = "sessionId", ignore = true),
            @Mapping(target = "replyToMessageId", ignore = true)
    })
    ImMessagePo toImSingleMessagePo(IMVideoMessage imVideoMessage);


    /**
     * 将Map转换为JSON字符串
     */
    @Named("mapToString")
    default String mapToString(Map<String, Object> map) {
        if (map == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /**
     * 将JSON字符串转换为Map
     */
    @Named("stringToMap")
    default Map<String, Object> stringToMap(String str) {
        if (str == null || str.isEmpty()) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(str, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /**
     * 将Object转换为MessageBody
     */
    @Named("objectToMessageBody")
    default IMessage.MessageBody objectToMessageBody(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            // 先将对象转换为JSON，再转换为MessageBody
            String json = OBJECT_MAPPER.writeValueAsString(obj);
            return OBJECT_MAPPER.readValue(json, IMessage.MessageBody.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /**
     * 将MessageBody转换为Object
     */
    @Named("messageBodyToObject")
    default Object messageBodyToObject(IMessage.MessageBody messageBody) {
        if (messageBody == null) {
            return null;
        }
        try {
            // 先将MessageBody转换为JSON，再转换为Object
            String json = OBJECT_MAPPER.writeValueAsString(messageBody);
            return OBJECT_MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    @Named("mapToObject")
    default Object mapToObject(Map<String, Object> map) {
        if (map == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(OBJECT_MAPPER.writeValueAsString(map), Object.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    @Named("objectToMap")
    default Map<String, Object> objectToMap(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(OBJECT_MAPPER.writeValueAsString(obj), new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    @Named("stringToLong")
    default Long stringToLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Named("integerToShort")
    default Short integerToShort(Integer value) {
        return value == null ? null : value.shortValue();
    }

    @Named("shortToInteger")
    default Integer shortToInteger(Short value) {
        return value == null ? null : value.intValue();
    }

    @Named("longToString")
    default String longToString(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    @Named("epochMilliToLocalDateTime")
    default LocalDateTime epochMilliToLocalDateTime(Long epochMilli) {
        if (epochMilli == null) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilli), ZoneOffset.UTC);
    }

    @Named("localDateTimeToEpochMilli")
    default Long localDateTimeToEpochMilli(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.toInstant(ZoneOffset.UTC).toEpochMilli();
    }
}
