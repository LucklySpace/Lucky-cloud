package com.xy.lucky.rpc.api.database.loginaudit;

import com.xy.lucky.domain.po.ImLoginAuditPo;

import java.util.List;

/**
 * 登录审计 Dubbo 服务：im-auth 落库入口 + 检测所需的历史读取。
 */
public interface ImLoginAuditDubboService {

    /** 落一条登录审计（成功/挑战/失败）。落库失败由调用方 fail-open 吞掉。 */
    boolean record(ImLoginAuditPo audit);

    /**
     * 读取某用户最近 N 条成功登录审计（用于会话/设备治理与自助安全展示）。
     * 按 create_time 倒序。
     */
    List<ImLoginAuditPo> recentByUser(Long userId, int limit);
}
