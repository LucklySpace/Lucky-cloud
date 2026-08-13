package com.xy.lucky.system.framework.config;

import com.xy.lucky.utils.json.LuckyJacksonLongIdModule;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JSON 序列化统一约定。
 *
 * <p>IM 与系统管理中大量 ID 使用 64 位整数，直接返回 number 会超过浏览器
 * Number.MAX_SAFE_INTEGER 后丢精度，因此 Long/long/BigInteger 一律按字符串输出。</p>
 */
@Configuration
public class JacksonConfig {

    @Bean
    public JsonMapperBuilderCustomizer longToStringCustomizer() {
        return builder -> builder.addModule(LuckyJacksonLongIdModule.create());
    }
}
