package com.xy.lucky.utils.json;

import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigInteger;

/**
 * JavaScript 只能安全表达 2^53 - 1 以内的整数；雪花 ID 等 Long 值必须按字符串输出。
 */
public final class LuckyJacksonLongIdModule {

    private static final String MODULE_NAME = "lucky-long-id-as-string";

    private LuckyJacksonLongIdModule() {
    }

    public static Module create() {
        SimpleModule module = new SimpleModule(MODULE_NAME);
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        module.addSerializer(BigInteger.class, ToStringSerializer.instance);
        return module;
    }

    public static void register(ObjectMapper objectMapper) {
        objectMapper.registerModule(create());
    }
}
