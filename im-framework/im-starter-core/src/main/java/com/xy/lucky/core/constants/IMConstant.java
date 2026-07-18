package com.xy.lucky.core.constants;


/**
 * IM 业务全局常量
 */
public final class IMConstant {

    public static final String SYSTEM = "000000";

    /**
     * HTTP 请求头中的授权字段
     */
    public static final String AUTH_TOKEN_HEADER = "Authorization";

    /**
     * 网关鉴权后注入的可信用户 ID 请求头。
     * <p>{@code GatewayAuthFilter} 用 {@code headers.set(...)} 写入，会覆盖客户端伪造的同名头，
     * 因此下游服务可直接信任；取值须与网关的 {@code lucky.gateway.auth.user-header} 保持一致。</p>
     */
    public static final String USER_ID_HEADER = "X-User-Id";

    // ------------------------------------------------------------------------
    // Token 相关
    // ------------------------------------------------------------------------
    /**
     * 访问令牌参数名
     */
    public static final String ACCESS_TOKEN_PARAM = "accessToken";
    /**
     * 刷新令牌参数名
     */
    public static final String REFRESH_TOKEN_PARAM = "refreshToken";
    /**
     * Bearer 前缀
     */
    public static final String BEARER_PREFIX = "Bearer ";
    /**
     * Redis 中存储在线用户信息的 key 前缀
     */
    public static final String USER_CACHE_PREFIX = "im:user:";

    /**
     * 「本人在线设备发生变化」的业务通知 eventType（登录接入 / 断开清理时下发）。
     *
     * <p>放在 core 而不是 im-business 的 {@code NotificationEventType}：**发射方是 im-connect**
     * （只有连接层知道谁连上/断开了），而它够不到 im-business 的枚举。两处必须是同一个字符串，
     * 故以此常量为准——`NotificationEventType.DEVICE_ONLINE_CHANGED` 直接引用它，
     * 枚举那份仍是前后端共享词汇表的单一入口。
     *
     * <p>客户端按 {@code device.} 前缀路由（收到即重拉设备列表）。它是**纯实时刷新触发器**：
     * 不持久化、不补发——离线期间攒下的「某端上线了」重放出来毫无意义，只会让列表抖动。
     */
    public static final String EVENT_DEVICE_ONLINE_CHANGED = "device.online.changed";

    // ------------------------------------------------------------------------
    // 用户缓存、消息队列相关
    // ------------------------------------------------------------------------
    /**
     * RabbitMQ 交换机名称
     */
    public static final String MQ_EXCHANGE_NAME = "IM-SERVER";
    /**
     * RabbitMQ 路由键前缀
     */
    public static final String MQ_ROUTERKEY_PREFIX = "IM-ROUTER-";
    /**
     * Feign 内部调用标识
     */
    public static final String INTERNAL_CALL_FLAG = "Internal calls";
    /**
     * 登录手机号前缀
     */
    public static final String SMS_KEY_PREFIX = "IM-LOGIN-SMS-";

    // ------------------------------------------------------------------------
    // 登录
    // ------------------------------------------------------------------------
    /**
     * 表单登录 authType 值
     */
    public static final String AUTH_TYPE_FORM = "form";
    /**
     * 短信登录 authType 值
     */
    public static final String AUTH_TYPE_SMS = "sms";
    /**
     * 二维码登录 authType 值
     */
    public static final String AUTH_TYPE_QR = "scan";
    /**
     * Redis key 前缀：登录二维码
     */
    public static final String QRCODE_KEY_PREFIX = "IM-LOGIN-QRCODE-";

    // ------------------------------------------------------------------------
    // 二维码登录状态
    // ------------------------------------------------------------------------
    /**
     * 二维码状态：待扫描
     */
    public static final String QRCODE_PENDING = "PENDING";
    /**
     * 二维码状态：已扫描待授权
     */
    public static final String QRCODE_SCANNED = "SCANNED";
    /**
     * 二维码状态：已授权
     */
    public static final String QRCODE_AUTHORIZED = "AUTHORIZED";
    /**
     * 二维码状态：已过期
     */
    public static final String QRCODE_EXPIRED = "EXPIRED";
    /**
     * 二维码状态：无效
     */
    public static final String QRCODE_INVALID = "INVALID";
    /**
     * 二维码状态：发生错误
     */
    public static final String QRCODE_ERROR = "ERROR";
    /**
     * 通用成功状态
     */
    public static final String STATUS_SUCCESS = "success";

    // ------------------------------------------------------------------------
    // 通用响应状态
    // ------------------------------------------------------------------------
    /**
     * 通用失败状态
     */
    public static final String STATUS_ERROR = "error";

    // 用户名称
    public static final String IM_USER = "userId";

    // 设备类型
    public static final String IM_DEVICE_TYPE = "deviceType";

    // 客户端真实 IP（握手时由可信代理头解析并绑定到连接）
    public static final String IM_CLIENT_IP = "clientIp";


    private IMConstant() {
        // 私有构造，防止实例化 
    }

}


