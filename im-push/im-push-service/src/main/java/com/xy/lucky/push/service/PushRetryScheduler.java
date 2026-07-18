package com.xy.lucky.push.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PushRetryScheduler {

    private final PushTaskService pushTaskService;

    @Scheduled(fixedDelayString = "${lucky.im.push.retry-scan-interval-ms:30000}")
    public void dispatchDueRetries() {
        int count = pushTaskService.dispatchDueRetries();
        if (count > 0 && log.isDebugEnabled()) {
            log.debug("离线推送重试任务已提交: count={}", count);
        }
    }
}
