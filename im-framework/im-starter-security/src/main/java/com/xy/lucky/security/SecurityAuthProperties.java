package com.xy.lucky.security;

import com.xy.lucky.core.constants.IMConstant;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.stream.Stream;

@Data
@ConfigurationProperties(prefix = "lucky.im.security.auth")
public class SecurityAuthProperties {

    private static final String[] BUILT_IN_IGNORE_PATHS = {
            "/actuator/health",
            "/actuator/health/**"
    };

    /**
     * 请求头
     */
    private String header = IMConstant.BEARER_PREFIX;

    /**
     * 忽略的url
     */
    private String[] ignore = BUILT_IN_IGNORE_PATHS.clone();

    /**
     * 合并应用白名单与健康探针端点。健康探针是容器编排的基础能力，不能依赖业务配置重复声明。
     *
     * @param configuredIgnore 应用配置的白名单
     */
    public void setIgnore(String[] configuredIgnore) {
        Stream<String> configured = configuredIgnore == null
                ? Stream.empty()
                : Arrays.stream(configuredIgnore);
        ignore = Stream.concat(Arrays.stream(BUILT_IN_IGNORE_PATHS), configured)
                .filter(path -> path != null && !path.isBlank())
                .distinct()
                .toArray(String[]::new);
    }

    /**
     * jwt 盐值
     */
    private String secret;

    /**
     * jwt token 过期时间  单位：min
     */
    private Integer expiration;

    /**
     * refresh token 过期时间 单位：hour
     */
    private Integer refreshExpiration = 720;

    /**
     * 是否复用刷新令牌
     */
    private Boolean reuseRefreshTokens = Boolean.TRUE;

}
