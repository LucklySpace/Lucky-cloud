package com.xy.lucky.system.function.notify;

import com.xy.lucky.rpc.api.push.NotificationAdminRpcService;
import com.xy.lucky.rpc.api.push.dto.EmailChannelStatus;
import com.xy.lucky.rpc.api.push.dto.SmsChannelStatus;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * im-push 通知中心管理面（只读状态）客户端：后台页面显示「渠道当前真实生效状态」用。
 *
 * <p>im-push 不在线 / 超时 → {@link Optional#empty()}，页面按「状态不可用」展示，配置读写不受影响
 * （配置本体在 im_config，与 im-push 是否在线无关）。</p>
 */
@Slf4j
@Component
public class NotificationAdminClient {

    @DubboReference(check = false, timeout = 2000, retries = 0)
    private NotificationAdminRpcService notificationAdminRpcService;

    public Optional<SmsChannelStatus> smsStatus() {
        try {
            return Optional.ofNullable(notificationAdminRpcService.smsChannelStatus());
        } catch (Exception e) {
            log.warn("event=system.notify action=sms-status status=unavailable reason={}", e.getMessage());
            return Optional.empty();
        }
    }

    public Optional<EmailChannelStatus> emailStatus() {
        try {
            return Optional.ofNullable(notificationAdminRpcService.emailChannelStatus());
        } catch (Exception e) {
            log.warn("event=system.notify action=email-status status=unavailable reason={}", e.getMessage());
            return Optional.empty();
        }
    }
}
