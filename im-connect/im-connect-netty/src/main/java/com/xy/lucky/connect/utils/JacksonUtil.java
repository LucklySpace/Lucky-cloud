package com.xy.lucky.connect.utils;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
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
    private static final ObjectMapper COMPAT_TYPED_MAPPER = new ObjectMapper();
    private static final ObjectMapper REDIS_TYPED_MAPPER = new ObjectMapper();
    private static final ObjectMapper LEGACY_WRAPPER_TYPED_MAPPER = new ObjectMapper();

    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    /**
     * 受限多态类型校验器：仅放行本项目与必要 JDK 基础类型，替代放行一切的 LaissezFaire，
     * 阻断第三方 gadget 类反序列化 RCE 面，保持既有线格式不变。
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
        configureMapper(MAPPER);
        configureMapper(COMPAT_TYPED_MAPPER);
        configureMapper(REDIS_TYPED_MAPPER);
        configureMapper(LEGACY_WRAPPER_TYPED_MAPPER);

        COMPAT_TYPED_MAPPER.activateDefaultTyping(
                POLYMORPHIC_TYPE_VALIDATOR,
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY
        );
        REDIS_TYPED_MAPPER.activateDefaultTyping(
                POLYMORPHIC_TYPE_VALIDATOR,
                ObjectMapper.DefaultTyping.EVERYTHING,
                JsonTypeInfo.As.PROPERTY
        );
        LEGACY_WRAPPER_TYPED_MAPPER.activateDefaultTyping(
                POLYMORPHIC_TYPE_VALIDATOR,
                ObjectMapper.DefaultTyping.EVERYTHING
        );

        log.debug("JacksonUtil 初始化完成，日期格式: {}", DATE_FORMAT);
    }

    private JacksonUtil() {
        throw new UnsupportedOperationException("工具类不允许实例化");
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
        } catch (Exception e) {
            try {
                return COMPAT_TYPED_MAPPER.readValue(jsonString, clazz);
            } catch (Exception ignored) {
            }
            try {
                return LEGACY_WRAPPER_TYPED_MAPPER.readValue(jsonString, clazz);
            } catch (Exception ignored) {
            }
            log.error("JSON 解析失败，目标类型：{}，JSON 字符串：{}", clazz.getName(), jsonString, e);
            return null;
        }
    }

    public static <T> T parseObject(File file, Class<T> clazz) {
        try {
            return MAPPER.readValue(file, clazz);
        } catch (Exception e) {
            try {
                return COMPAT_TYPED_MAPPER.readValue(file, clazz);
            } catch (Exception ignored) {
            }
            try {
                return LEGACY_WRAPPER_TYPED_MAPPER.readValue(file, clazz);
            } catch (Exception ignored) {
            }
            log.error("从文件读取 JSON 失败，目标类型：{}，文件路径：{}", clazz.getName(), file.getPath(), e);
            return null;
        }
    }

    public static <T> T parseJSONArray(String jsonArray, TypeReference<T> reference) {
        try {
            return MAPPER.readValue(jsonArray, reference);
        } catch (Exception e) {
            try {
                return COMPAT_TYPED_MAPPER.readValue(jsonArray, reference);
            } catch (Exception ignored) {
            }
            try {
                return LEGACY_WRAPPER_TYPED_MAPPER.readValue(jsonArray, reference);
            } catch (Exception ignored) {
            }
            log.error("JSON 数组解析失败，目标类型：{}，JSON 字符串：{}", reference.getType(), jsonArray, e);
            return null;
        }
    }

    public static <T> T parseObject(Object obj, Class<T> clazz) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof String jsonString) {
            return parseObject(jsonString, clazz);
        }
        try {
            return MAPPER.convertValue(obj, clazz);
        } catch (Exception e) {
            try {
                return COMPAT_TYPED_MAPPER.convertValue(obj, clazz);
            } catch (Exception ignored) {
            }
            try {
                return LEGACY_WRAPPER_TYPED_MAPPER.convertValue(obj, clazz);
            } catch (Exception ignored) {
            }
            log.error("对象转换失败，目标类型：{}，对象：{}", clazz.getName(), obj, e);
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
            log.error("对象转换失败：{}", e.getMessage(), e);
            return null;
        }
    }

    public static <T> T parseObject(Object obj, TypeReference<T> typeReference) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof String jsonString) {
            try {
                return MAPPER.readValue(jsonString, typeReference);
            } catch (Exception e1) {
                try {
                    return COMPAT_TYPED_MAPPER.readValue(jsonString, typeReference);
                } catch (Exception ignored) {
                }
                try {
                    return LEGACY_WRAPPER_TYPED_MAPPER.readValue(jsonString, typeReference);
                } catch (Exception ignored) {
                }
            }
        }
        try {
            JsonNode jsonNode = MAPPER.valueToTree(obj);
            return MAPPER.convertValue(jsonNode, typeReference);
        } catch (Exception e) {
            try {
                JsonNode jsonNode = COMPAT_TYPED_MAPPER.valueToTree(obj);
                return COMPAT_TYPED_MAPPER.convertValue(jsonNode, typeReference);
            } catch (Exception ignored) {
            }
            try {
                JsonNode jsonNode = LEGACY_WRAPPER_TYPED_MAPPER.valueToTree(obj);
                return LEGACY_WRAPPER_TYPED_MAPPER.convertValue(jsonNode, typeReference);
            } catch (Exception ignored) {
            }
            log.error("对象转换失败，目标类型：{}，对象：{}", typeReference.getType(), obj, e);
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
            log.error("对象转换为 JSON 字符串失败，对象：{}", object, e);
            return null;
        }
    }

    /**
     * 对象转 JSON 字符串（包含类型信息，供 Redis 跨模块反序列化使用）
     */
    public static String toTypedJSONString(Object object) {
        if (object == null) {
            return null;
        }
        try {
            return object instanceof String ? (String) object : REDIS_TYPED_MAPPER.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            log.error("对象转换为带类型 JSON 字符串失败，对象：{}", object, e);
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
            log.error("对象转换为字节数组失败，对象：{}", object, e);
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
            log.error("对象写入文件失败，文件路径：{}，对象：{}", file.getPath(), object, e);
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
            log.error("JSON 字符串解析为 JsonNode 失败，JSON 字符串：{}", jsonString, e);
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
            log.error("JsonNode 转为 JSON 字符串失败，JsonNode：{}", jsonNode, e);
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

    private static void configureMapper(ObjectMapper mapper) {
        mapper.setSerializationInclusion(JsonInclude.Include.ALWAYS);
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        mapper.setDateFormat(new SimpleDateFormat(DATE_FORMAT));
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }
}
