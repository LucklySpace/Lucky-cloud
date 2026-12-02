package com.xy.lucky.push.rpc;

import com.xy.lucky.push.notify.NotificationService;
import com.xy.lucky.rpc.api.push.NotificationRpcService;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 统一通知中心 Dubbo 出口：委托 {@link NotificationService} 编排，各业务方经此发通知。
 *
 * <p>必须位于 {@code com.xy.lucky.push.rpc}——{@code @EnableDubbo(scanBasePackages)} 只扫此包，放在别处不会被导出。
 */
@DubboService
@RequiredArgsConstructor
public class NotificationRpcServiceImpl implements NotificationRpcService {

    private final NotificationService notificationService;

    @Override
    public NotificationSendResult send(NotificationSendCommand command) {
        return notificationService.send(command);
    }
}
