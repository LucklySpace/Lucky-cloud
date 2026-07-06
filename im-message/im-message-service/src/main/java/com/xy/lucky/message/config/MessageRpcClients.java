package com.xy.lucky.message.config;

import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import lombok.Getter;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

/**
 * 消息模块共享 Dubbo 客户端（单例 Leaf 引用）。
 */
@Getter
@Component
public class MessageRpcClients {

    @DubboReference
    private ImBizIdDubboService bizIdService;
}
