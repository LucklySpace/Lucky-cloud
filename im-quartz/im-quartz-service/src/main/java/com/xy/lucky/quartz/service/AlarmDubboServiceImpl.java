package com.xy.lucky.quartz.service;

import com.xy.lucky.quartz.alarm.AlarmNotifier;
import com.xy.lucky.rpc.api.quartz.alarm.AlarmDubboService;
import com.xy.lucky.rpc.api.quartz.dto.AlarmSendDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 告警服务 Dubbo 实现——收尾此前「有接口无实现」的死桩({@link AlarmDubboService})。
 *
 * <p>统一委派给 {@link AlarmNotifier}(默认 Webhook 通道),让「任意服务经 Dubbo 发告警」与
 * 「调度中心内部失败/超时告警」走同一条外呼链路、同一套开关配置(lucky.im.quartz.alarm.*)。
 * 契约里的邮箱参数在 Webhook 通道下作为收件人元数据带入载荷,不再假装真发邮件——
 * 待接入邮件通道时,只需在 AlarmNotifier 侧新增实现,本门面零改动。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class AlarmDubboServiceImpl implements AlarmDubboService {

    private final AlarmNotifier alarmNotifier;

    @Override
    public Boolean sendAlarm(AlarmSendDto dto) {
        if (dto == null) {
            return false;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "CUSTOM");
        payload.put("recipient", dto.getEmail());
        payload.put("subject", dto.getSubject());
        payload.put("content", dto.getContent());
        payload.put("isHtml", dto.getIsHtml());
        return alarmNotifier.send(payload);
    }

    @Override
    public Integer batchSendAlarm(List<String> emails, String subject, String content) {
        if (emails == null || emails.isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (String email : emails) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "CUSTOM");
            payload.put("recipient", email);
            payload.put("subject", subject);
            payload.put("content", content);
            if (alarmNotifier.send(payload)) {
                sent++;
            }
        }
        return sent;
    }

    @Override
    public Boolean sendTaskFailureAlarm(String taskName, String errorMsg, List<String> emails) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "TASK_FAILURE");
        payload.put("jobName", taskName);
        payload.put("error", errorMsg);
        payload.put("recipients", emails);
        return alarmNotifier.send(payload);
    }

    @Override
    public Boolean sendTaskTimeoutAlarm(String taskName, Long timeoutSeconds, List<String> emails) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "TASK_TIMEOUT");
        payload.put("jobName", taskName);
        payload.put("timeoutSeconds", timeoutSeconds);
        payload.put("recipients", emails);
        return alarmNotifier.send(payload);
    }
}
