package com.xy.lucky.push.config;

import com.xy.lucky.utils.json.LuckyJacksonLongIdModule;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 推送服务 JSON 序列化约定。
 *
 * <p>后台分页会返回数据库自增 ID，Long/long/BigInteger 统一按字符串输出，
 * 避免浏览器 Number 精度丢失。</p>
 */
@Configuration
public class JacksonConfig {

    @Bean
    public JsonMapperBuilderCustomizer longToStringCustomizer() {
        return builder -> builder.addModule(LuckyJacksonLongIdModule.create());
    }
}
