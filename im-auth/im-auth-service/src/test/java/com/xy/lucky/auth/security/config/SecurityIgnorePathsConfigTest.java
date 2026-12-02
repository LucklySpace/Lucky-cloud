package com.xy.lucky.auth.security.config;

import com.xy.lucky.security.SecurityAuthProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.util.AntPathMatcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * 鉴权放行列表守卫：登录二次验证两步与刷新令牌接口发生在「拿到 access token 之前 / access 已过期时」，
 * 必须在每个 profile 的 {@code lucky.im.security.auth.ignore} 中显式放行。
 * 直接绑定 yml 到 {@link SecurityAuthProperties}，与运行期 Binder 同口径。
 */
class SecurityIgnorePathsConfigTest {

    private static final String[] REQUIRED = {
            "/api/v1/auth/login/verify/sms",
            "/api/v1/auth/login/verify",
            "/api/v1/auth/refresh/token",
    };

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    /** 本模块内带 ignore 列表的 profile（application.yml/-local.yml 不声明 ignore，由 Nacos 侧承载）。 */
    @ParameterizedTest
    @ValueSource(strings = {"application-dev.yml", "application-prod.yml"})
    void classpathProfilesAllowVerifyAndRefresh(String file) {
        assertIgnoreContainsRequired(new ClassPathResource(file), file);
    }

    /** Nacos 三套配置（surefire 工作目录=模块根，仓库布局变化时跳过而非误报）。 */
    @ParameterizedTest
    @ValueSource(strings = {"dev/im-auth-dev.yml", "local/im-auth-local.yml", "prod/im-auth-prod.yml"})
    void nacosProfilesAllowVerifyAndRefresh(String relative) {
        Path path = Paths.get("..", "..", "deploy", "nacos", relative).normalize();
        assumeTrue(Files.isRegularFile(path), "nacos 配置不存在，跳过: " + path);
        assertIgnoreContainsRequired(new FileSystemResource(path), relative);
    }

    /**
     * 为什么必须单列而不能靠 {@code /api/v1/auth/login} 覆盖：{@code TokenAuthenticationFilter} 用 AntPathMatcher 做
     * 精确模式匹配，{@code /login} 不匹配 {@code /login/verify}（无 {@code /**} 后缀），漏配即二次验证请求被 401 拦下。
     */
    @Test
    void loginPatternDoesNotCoverVerifySubPaths() {
        assertThat(MATCHER.match("/api/v1/auth/login", "/api/v1/auth/login/verify")).isFalse();
        assertThat(MATCHER.match("/api/v1/auth/login", "/api/v1/auth/login/verify/sms")).isFalse();
    }

    private static void assertIgnoreContainsRequired(Resource resource, String label) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(resource);
        Properties props = yaml.getObject();
        assertThat(props).as(label).isNotNull();
        SecurityAuthProperties bound = new Binder(new MapConfigurationPropertySource(props))
                .bind("lucky.im.security.auth", SecurityAuthProperties.class)
                .orElseThrow(() -> new AssertionError(label + " 缺少 lucky.im.security.auth"));
        assertThat(bound.getIgnore()).as(label + " ignore 列表").isNotNull().contains(REQUIRED);
    }
}
