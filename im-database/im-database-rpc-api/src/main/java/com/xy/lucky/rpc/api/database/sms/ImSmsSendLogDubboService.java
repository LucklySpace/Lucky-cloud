package com.xy.lucky.rpc.api.database.sms;

import com.xy.lucky.domain.po.ImSmsSendLogPo;

/**
 * 短信发送记录 Dubbo 服务：im-push 通知中心 SMS 渠道落库入口。
 *
 * <p>受理与投递终态分两次写：受理时 {@link #record} 插一条 ACCEPTED；投递成功/失败/过期时
 * {@link #updateStatus} 按 taskId 回改终态。落库失败由调用方 fail-open 吞掉（记录能力不拖累发送）。
 */
public interface ImSmsSendLogDubboService {

    /**
     * 插入一条发送记录（受理时 ACCEPTED）。taskId 唯一，重复受理由唯一索引挡下。
     *
     * @return 是否插入成功
     */
    boolean record(ImSmsSendLogPo log);

    /**
     * 按 taskId 回改投递终态（SENT/FAILED/DEAD/EXPIRED + 渠道/轮数/错误/发出时间）。
     *
     * @param fields 仅承载待更新字段的 PO（channel/status/attempts/errorCode/errorMsg/lane/sentAt）
     * @param taskId 受理时分配的任务 ID
     * @return 命中并更新的行数（0 表示无对应受理记录）
     */
    int updateStatus(ImSmsSendLogPo fields, String taskId);
}
