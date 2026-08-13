package com.xy.lucky.quartz.repository;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * {@code @DataJpaTest} 专用最小启动配置：只装 JPA + 扫描调度域实体/仓储。
 *
 * <p>作用是让 {@code @DataJpaTest} 用「就近」的本配置，而非 {@code ImQuartzApplication}——后者带
 * {@code @EnableDubbo}，会扫描并注册 {@code @DubboService}(如 TaskDubboServiceImpl)，进而需要
 * {@code TaskScheduleManager} 等未在 JPA 切片里加载的 {@code @Component}，导致上下文加载失败。</p>
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan("com.xy.lucky.quartz.domain")
@EnableJpaRepositories("com.xy.lucky.quartz.repository")
class JpaTestConfig {
}
