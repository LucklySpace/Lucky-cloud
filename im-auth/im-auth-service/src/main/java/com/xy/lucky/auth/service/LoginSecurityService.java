package com.xy.lucky.auth.service;

/**
 * 登录安全评估：异地登录 / 换设备登录识别与二次验证挑战。
 *
 * <p>数据面为 Redis 用户登录画像（已知设备 Hash + 常用省份 Hash，均为 String 承载，
 * 不与 im-connect 的对象序列化注册表混用键空间）。评估在登录认证通过后、签发令牌前进行。
 */
public interface LoginSecurityService {

    /**
     * 将外部风控决策收敛为现有短信二次验证流程，不另造票据协议。
     */
    Assessment challenge(LoginContext context, Reason reason);

    /**
     * 登录环境快照（认证通过后由登录主链路构造）。
     *
     * @param userId      已认证用户
     * @param deviceKey   设备身份键：客户端指纹优先，缺省退化为 X-Device-Id
     * @param deviceName  展示名（可空）
     * @param deviceType  desktop/mobile/web（可空）
     * @param clientIp    客户端 IP
     * @param regionId    IP 归属省级区划 ID；内网/解析失败为 null（此时跳过异地判断）
     */
    record LoginContext(String userId, String deviceKey, String deviceName, String deviceType,
                        String clientIp, Integer regionId) {
    }

    /**
     * 评估结果：{@code reason == null} 表示放行；否则须走二次验证，{@code ticket} 为挑战票据，
     * {@code maskedMobile} 为验证码接收手机号掩码。
     */
    record Assessment(Reason reason, String ticket, String maskedMobile) {
        public static final Assessment PASS = new Assessment(null, null, null);

        public boolean needVerify() {
            return reason != null;
        }
    }

    /**
     * 评估本次登录风险。放行时（含首次登录建档、开关关闭、未绑手机号降级）由实现负责记录画像。
     */
    Assessment assess(LoginContext context);

    /** 触发二次验证的原因。 */
    enum Reason {NEW_DEVICE, NEW_REGION, RISK_CONTROL}

    /** 按票据向绑定手机发送验证码（客户端不接触明文手机号）。 */
    boolean sendVerifySms(String ticket);

    /**
     * 校验验证码并消费票据。
     *
     * @return 票据对应的登录上下文（校验通过；实现同时把设备记入画像）
     * @throws com.xy.lucky.security.exception.AuthenticationFailException 票据无效/验证码错误
     */
    LoginContext verifyAndConsume(String ticket, String code);

    /** 登录成功后记录画像（异步幂等；known device 更新 lastSeen，新省份并入常用地）。 */
    void recordLogin(LoginContext context);
}
