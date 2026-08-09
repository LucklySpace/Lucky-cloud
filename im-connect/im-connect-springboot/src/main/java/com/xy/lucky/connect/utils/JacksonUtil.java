package com.xy.lucky.connect.utils;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xy.lucky.connect.config.LogConstant;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.LinkedHashMap;

/**
 * JSON 工具类
 * 封装 Jackson 常用操作，提供对象与 JSON 的互相转换
 * 支持泛型、JsonNode 操作和文件读写
 *
 * @author Lucky
 */
@Slf4j(topic = LogConstant.System)
public final class JacksonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 纯 JSON Mapper（不启用 default typing）。
     * 用于跨服务 MQ 载荷：与 im-message 侧的纯 JSON 解析约定一致，
     * 避免 EVERYTHING 类型化产生的 ["className",{...}] 无法被消费端反序列化。
     */
    private static final ObjectMapper PLAIN_MAPPER = new ObjectMapper();

    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    /**
     * 受限多态类型校验器：仅放行本项目与必要 JDK 基础类型，替代放行一切的 LaissezFaire，
     * 阻断第三方 gadget 类反序列化 RCE 面，保持既有 EVERYTHING 线格式不变。
     */
    private static final PolymorphicTypeValidator POLYMORPHIC_TYPE_VALIDATOR = BasicPolymorphicTypeValidator.builder()
            .allowIfSubType("com.xy.lucky.")
            // 收窄至 DTO 字段实际会用到的 JDK 子包，而非放行整个 java.*（已知 gadget 均在此范围外）
            .allowIfSubType("java.util.")
            .allowIfSubType("java.lang.")
            .allowIfSubType("java.time.")
            .allowIfSubType("java.math.")
            .allowIfSubTypeIsArray()
            .build();

    static {
        // 配置序列化选项
        MAPPER.setSerializationInclusion(JsonInclude.Include.ALWAYS);
        MAPPER.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        MAPPER.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        MAPPER.setDateFormat(new SimpleDateFormat(DATE_FORMAT));

        // 配置反序列化选项
        MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        // 启用多态类型处理（用于包含 @class 属性的 JSON），受限白名单阻断第三方 gadget 反序列化
        MAPPER.activateDefaultTyping(
                POLYMORPHIC_TYPE_VALIDATOR,
                ObjectMapper.DefaultTyping.EVERYTHING
        );

        // 纯 JSON：仅序列化配置，不启用 default typing
        PLAIN_MAPPER.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        PLAIN_MAPPER.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        PLAIN_MAPPER.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        PLAIN_MAPPER.setDateFormat(new SimpleDateFormat(DATE_FORMAT));
        PLAIN_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        log.debug("JacksonUtil 初始化完成，日期格式: {}", DATE_FORMAT);
    }

    /**
     * 对象转纯 JSON 字符串（无类型标记），用于跨服务 MQ 载荷。
     */
    public static String toPlainJSONString(Object object) {
        if (object == null) {
            return null;
        }
        try {
            return object instanceof String ? (String) object : PLAIN_MAPPER.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            log.error("对象转换为纯 JSON 字符串失败: event=json.serialize action=to-plain-string status=failed objectType={} reason={}",
                    typeName(object), e.getMessage(), e);
            return null;
        }
    }

    private JacksonUtil() {
        throw new UnsupportedOperationException("工具类不允许实例");
    }

    // ==================== JSON 字符串转对象 ====================

    /**
     * JSON 字符串转对象
     *
     * @param jsonString JSON 字符串
     * @param clazz      目标类型
     * @return 转换后的对象，失败返回 null
     */
    public static <T> T parseObject(String jsonString, Class<T> clazz) {
        if (jsonString == null || jsonString.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.readValue(jsonString, clazz);
        } catch (JsonProcessingException e) {
            log.error("JSON 解析失败: event=json.deserialize action=parse status=failed targetType={} payloadSize={} reason={}",
                    clazz.getName(), payloadSize(jsonString), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 纯 JSON 解析（不启用 default typing），用于跨服务 MQ 载荷。
     * 与 im-message 侧 {@code toJSONString} 的纯 JSON 输出、及本类 {@link #toPlainJSONString} 对称；
     * 若误用 {@link #parseObject}（类型化 MAPPER）解析纯 JSON，会因期望 WRAPPER_ARRAY 而抛 MismatchedInputException。
     */
    public static <T> T parsePlainObject(String jsonString, Class<T> clazz) {
        if (jsonString == null || jsonString.isEmpty()) {
            return null;
        }
        try {
            return PLAIN_MAPPER.readValue(jsonString, clazz);
        } catch (JsonProcessingException e) {
            log.error("纯 JSON 解析失败: event=json.deserialize action=parse-plain status=failed targetType={} payloadSize={} reason={}",
                    clazz.getName(), payloadSize(jsonString), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 纯 JSON 流式解析（不启用 default typing）。
     * 用于 Netty 解码热路径：直接消费 {@code ByteBufInputStream} 等字节流，
     * 走 Jackson 的 UTF-8 流式 parser，省去「整帧字节 → String」的中间物化与字符集解码。
     */
    public static <T> T parsePlainObject(java.io.InputStream in, Class<T> clazz) {
        if (in == null) {
            return null;
        }
        try {
            return PLAIN_MAPPER.readValue(in, clazz);
        } catch (IOException e) {
            log.error("纯 JSON 流式解析失败: event=json.deserialize action=parse-plain-stream status=failed targetType={} reason={}",
                    clazz.getName(), e.getMessage(), e);
            return null;
        }
    }

    public static <T> T parseObject(File file, Class<T> clazz) {
        try {
            return MAPPER.readValue(file, clazz);
        } catch (IOException e) {
            log.error("从文件读取 JSON 失败: event=json.deserialize action=parse-file status=failed targetType={} file={} reason={}",
                    clazz.getName(), file.getPath(), e.getMessage(), e);
            return null;
        }
    }

    public static <T> T parseJSONArray(String jsonArray, TypeReference<T> reference) {
        try {
            return MAPPER.readValue(jsonArray, reference);
        } catch (JsonProcessingException e) {
            log.error("JSON 数组解析失败: event=json.deserialize action=parse-array status=failed targetType={} payloadSize={} reason={}",
                    reference.getType(), payloadSize(jsonArray), e.getMessage(), e);
            return null;
        }
    }

    public static <T> T parseObject(Object obj, Class<T> clazz) {
        try {
            return MAPPER.convertValue(obj, clazz);
        } catch (Exception e) {
            log.error("对象转换失败: event=json.convert action=convert-value status=failed targetType={} objectType={} reason={}",
                    clazz.getName(), typeName(obj), e.getMessage(), e);
            return null;
        }
    }

    public static <T> T convertToActualObject(Object obj, Class<T> clazz) {
        try {
            if (obj instanceof LinkedHashMap) {
                String json = MAPPER.writeValueAsString(obj);
                return MAPPER.readValue(json, clazz);
            }
            return MAPPER.convertValue(obj, clazz);
        } catch (Exception e) {
            log.error("对象转换失败: event=json.convert action=convert-actual status=failed targetType={} objectType={} reason={}",
                    clazz.getName(), typeName(obj), e.getMessage(), e);
            return null;
        }
    }

    public static <T> T parseObject(Object obj, TypeReference<T> typeReference) {
        try {
            JsonNode jsonNode = MAPPER.valueToTree(obj);
            return MAPPER.convertValue(jsonNode, typeReference);
        } catch (Exception e) {
            log.error("对象转换失败: event=json.convert action=convert-type-reference status=failed targetType={} objectType={} reason={}",
                    typeReference.getType(), typeName(obj), e.getMessage(), e);
            return null;
        }
    }

    // ==================== 对象转 JSON ====================

    /**
     * 对象转 JSON 字符串
     */
    public static String toJSONString(Object object) {
        if (object == null) {
            return null;
        }
        try {
            return object instanceof String ? (String) object : MAPPER.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            log.error("对象转换为 JSON 字符串失败: event=json.serialize action=to-string status=failed objectType={} reason={}",
                    typeName(object), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 对象转字节数组
     */
    public static byte[] toByteArray(Object object) {
        try {
            return MAPPER.writeValueAsBytes(object);
        } catch (JsonProcessingException e) {
            log.error("对象转换为字节数组失败: event=json.serialize action=to-bytes status=failed objectType={} reason={}",
                    typeName(object), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 对象写入文件
     */
    public static void objectToFile(File file, Object object) {
        try {
            MAPPER.writeValue(file, object);
        } catch (IOException e) {
            log.error("对象写入文件失败: event=json.serialize action=write-file status=failed file={} objectType={} reason={}",
                    file.getPath(), typeName(object), e.getMessage(), e);
        }
    }

    // ==================== JsonNode 操作 ====================

    /**
     * JSON 字符串转 JsonNode
     */
    public static JsonNode parseJSONObject(String jsonString) {
        try {
            return MAPPER.readTree(jsonString);
        } catch (JsonProcessingException e) {
            log.error("JSON 字符串解析为 JsonNode 失败: event=json.deserialize action=parse-tree status=failed payloadSize={} reason={}",
                    payloadSize(jsonString), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 对象转 JsonNode
     */
    public static JsonNode parseJSONObject(Object object) {
        return MAPPER.valueToTree(object);
    }

    /**
     * JsonNode 转 JSON 字符串
     */
    public static String toJSONString(JsonNode jsonNode) {
        try {
            return MAPPER.writeValueAsString(jsonNode);
        } catch (JsonProcessingException e) {
            log.error("JsonNode 转为 JSON 字符串失败: event=json.serialize action=tree-to-string status=failed nodeType={} reason={}",
                    jsonNode == null ? null : jsonNode.getNodeType(), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 创建空的 ObjectNode
     */
    public static ObjectNode newJSONObject() {
        return MAPPER.createObjectNode();
    }

    /**
     * 创建空的 ArrayNode
     */
    public static ArrayNode newJSONArray() {
        return MAPPER.createArrayNode();
    }

    private static int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }

    private static String typeName(Object object) {
        return object == null ? "null" : object.getClass().getName();
    }

    /**
     * ===========获取JsonNode中字段的方法===========
     */
    public static String getString(JsonNode jsonObject, String key) {
        return jsonObject.has(key) ? jsonObject.get(key).asText() : null;
    }

    public static Integer getInteger(JsonNode jsonObject, String key) {
        return jsonObject.has(key) ? jsonObject.get(key).asInt() : null;
    }

    public static Boolean getBoolean(JsonNode jsonObject, String key) {
        return jsonObject.has(key) ? jsonObject.get(key).asBoolean() : null;
    }

    public static JsonNode getJSONObject(JsonNode jsonObject, String key) {
        return jsonObject.has(key) ? jsonObject.get(key) : null;
    }
}
