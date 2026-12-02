package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.rpc.api.push.NotificationRpcService;
import com.xy.lucky.rpc.api.push.dto.NotificationContext;
import com.xy.lucky.rpc.api.push.dto.NotificationRecipient;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 验证码短信投递网关：把「发码」委托给 im-push 统一通知中心（{@link NotificationRpcService}，SMS 渠道，
 * 模板 {@code verify.code}），im-auth 不再持有任何短信服务商凭证——<b>短信凭证全仓只在 im-push 配一次</b>。
 *
 * <p><b>可靠性契约</b>：通知中心 SMS 渠道是「持久化受理」语义（任务入 outbox 后才回 accepted，
 * 之后的泳道路由 / 故障转移 / 有界重试 / 死信由 im-push 后台完成，服务商 RT 抖动不进登录入口）。
 * 本类只信 {@code accepted}：未受理 / RPC 异常一律抛 {@link SmsDeliveryException}，由上游删码并转「发送失败」，
 * 绝不把「没准备好发送」伪装成「已受理」。
 *
 * <p><b>幂等与重试</b>：每次发码带唯一 idempotencyKey，Dubbo 允许 1 次 failover 重试（超时后换实例重发）：
 * 首次其实已受理 → 通知中心回 duplicated，本类按已受理处理，不会重复发短信；首次未受理 → 通知中心已释放幂等键，
 * 重试可正常受理。{@code check=false}：im-push 未就绪时 im-auth 仍能启动（发码时才失败并告警）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SmsDeliveryGateway {

    static final String SCENE_LOGIN = "LOGIN";
    private static final String IDEMPOTENCY_PREFIX = "auth:sms:";

    @DubboReference(check = false, timeout = 3000, retries = 1)
    private NotificationRpcService notificationRpcService;

    private final SmsCodeProperties properties;

    /**
     * 委托投递一条登录验证码短信。
     *
     * @param phone    收件手机号（原样透传，归一化在通知中心）
     * @param code     验证码明文（只经 Dubbo 进入 im-push，im-auth 侧不落存储）
     * @param validity 验证码有效期（既作模板变量 minutes，也作通知中心投递时效——过期不再投）
     * @return 通知中心请求 ID（幂等键，贯穿两端日志的关联线索）
     * @throws SmsDeliveryException 通知中心未受理或调用失败
     */
    public String deliverCode(String phone, String code, Duration validity, String deviceId, String clientIp)
            throws SmsDeliveryException {
        String requestId = IDEMPOTENCY_PREFIX + UUID.randomUUID();
        NotificationSendCommand command = buildCommand(phone, code, validity, deviceId, clientIp, requestId);

        NotificationSendResult result;
        try {
            result = notificationRpcService.send(command);
        } catch (Exception e) {
            throw new SmsDeliveryException("通知中心调用失败: " + e.getMessage(), e);
        }
        if (result == null) {
            throw new SmsDeliveryException("通知中心返回空结果");
        }
        if (result.isDuplicated()) {
            // 只可能出现在 Dubbo 超时重试且首次已受理的情形:短信不会重复,按已受理处理
            log.warn("event=auth.sms action=deliver status=duplicated requestId={}", requestId);
            return requestId;
        }
        if (!result.isAccepted()) {
            throw new SmsDeliveryException("通知中心未受理: " + describe(result));
        }
        return requestId;
    }

    NotificationSendCommand buildCommand(String phone, String code, Duration validity,
                                         String deviceId, String clientIp, String requestId) {
        long minutes = Math.max(1, validity.toMinutes());
        Map<String, String> variables = new HashMap<>();
        variables.put("code", code);
        variables.put("minutes", String.valueOf(minutes));

        Map<String, String> context = new HashMap<>();
        context.put(NotificationContext.SCENE, SCENE_LOGIN);
        if (StringUtils.hasText(deviceId)) {
            context.put(NotificationContext.DEVICE_ID, deviceId);
        }
        if (StringUtils.hasText(clientIp)) {
            context.put(NotificationContext.CLIENT_IP, clientIp);
        }

        NotificationSendCommand command = new NotificationSendCommand();
        command.setTemplateCode(properties.getTemplateCode());
        command.setChannels(List.of(NotificationChannel.SMS));
        command.setRecipients(List.of(new NotificationRecipient(null, phone, null)));
        command.setVariables(variables);
        command.setCategory(PushCategory.SECURITY);
        command.setIdempotencyKey(requestId);
        command.setExpireSeconds((int) Math.max(1, validity.toSeconds()));
        command.setContext(context);
        return command;
    }

    private static String describe(NotificationSendResult result) {
        if (result.getChannels() == null || result.getChannels().isEmpty()) {
            return "no channel result";
        }
        StringBuilder sb = new StringBuilder();
        for (NotificationSendResult.ChannelResult channel : result.getChannels()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append(channel.getChannel()).append(" accepted=").append(channel.getAccepted())
                    .append(" skipped=").append(channel.getSkipped());
            if (StringUtils.hasText(channel.getReason())) {
                sb.append(" reason=").append(channel.getReason());
            }
        }
        return sb.toString();
    }
}
