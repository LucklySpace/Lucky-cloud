package com.xy.lucky.rpc.api.push;

import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;

/**
 * 统一通知中心对外契约：按模板向多渠道（PUSH/SMS/EMAIL/INBOX）触达用户。
 *
 * <p>与 {@link PushRpcService}（设备注册 / 离线推送唤醒）分工：本接口是渠道无关的「发通知」入口，
 * 各业务方（登录验证码、告警、营销、系统公告…）统一调它，im-push 内部按渠道渲染模板并投递。</p>
 */
public interface NotificationRpcService {

    /**
     * 发送通知（异步任务化）。返回受理层面的结果；最终投递态查任务/流水。
     */
    NotificationSendResult send(NotificationSendCommand command);
}
