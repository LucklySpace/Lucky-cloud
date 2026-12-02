package com.xy.lucky.message.domain.mapper;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.message.api.vo.MessageRecordVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * 消息实体映射器（分表 PO 与协议 / API 视图）。
 */
@Mapper(componentModel = "spring")
public interface MessageMapper {

    ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Mapping(source = "fromId", target = "fromId", qualifiedByName = "stringToLong")
    @Mapping(source = "messageId", target = "messageId", qualifiedByName = "stringToLong")
    @Mapping(source = "messageContentType", target = "messageContentType", qualifiedByName = "integerToShort")
    @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "epochMilliToLocalDateTime")
    @Mapping(source = "messageBody", target = "message", qualifiedByName = "messageBodyToObject")
    @Mapping(source = "extra", target = "extra", qualifiedByName = "mapToObject")
    @Mapping(source = "messageTempId", target = "messageTempId")
    @Mapping(source = "sequence", target = "sequence")
    @Mapping(source = "toId", target = "toId", qualifiedByName = "stringToLong")
    @Mapping(target = "replyToMessageId", ignore = true)
    ImPrivateMessagePo toImPrivateMessagePo(IMSingleMessage msg);

    @Mapping(source = "fromId", target = "fromId", qualifiedByName = "stringToLong")
    @Mapping(source = "messageId", target = "messageId", qualifiedByName = "stringToLong")
    @Mapping(source = "messageContentType", target = "messageContentType", qualifiedByName = "integerToShort")
    @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "epochMilliToLocalDateTime")
    @Mapping(source = "messageBody", target = "message", qualifiedByName = "messageBodyToObject")
    @Mapping(source = "extra", target = "extra", qualifiedByName = "mapToObject")
    @Mapping(source = "messageTempId", target = "messageTempId")
    @Mapping(source = "sequence", target = "sequence")
    @Mapping(source = "groupId", target = "groupId", qualifiedByName = "stringToLong")
    @Mapping(target = "replyToMessageId", ignore = true)
    ImGroupMessagePo toImGroupPo(IMGroupMessage msg);

    @Named("objectToMessageBody")
    default IMessage.MessageBody objectToMessageBody(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            String json = OBJECT_MAPPER.writeValueAsString(obj);
            return OBJECT_MAPPER.readValue(json, IMessage.MessageBody.class);
        } catch (JacksonException e) {
            return null;
        }
    }

    @Named("messageBodyToObject")
    default Object messageBodyToObject(IMessage.MessageBody messageBody) {
        if (messageBody == null) {
            return null;
        }
        try {
            String json = OBJECT_MAPPER.writeValueAsString(messageBody);
            // Dubbo 的 Object 边界只传输 JDK 自然类型。JsonNode 属于 Jackson 运行时模型，
            // 跨进程后会被当作普通 Bean 编码，最终把 nodeType/empty 等元数据写入正文列。
            return OBJECT_MAPPER.readValue(json, Object.class);
        } catch (JacksonException e) {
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
        } catch (JacksonException e) {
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
        } catch (JacksonException e) {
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

    // PO → VO：库里的 LocalDateTime 装的是 UTC 值，出参一律转成 epoch 毫秒（理由见 MessageRecordVo 类注释）。
    //
    // 必须**显式指名**转换器：不指的话 MapStruct 会自己挑一条 LocalDateTime→Long 的路径，
    // 而那条路默认按系统时区——服务器时区一改，时间就整体偏一个时区的偏移量，且悄无声息。

    @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "localDateTimeToEpochMilli")
    @Mapping(source = "createTime", target = "createTime", qualifiedByName = "localDateTimeToEpochMilli")
    @Mapping(source = "updateTime", target = "updateTime", qualifiedByName = "localDateTimeToEpochMilli")
    MessageRecordVo toMessageRecord(ImPrivateMessagePo po);

    List<MessageRecordVo> toPrivateMessageRecordList(List<ImPrivateMessagePo> list);

    @Mapping(source = "messageTime", target = "messageTime", qualifiedByName = "localDateTimeToEpochMilli")
    @Mapping(source = "createTime", target = "createTime", qualifiedByName = "localDateTimeToEpochMilli")
    @Mapping(source = "updateTime", target = "updateTime", qualifiedByName = "localDateTimeToEpochMilli")
    MessageRecordVo toMessageRecord(ImGroupMessagePo po);

    List<MessageRecordVo> toGroupMessageRecordList(List<ImGroupMessagePo> list);
}
