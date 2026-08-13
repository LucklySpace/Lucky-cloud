package com.xy.lucky.utils.json;

import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigInteger;

/**
 * JavaScript 只能安全表达 2^53 - 1 以内的整数；雪花 ID 等 Long 值必须按字符串输出。
 */
public final class LuckyJacksonLongIdModule {

    private static final String MODULE_NAME = "lucky-long-id-as-string";

    private LuckyJacksonLongIdModule() {
    }

    public static JacksonModule create() {
        SimpleModule module = new SimpleModule(MODULE_NAME);
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        module.addSerializer(BigInteger.class, ToStringSerializer.instance);
        return module;
    }

}
