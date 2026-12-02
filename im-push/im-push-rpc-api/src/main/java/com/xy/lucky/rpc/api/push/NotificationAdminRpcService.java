package com.xy.lucky.rpc.api.push;

import com.xy.lucky.rpc.api.push.dto.EmailChannelStatus;
import com.xy.lucky.rpc.api.push.dto.SmsChannelStatus;

/**
 * 通知中心<b>管理面</b>只读契约：给 im-system 后台看「渠道当前真实生效状态」（yml + im_config 合并后的结果），
 * 而不是后台自己猜。只回启停/路由/服务商配置完整性，<b>不回任何凭证</b>。
 *
 * <p>与 {@link NotificationRpcService}（发通知）分工：本接口不产生副作用。</p>
 */
public interface NotificationAdminRpcService {

    /** SMS 渠道生效状态：总开关、默认国家码、两条泳道链、各服务商是否凭证齐全、outbox 积压。 */
    SmsChannelStatus smsChannelStatus();

    /** EMAIL 渠道生效状态：总开关、SMTP 主机/端口/SSL/发件人、用户名是否配置。 */
    EmailChannelStatus emailChannelStatus();
}
