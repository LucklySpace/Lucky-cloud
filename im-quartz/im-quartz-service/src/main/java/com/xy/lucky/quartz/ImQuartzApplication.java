package com.xy.lucky.quartz;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Lucky-cloud 分布式任务调度中心(对标 xxl-job 的 admin 角色)。
 *
 * <p>架构:Quartz JDBC JobStore <b>集群模式</b>做分布式调度(多实例经数据库行锁互备,
 * 单任务同刻只被一个节点触发)+ Dubbo 泛化调用把任务分发到业务执行器
 * ({@code JobHandlerService},各服务以自身应用名作 group 暴露);路由/故障转移由
 * Dubbo cluster 天然承担。管理界面统一在 im-system(经 {@code TaskDubboService}),
 * 本服务不带独立 UI 与独立认证。
 */
@EnableDubbo
@EnableDiscoveryClient
@SpringBootApplication
public class ImQuartzApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImQuartzApplication.class, args);
    }
}
