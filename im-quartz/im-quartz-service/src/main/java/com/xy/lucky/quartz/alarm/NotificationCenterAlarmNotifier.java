package com.xy.lucky.quartz.alarm;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 告警邮件通道:经 im-push 统一通知中心({@link NotificationRpcService})向任务的 {@code alarmEmail} 发邮件
 * (对标 xxl-job 的失败邮件告警;xxl-job 自带 SMTP,这里复用全仓唯一的通知中心与其 SMTP 配置,不再第二处配邮箱)。
 *
 * <p>模板 {@code job.alarm}(EMAIL,变量 type/jobName/jobGroup/appName/handler/retryRound/error/time/node),
 * 幂等键 {@code quartz:alarm:<uuid>}。契约同 {@link AlarmNotifier}:任何异常吞掉记日志,绝不向调度线程抛。
 * {@code check=false}:im-push 不在线也不影响 im-quartz 启动。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationCenterAlarmNotifier {

    private static final String NODE = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();

    @DubboReference(check = false, timeout = 3000, retries = 0)
    private NotificationRpcService notificationRpcService;

    private final AlarmProperties properties;

    /** 向 alarmEmail 发一封告警邮件;返回是否受理(未配置收件人/通道关闭/im-push 不可达均 false)。 */
    public boolean sendEmail(String type, TaskInfoEntity task, Map<String, Object> details) {
        if (!properties.isEnabled() || !properties.isNotifyCenterEnabled() || task == null
                || !StringUtils.hasText(task.getAlarmEmail())) {
            return false;
        }
        try {
            NotificationSendCommand command = new NotificationSendCommand();
            command.setTemplateCode(properties.getNotifyTemplateCode());
            command.setChannels(List.of(NotificationChannel.EMAIL));
            command.setRecipients(recipients(task.getAlarmEmail()));
            command.setVariables(variables(type, task, details));
            command.setCategory(PushCategory.SYSTEM);
            command.setIdempotencyKey("quartz:alarm:" + UUID.randomUUID());
            command.setContext(Map.of(NotificationContext.SCENE, "JOB_ALARM"));
            NotificationSendResult result = notificationRpcService.send(command);
            boolean accepted = result != null && result.isAccepted();
            if (!accepted) {
                log.warn("任务告警邮件未受理: task={}/{}, to={}, result={}", task.getJobGroup(), task.getJobName(),
                        task.getAlarmEmail(), result == null ? null : result.getChannels());
            }
            return accepted;
        } catch (Exception e) {
            log.warn("任务告警邮件发送失败(不影响任务): task={}/{}, err={}", task.getJobGroup(), task.getJobName(), e.toString());
            return false;
        }
    }

    static List<NotificationRecipient> recipients(String alarmEmail) {
        List<NotificationRecipient> list = new ArrayList<>();
        for (String part : alarmEmail.split("[,;]")) {
            String email = part.trim();
            if (!email.isEmpty()) {
                list.add(new NotificationRecipient(null, null, email));
            }
        }
        return list;
    }

    private static Map<String, String> variables(String type, TaskInfoEntity task, Map<String, Object> details) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("type", type);
        vars.put("jobName", task.getJobName());
        vars.put("jobGroup", task.getJobGroup());
        vars.put("appName", task.getAppName() == null ? "-" : task.getAppName());
        vars.put("handler", task.getJobHandler() == null
                ? (task.getJobClass() == null ? "-" : task.getJobClass()) : task.getJobHandler());
        vars.put("time", LocalDateTime.now().withNano(0).toString());
        vars.put("node", NODE);
        vars.put("retryRound", "0");
        vars.put("error", "-");
        if (details != null) {
            details.forEach((k, v) -> vars.put(k, v == null ? "-" : String.valueOf(v)));
        }
        return vars;
    }
}
