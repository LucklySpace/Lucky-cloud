package com.xy.lucky.connect.config;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.LoginHandler;
import com.xy.lucky.connect.netty.process.impl.LoginProcess;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

class ConnectExecutorWiringTest {

    @Test
    void loginHandlerSelectsLoginExecutorWhenBothExecutorsExist() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(NettyProperties.class, NettyProperties::new);
            context.register(ConnectExecutorConfig.class);
            context.getBeanFactory().registerSingleton("loginProcess", mock(LoginProcess.class));
            context.getBeanFactory().registerSingleton("channelCleanupHelper", mock(ChannelCleanupHelper.class));
            context.registerBean(LoginHandler.class);
            context.refresh();

            assertNotNull(context.getBean(LoginHandler.class));
            assertNotNull(context.getBean("loginVirtualExecutor"));
            assertNotNull(context.getBean("routeCleanupExecutor"));
        }
    }
}
