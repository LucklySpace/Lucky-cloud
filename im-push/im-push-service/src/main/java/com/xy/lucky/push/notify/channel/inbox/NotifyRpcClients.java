package com.xy.lucky.push.notify.channel.inbox;

import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeDubboService;
import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeUserDubboService;
import lombok.Getter;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

/**
 * 通知中心 INBOX 渠道所需的 Dubbo 客户端（单例引用），从 sender 里分离便于单测。
 *
 * <p>{@code check=false}：im-database 未起时不阻塞 im-push 启动，站内信在编排层按失败降级处理。</p>
 */
@Getter
@Component
public class NotifyRpcClients {

    @DubboReference(check = false)
    private ImSystemNoticeDubboService systemNoticeService;

    @DubboReference(check = false)
    private ImSystemNoticeUserDubboService systemNoticeUserService;
}
