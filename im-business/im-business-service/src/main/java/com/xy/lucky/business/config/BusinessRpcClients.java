package com.xy.lucky.business.config;

import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import lombok.Getter;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

/**
 * 业务模块共享 Dubbo 客户端（单例引用，避免在多个 Service 上重复 {@link DubboReference} 字段注入）。
 */
@Getter
@Component
public class BusinessRpcClients {

    @DubboReference
    private ImBizIdDubboService bizIdService;
}
