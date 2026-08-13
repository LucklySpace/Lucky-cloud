package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSmsSendLogMapper;
import com.xy.lucky.domain.po.ImSmsSendLogPo;
import com.xy.lucky.rpc.api.database.sms.ImSmsSendLogDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.dao.DuplicateKeyException;

/**
 * 短信发送记录服务（Dubbo provider，业务库 im-core）。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class ImSmsSendLogService extends ServiceImpl<ImSmsSendLogMapper, ImSmsSendLogPo>
        implements ImSmsSendLogDubboService {

    @Override
    public boolean record(ImSmsSendLogPo log) {
        try {
            return super.save(log);
        } catch (DuplicateKeyException e) {
            // taskId 唯一：重复受理(极少,如重试重投)幂等忽略,不视为错误
            return true;
        }
    }

    @Override
    public int updateStatus(ImSmsSendLogPo fields, String taskId) {
        LambdaUpdateWrapper<ImSmsSendLogPo> update = new LambdaUpdateWrapper<ImSmsSendLogPo>()
                .eq(ImSmsSendLogPo::getTaskId, taskId)
                .set(ImSmsSendLogPo::getStatus, fields.getStatus())
                .set(fields.getChannel() != null, ImSmsSendLogPo::getChannel, fields.getChannel())
                .set(fields.getLane() != null, ImSmsSendLogPo::getLane, fields.getLane())
                .set(fields.getAttempts() != null, ImSmsSendLogPo::getAttempts, fields.getAttempts())
                .set(fields.getErrorCode() != null, ImSmsSendLogPo::getErrorCode, fields.getErrorCode())
                .set(fields.getErrorMsg() != null, ImSmsSendLogPo::getErrorMsg, fields.getErrorMsg())
                .set(fields.getSentAt() != null, ImSmsSendLogPo::getSentAt, fields.getSentAt());
        return super.getBaseMapper().update(null, update);
    }
}
