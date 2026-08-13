package com.xy.lucky.utils.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.LinkedHashMap;

/**
 * JSON 工具类，封装了 Jackson 的常用方法
 */
@Slf4j
public class JacksonUtils {

    private static final ObjectMapper mapper = createMapper(null, null);
    private static final ObjectMapper compatTypedMapper = createMapper(DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY);
    private static final ObjectMapper legacyWrapperTypedMapper = createMapper(DefaultTyping.NON_FINAL_AND_RECORDS, null);

    // 时间日期格式
    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    /**
     * 受限多态类型校验器：仅放行本项目与必要 JDK 基础类型，阻断第三方 gadget 类反序列化 RCE 面。
     * 替代放行一切的 {@code LaissezFaireSubTypeValidator}，保持既有线格式不变。
     * 必须声明在下方 static 初始化块之前（否则前向引用）。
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

    /**
     * ===========================以下是从JSON中获取对象====================================
     */
    public static <T> T parseObject(String jsonString, Class<T> clazz) {
        try {
            return mapper.readValue(jsonString, clazz);
        } catch (Exception e) {
            try {
                return compatTypedMapper.readValue(jsonString, clazz);
            } catch (Exception ignored) {
            }
            try {
                return legacyWrapperTypedMapper.readValue(jsonString, clazz);
            } catch (Exception ignored) {
            }
            log.error("JSON 解析失败，目标类型：{}，JSON 字符串：{}", clazz.getName(), jsonString, e);
            return null;
        }
    }

    public static <T> T parseObject(File file, Class<T> clazz) {
        try {
            return mapper.readValue(file, clazz);
        } catch (Exception e) {
            try {
                return compatTypedMapper.readValue(file, clazz);
            } catch (Exception ignored) {
            }
            try {
                return legacyWrapperTypedMapper.readValue(file, clazz);
            } catch (Exception ignored) {
            }
            log.error("从文件读取 JSON 失败，目标类型：{}，文件路径：{}", clazz.getName(), file.getPath(), e);
            return null;
        }
    }

    // 支持泛型对象的反序列化
    public static <T> T parseJSONArray(String jsonArray, TypeReference<T> reference) {
        try {
            return mapper.readValue(jsonArray, reference);
        } catch (Exception e) {
            try {
                return compatTypedMapper.readValue(jsonArray, reference);
            } catch (Exception ignored) {
            }
            try {
                return legacyWrapperTypedMapper.readValue(jsonArray, reference);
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
            return mapper.convertValue(obj, clazz);
        } catch (Exception e) {
            try {
                return compatTypedMapper.convertValue(obj, clazz);
            } catch (Exception ignored) {
            }
            try {
                return legacyWrapperTypedMapper.convertValue(obj, clazz);
            } catch (Exception ignored) {
            }
            log.error("对象转换失败，目标类型：{}，对象：{}", clazz.getName(), obj, e);
            return null;
        }
    }

    // 方法：将 LinkedHashMap 转换为目标对象
    public static <T> T convertToActualObject(Object obj, Class<T> clazz) {
        try {
            if (obj instanceof LinkedHashMap) {
                // 如果 obj 是 LinkedHashMap，尝试转换为目标对象
                String json = mapper.writeValueAsString(obj);
                return mapper.readValue(json, clazz);
            }
            return mapper.convertValue(obj, clazz);
        } catch (Exception e) {
            System.err.println("对象转换失败：" + e.getMessage());
            return null;
        }
    }

    public static <T> T parseObject(Object obj, TypeReference<T> typeReference) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof String jsonString) {
            try {
                return mapper.readValue(jsonString, typeReference);
            } catch (Exception e1) {
                try {
                    return compatTypedMapper.readValue(jsonString, typeReference);
                } catch (Exception ignored) {
                }
                try {
                    return legacyWrapperTypedMapper.readValue(jsonString, typeReference);
                } catch (Exception ignored) {
                }
            }
        }
        try {
            JsonNode jsonNode = mapper.valueToTree(obj);
            return mapper.convertValue(jsonNode, typeReference);
        } catch (Exception e) {
            try {
                JsonNode jsonNode = compatTypedMapper.valueToTree(obj);
                return compatTypedMapper.convertValue(jsonNode, typeReference);
            } catch (Exception ignored) {
            }
            try {
                JsonNode jsonNode = legacyWrapperTypedMapper.valueToTree(obj);
                return legacyWrapperTypedMapper.convertValue(jsonNode, typeReference);
            } catch (Exception ignored) {
            }
            log.error("对象转换失败，目标类型：{}，对象：{} 错误", typeReference.getType(), obj, e);
            return null;
        }
    }

    /**
     * ===========================以下是将对象转为JSON====================================
     */
    public static String toJSONString(Object object) {
        try {
            return object instanceof String ? (String) object : mapper.writeValueAsString(object);
        } catch (JacksonException e) {
            log.error("对象转换为 JSON 字符串失败，对象：{}", object, e);
            return null;
        }
    }

    public static byte[] toByteArray(Object object) {
        try {
            return mapper.writeValueAsBytes(object);
        } catch (JacksonException e) {
            log.error("对象转换为字节数组失败，对象：{}", object, e);
            return null;
        }
    }

    public static void objectToFile(File file, Object object) {
        try {
            mapper.writeValue(file, object);
        } catch (JacksonException e) {
            log.error("对象写入文件失败，文件路径：{}，对象：{}", file.getPath(), object, e);
        }
    }

    /**
     * ===========================与JsonNode相关的操作====================================
     */
    public static JsonNode parseJSONObject(String jsonString) {
        try {
            return mapper.readTree(jsonString);
        } catch (JacksonException e) {
            log.error("JSON 字符串解析为 JsonNode 失败，JSON 字符串：{}", jsonString, e);
            return null;
        }
    }

    public static JsonNode parseJSONObject(Object object) {
        return mapper.valueToTree(object);
    }

    public static String toJSONString(JsonNode jsonNode) {
        try {
            return mapper.writeValueAsString(jsonNode);
        } catch (JacksonException e) {
            log.error("JsonNode 转为 JSON 字符串失败，JsonNode：{}", jsonNode, e);
            return null;
        }
    }

    public static ObjectNode newJSONObject() {
        return mapper.createObjectNode();
    }

    public static ArrayNode newJSONArray() {
        return mapper.createArrayNode();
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

    private static ObjectMapper createMapper(DefaultTyping defaultTyping, JsonTypeInfo.As inclusion) {
        JsonMapper.Builder builder = JsonMapper.builder()
                .changeDefaultPropertyInclusion(ignored ->
                        JsonInclude.Value.construct(JsonInclude.Include.ALWAYS, JsonInclude.Include.ALWAYS))
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .defaultDateFormat(new SimpleDateFormat(DATE_FORMAT))
                .addModule(LuckyJacksonLongIdModule.create());

        if (defaultTyping != null) {
            if (inclusion == null) {
                builder.activateDefaultTyping(POLYMORPHIC_TYPE_VALIDATOR, defaultTyping);
            } else {
                builder.activateDefaultTyping(POLYMORPHIC_TYPE_VALIDATOR, defaultTyping, inclusion);
            }
        }
        return builder.build();
    }
}
