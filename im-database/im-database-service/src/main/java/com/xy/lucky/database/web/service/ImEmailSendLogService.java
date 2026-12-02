package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImEmailSendLogMapper;
import com.xy.lucky.domain.po.ImEmailSendLogPo;
import com.xy.lucky.rpc.api.database.email.ImEmailSendLogDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.dao.DuplicateKeyException;

/**
 * 邮件发送记录服务（Dubbo provider，业务库 im-core）。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class ImEmailSendLogService extends ServiceImpl<ImEmailSendLogMapper, ImEmailSendLogPo>
        implements ImEmailSendLogDubboService {

    @Override
    public boolean record(ImEmailSendLogPo log) {
        try {
            return super.save(log);
        } catch (DuplicateKeyException e) {
            // taskId 唯一：重复记录幂等忽略
            return true;
        }
    }
}
