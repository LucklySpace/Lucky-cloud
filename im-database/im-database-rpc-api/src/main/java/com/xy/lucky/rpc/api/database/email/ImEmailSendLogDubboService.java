package com.xy.lucky.rpc.api.database.email;

import com.xy.lucky.domain.po.ImEmailSendLogPo;

/**
 * 邮件发送记录 Dubbo 服务：im-push 通知中心 EMAIL 渠道落库入口。
 *
 * <p>EMAIL 渠道同步 SMTP 投递、一次投递一行（SENT/FAILED），故只有 {@link #record}。
 * 落库失败由调用方 fail-open 吞掉（记录能力不拖累发送）。
 */
public interface ImEmailSendLogDubboService {

    /**
     * 插入一条发送记录。taskId 唯一，重复由唯一索引挡下（幂等返回 true）。
     */
    boolean record(ImEmailSendLogPo log);
}
