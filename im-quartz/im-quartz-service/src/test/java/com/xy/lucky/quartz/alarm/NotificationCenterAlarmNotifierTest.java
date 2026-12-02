package com.xy.lucky.quartz.alarm;

import com.xy.lucky.quartz.domain.TaskInfoEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationCenterAlarmNotifierTest {

    @Test
    void recipientsSplitOnCommaOrSemicolonAndTrim() {
        assertThat(NotificationCenterAlarmNotifier.recipients(" a@x.com , b@x.com;;c@x.com "))
                .extracting(r -> r.getEmail()).containsExactly("a@x.com", "b@x.com", "c@x.com");
    }

    @Test
    void noRecipientOrDisabledMeansNoSendAndNeverThrows() {
        AlarmProperties props = new AlarmProperties();
        NotificationCenterAlarmNotifier notifier = new NotificationCenterAlarmNotifier(props);
        TaskInfoEntity task = new TaskInfoEntity();
        task.setJobName("j");
        task.setJobGroup("g");
        assertThat(notifier.sendEmail("失败", task, Map.of())).isFalse();      // 无 alarmEmail
        task.setAlarmEmail("ops@x.com");
        props.setNotifyCenterEnabled(false);
        assertThat(notifier.sendEmail("失败", task, Map.of())).isFalse();      // 通道关闭
        props.setNotifyCenterEnabled(true);
        // 未注入 Dubbo 引用(null)→ NPE 被吞,返回 false 而非抛出
        assertThat(notifier.sendEmail("失败", task, Map.of("error", "boom"))).isFalse();
    }
}
