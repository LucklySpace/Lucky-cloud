package com.xy.lucky.connect;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.utils.IPAddressUtil;
import com.xy.lucky.connect.utils.MachineCodeUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * IM Connect Spring Boot 应用主类
 *
 * @author Lucky
 */
@Slf4j
@SpringBootApplication
@EnableConfigurationProperties({NettyProperties.class})
public class ImConnectApplication {

    public static void main(String[] args) throws Exception {
        // 获取机器码
        loadMachineCode();

        // 环境变量校验
        validateRuntimeEnvironment();

        // 日志系统初始化
        initializeLogger();

        // 启动 Spring Boot
        SpringApplication.run(ImConnectApplication.class, args);

        log.info("IM Connect 启动完成: event=connect.app action=start status=success ip={}",
                IPAddressUtil.getLocalIp4Address());
    }

    /**
     * 验证运行时环境
     */
    private static void validateRuntimeEnvironment() {
        int featureVersion = Runtime.version().feature();
        if (featureVersion < 21) {
            throw new IllegalStateException("需要至少 Java 21 运行环境，当前版本：" + System.getProperty("java.version"));
        }
    }

    /**
     * 初始化日志系统
     */
    private static void initializeLogger() {
        log.info("IM Connect 启动中: event=connect.app action=start status=starting javaVersion={}",
                System.getProperty("java.version"));
    }

    /**
     * 获取机器码，设置队列名称和路由键
     */
    private static void loadMachineCode() {
        // 获取机器码
        String brokerId = MachineCodeUtils.getMachineCode();
        log.info("Connect BrokerId 已生成: event=connect.app action=load-broker status=success brokerId={}", brokerId);
        // brokerId 通过系统属性设置
        System.setProperty("brokerId", brokerId);
    }
}
