package com.xy.lucky.general.response.domain;


import com.xy.lucky.general.response.service.I18nService;
import lombok.Getter;

import java.util.EnumMap;
import java.util.Map;

/**
 * 全局响应状态码枚举（支持国际化）。
 *
 * <h2>编码规范</h2>
 * 除通用 HTTP 层沿用标准三位码外，业务错误码统一采用 8 位结构：
 *
 * <pre>
 *     1   MM   BB   SSS
 *     │   │    │    └──── 错误明细码（3 位，对齐 HTTP 语义）
 *     │   │    └───────── 业务域码（2 位，模块内的业务子域）
 *     │   └────────────── 模块码（2 位，微服务 / 大模块）
 *     └────────────────── 固定前缀 1（错误码标识，避免前导零丢失）
 * </pre>
 *
 * <h3>模块码（MM）</h3>
 * <ul>
 *     <li>01 通用 / 框架（common）</li>
 *     <li>02 认证鉴权（im-starter-security）</li>
 *     <li>03 连接网关（im-connect：netty / mq / nacos）</li>
 *     <li>04 消息服务（im-message）</li>
 *     <li>05 对象存储（im-oss）</li>
 *     <li>06 平台服务（im-platform）</li>
 *     <li>07 接入网关（im-gateway：鉴权 / 签名 / 风控）</li>
 *     <li>08 社交业务（im-business）</li>
 *     <li>09 位置服务（im-lbs）</li>
 *     <li>10 日志服务（im-logging）</li>
 *     <li>11 加解密（im-starter-crypto）</li>
 *     <li>12 发号器（im-leaf）</li>
 *     <li>13 数据访问（im-database）</li>
 * </ul>
 *
 * <p>说明：im-connect 面向客户端的错误走 WebSocket 协议枚举 {@code IMessageType}（非本枚举），
 * 故此处仅收敛其基础设施类错误码。</p>
 *
 * <h3>错误明细码（SSS）约定</h3>
 * 400 参数非法 · 401 凭证无效 · 403 无权限 · 404 资源不存在 · 409 冲突/已存在 ·
 * 410 已失效/已过期 · 422+ 业务规则不可处理（同类顺延） · 429 触发限流 ·
 * 500 操作失败/内部错误 · 503 依赖不可用。
 *
 * <h3>使用约定</h3>
 * <ul>
 *     <li>明确的业务语义错误 → 使用对应细粒度码，文案取 i18n（如 {@link #GROUP_NOT_FOUND}）。</li>
 *     <li>大量“创建/更新/保存失败”等偶发性持久化错误 → 复用各域 {@code *_OPERATION_FAILED}，
 *         并把人类可读明细作为 message 传入，便于排查。</li>
 *     <li>字段级参数校验（xxx 不能为空）→ 复用通用 {@link #PARAM_ERROR} + 明细。</li>
 * </ul>
 */
@Getter
public enum ResultCode implements IResult {

    // ==================== 通用 / HTTP（保留标准码） ====================
    SUCCESS(200, "result.success"),                           // 请求成功
    FAIL(-1, "result.fail"),                                  // 请求失败（未分类）
    BAD_REQUEST(400, "http.bad_request"),                     // 错误的请求（参数不合法）
    UNAUTHORIZED(401, "http.unauthorized"),                   // 未授权或授权已过期
    FORBIDDEN(403, "http.forbidden"),                         // 没有访问权限
    NOT_FOUND(404, "http.not_found"),                         // 请求资源不存在
    INTERNAL_SERVER_ERROR(500, "http.internal_server_error"), // 服务器内部错误
    SERVICE_UNAVAILABLE(503, "http.service_unavailable"),     // 服务不可用

    // ==================== 01 通用业务（跨模块） ====================
    PARAM_ERROR(100400, "common.param_error"),              // 参数不合法
    ILLEGAL_STATE(100409, "common.illegal_state"),          // 非法状态
    NO_PERMISSION(100403, "common.no_permission"),          // 无权限访问该资源或操作
    REQUEST_DATA_TOO_LARGE(100413, "common.data_too_large"),// 请求数据过大，被拒绝处理
    TOO_MANY_REQUESTS(100429, "common.too_many_requests"),  // 请求过于频繁
    BUSINESS_ERROR(100500, "common.business_error"),        // 通用业务处理失败
    SERVICE_EXCEPTION(100503, "common.service_exception"),  // 服务异常，请稍后再试

    // ==================== 02 认证鉴权 ====================
    // ---- BB=01 认证 ----
    AUTH_VALIDATION_INCOMPLETE(201400, "auth.validation_incomplete"), // 验证信息不完整
    AUTH_NOT_ACCOUNT_OWNER(201406, "auth.not_account_owner"),         // 只能操作本人账户
    AUTH_QRCODE_DUPLICATE(201421, "auth.qrcode_duplicate"),           // 二维码重复生成，请勿频繁操作
    AUTH_RATE_LIMITED(201431, "auth.rate_limited"),                   // 操作过于频繁，请稍后再试
    AUTH_TOKEN_SIGN_FAILED(201501, "auth.token_sign_failed"),         // 令牌签发失败
    AUTH_CRYPTO_FAILED(201502, "auth.crypto_failed"),                 // 认证加解密失败
    AUTH_OPERATION_FAILED(201503, "auth.operation_failed"),           // 认证服务处理失败
    AUTH_INVALID_CREDENTIALS(201401, "auth.invalid_credentials"),     // 用户名或密码错误
    AUTH_AUTHENTICATION_FAILED(201402, "auth.authentication_failed"), // 身份验证失败
    AUTH_ACCOUNT_DISABLED(201403, "auth.account_disabled"),           // 账户已被禁用
    AUTH_ACCOUNT_NOT_FOUND(201404, "auth.account_not_found"),         // 账户不存在
    AUTH_UNSUPPORTED_TYPE(201405, "auth.unsupported_type"),           // 不支持的认证方式
    AUTH_USER_OFFLINE(201408, "auth.user_offline"),                   // 对方当前不在线
    AUTH_ACCOUNT_ALREADY_EXIST(201409, "auth.account_already_exist"), // 账户已存在
    AUTH_TOKEN_IS_NULL(201410, "auth.token_is_null"),                 // 缺少 Token
    AUTH_TOKEN_IS_INVALID(201411, "auth.token_is_invalid"),           // 无效的 Token
    AUTH_TOKEN_EXPIRED(201412, "auth.token_expired"),                 // 令牌已过期
    AUTH_TOKEN_REUSE_DETECTED(201413, "auth.token_reuse_detected"),   // 检测到令牌重用攻击
    AUTH_TOKEN_FAMILY_REVOKED(201414, "auth.token_family_revoked"),   // 令牌族已被撤销
    AUTH_TOKEN_VERSION_INVALID(201415, "auth.token_version_invalid"), // 令牌版本已失效
    AUTH_TOKEN_NEED_RELOGIN(201416, "auth.token_need_relogin"),       // 令牌已达绝对过期时间，需重新登录
    AUTH_QRCODE_IS_INVALID(201417, "auth.qrcode_is_invalid"),         // 二维码无效或已过期
    AUTH_DEVICE_MISMATCH(201419, "auth.device_mismatch"),             // 设备不匹配
    AUTH_DEVICE_KICKED(201420, "auth.device_kicked"),                 // 设备已被踢出
    AUTH_ACCOUNT_LOCKED(201423, "auth.account_locked"),               // 账户已被锁定
    AUTH_ACCOUNT_EXPIRED(201424, "auth.account_expired"),             // 账户已过期
    AUTH_CREDENTIALS_EXPIRED(201425, "auth.credentials_expired"),     // 登录凭证已过期
    AUTH_CAPTCHA_ERROR(201426, "auth.captcha_error"),                 // 验证码错误
    AUTH_SECOND_VERIFY_REQUIRED(201427, "auth.second_verify_required"), // 异地/新设备登录，需二次验证
    AUTH_VERIFY_TICKET_INVALID(201428, "auth.verify_ticket_invalid"),   // 二次验证请求无效或已过期
    AUTH_EXCESSIVE_LOGIN_FAILURES(201429, "auth.excessive_login_failures"), // 登录失败次数过多
    AUTH_CAPTCHA_LOCKED(201430, "auth.captcha_locked"),               // 验证码校验失败次数过多，已暂时锁定
    AUTH_SMS_ERROR(201500, "auth.sms_error"),                         // 短信发送失败
    // ---- BB=02 OAuth2 授权 ----
    AUTH_OAUTH_INVALID_REQUEST(202400, "auth.oauth.invalid_request"),           // 无效的 OAuth2 请求参数
    AUTH_OAUTH_ACCESS_TOKEN_INVALID(202401, "auth.oauth.access_token_invalid"), // 访问令牌缺失或无效
    AUTH_OAUTH_INVALID_CLIENT(202403, "auth.oauth.invalid_client"),             // 无效的 OAuth2 客户端
    AUTH_OAUTH_REDIRECT_URI_MISMATCH(202405, "auth.oauth.redirect_uri_mismatch"), // 回调地址未注册或不匹配
    AUTH_OAUTH_INVALID_SCOPE(202406, "auth.oauth.invalid_scope"),               // 请求的授权范围超出许可
    AUTH_OAUTH_INVALID_PKCE(202407, "auth.oauth.invalid_pkce"),                 // PKCE 校验失败
    AUTH_OAUTH_UNSUPPORTED_RESPONSE_TYPE(202422, "auth.oauth.unsupported_response_type"), // 不支持的响应类型
    AUTH_OAUTH_UNSUPPORTED_GRANT_TYPE(202423, "auth.oauth.unsupported_grant_type"),       // 不支持的授权类型

    // ==================== 03 连接网关 ====================
    NETTY_ERROR(301500, "connect.netty_error"),             // 连接层异常
    MQ_ERROR(302500, "connect.mq_error"),                   // 消息队列异常
    NACOS_ERROR(303500, "connect.nacos_error"),             // 注册中心异常

    // ==================== 04 消息服务 im-message ====================
    // ---- BB=01 会话 ----
    MSG_CHAT_NOT_FOUND(401404, "msg.chat.not_found"),                 // 会话不存在
    MSG_CHAT_FORBIDDEN(401403, "msg.chat.forbidden"),                 // 无权访问该会话
    MSG_CHAT_TYPE_MISMATCH(401422, "msg.chat.type_mismatch"),         // 会话类型不匹配
    MSG_CHAT_MUTED(401423, "msg.chat.muted"),                         // 当前会话已被禁言
    MSG_CHAT_OPERATION_FAILED(401500, "msg.chat.operation_failed"),   // 会话操作失败
    // ---- BB=02 单聊消息 ----
    MSG_NOT_FOUND(402404, "msg.not_found"),                           // 消息不存在
    MSG_UNSUPPORTED_OPERATION(402422, "msg.unsupported_operation"),   // 不支持的消息操作类型
    MSG_RECALL_TIMEOUT(402423, "msg.recall_timeout"),                 // 消息已超过可撤回时间窗口
    MSG_RECALL_NOT_BELONG(402424, "msg.recall_not_belong"),           // 待撤回消息不属于当前会话
    MSG_EDIT_AFTER_RECALL(402425, "msg.edit_after_recall"),           // 已撤回消息不支持编辑
    MSG_EDIT_OPERATOR_MISMATCH(402426, "msg.edit_operator_mismatch"), // 编辑者与操作者不一致
    MSG_CONTENT_HAS_SENSITIVE(402427, "msg.content_has_sensitive"),   // 消息包含违禁内容，拒绝发送
    MSG_OPERATION_FAILED(402500, "msg.operation_failed"),             // 消息操作失败
    // ---- BB=03 群聊消息 ----
    MSG_GROUP_FORBIDDEN(403403, "msg.group.forbidden"),               // 无权限撤回群成员消息
    MSG_GROUP_NOT_FOUND(403404, "msg.group.not_found"),               // 群组不存在或无有效成员
    MSG_GROUP_MUTED(403423, "msg.group.muted"),                       // 当前群聊已被禁言
    MSG_GROUP_CONTENT_RESTRICTED(403424, "msg.group.content_restricted"), // 成员策略限制该类型内容发送
    MSG_GROUP_OPERATION_FAILED(403500, "msg.group.operation_failed"), // 群聊消息操作失败

    // ==================== 05 对象存储 im-oss（BB=01 文件） ====================
    FILE_NOT_FOUND(501404, "file.not_found"),                         // 文件不存在
    FILE_ALREADY_UPLOADING(501409, "file.already_uploading"),         // 文件已在上传中
    FILE_ALREADY_MERGED(501410, "file.already_merged"),               // 文件已完成合并
    FILE_MD5_MISMATCH(501422, "file.md5_mismatch"),                   // 文件 MD5 校验失败
    FILE_NOT_COMPLETED(501423, "file.not_completed"),                 // 文件尚未上传完成
    FILE_CHUNK_INVALID(501424, "file.chunk_invalid"),                 // 分片信息异常
    FILE_CONTENT_ILLEGAL(501425, "file.content_illegal"),             // 文件包含违规内容
    FILE_INITIALIZING(501429, "file.initializing"),                   // 上传任务正在初始化，请稍后重试
    FILE_OPERATION_FAILED(501500, "file.operation_failed"),           // 文件操作失败

    // ==================== 06 平台服务 im-platform ====================
    // ---- BB=01 地址 ----
    ADDRESS_INVALID(601400, "platform.address.invalid"),              // 地址参数非法
    ADDRESS_OPERATION_FAILED(601500, "platform.address.operation_failed"), // 地址服务处理失败
    // ---- BB=02 表情 ----
    EMOJI_NOT_FOUND(602404, "platform.emoji.not_found"),              // 表情不存在
    EMOJI_OPERATION_FAILED(602500, "platform.emoji.operation_failed"),// 表情处理失败
    // ---- BB=03 语言包 ----
    LANGUAGE_PACK_NOT_FOUND(603404, "platform.language_pack.not_found"),      // 语言包不存在
    LANGUAGE_PACK_FILE_MISSING(603422, "platform.language_pack.file_missing"),// 语言包未上传文件
    LANGUAGE_PACK_OPERATION_FAILED(603500, "platform.language_pack.operation_failed"), // 语言包处理失败
    // ---- BB=04 通知 ----
    NOTIFY_PROVIDER_UNSUPPORTED(604422, "platform.notify.provider_unsupported"), // 不支持的通知供应商
    NOTIFY_PROVIDER_UNCONFIGURED(604423, "platform.notify.provider_unconfigured"), // 通知供应商未配置
    NOTIFY_SERVICE_DISABLED(604424, "platform.notify.service_disabled"),     // 通知服务未启用
    NOTIFY_OPERATION_FAILED(604500, "platform.notify.operation_failed"),     // 通知服务处理失败
    // ---- BB=05 发布 ----
    RELEASE_NOT_FOUND(605404, "platform.release.not_found"),          // 指定的版本不存在
    RELEASE_ASSET_DUPLICATE(605409, "platform.release.asset_duplicate"), // 已存在相同平台资产，请勿重复上传
    RELEASE_FILE_EMPTY(605422, "platform.release.file_empty"),        // 上传的文件为空
    RELEASE_OPERATION_FAILED(605500, "platform.release.operation_failed"),   // 发布处理失败
    // ---- BB=06 短链 ----
    SHORT_LINK_NOT_FOUND(606404, "platform.short_link.not_found"),    // 短码不存在
    SHORT_LINK_URL_INVALID(606422, "platform.short_link.url_invalid"),// URL 非法或不受支持
    SHORT_LINK_OPERATION_FAILED(606500, "platform.short_link.operation_failed"), // 短链处理失败
    // ---- BB=07 更新 ----
    UPDATE_MD5_MISMATCH(607422, "platform.update.md5_mismatch"),      // 更新包 MD5 校验失败
    UPDATE_OPERATION_FAILED(607500, "platform.update.operation_failed"), // 更新处理失败

    // ==================== 07 接入网关 im-gateway ====================
    // ---- BB=01 接入鉴权 ----
    GATEWAY_TOKEN_MISSING(701401, "gateway.token_missing"),           // 缺少访问令牌
    GATEWAY_TOKEN_INVALID(701402, "gateway.token_invalid"),           // 无效的访问令牌
    GATEWAY_TOKEN_USER_INVALID(701403, "gateway.token_user_invalid"), // 令牌用户信息无效
    GATEWAY_TOKEN_REVOKED(701404, "gateway.token_revoked"),           // 令牌已被吊销
    GATEWAY_AUTH_SYSTEM_ERROR(701500, "gateway.auth_system_error"),   // 网关鉴权系统异常
    // ---- BB=02 风控 / 签名 / 防重放 ----
    GATEWAY_NONCE_MISSING(702400, "gateway.nonce_missing"),           // 缺少随机数或时间戳
    GATEWAY_IP_BANNED(702403, "gateway.ip_banned"),                   // 来源 IP 已被封禁
    GATEWAY_TIMESTAMP_INVALID(702421, "gateway.timestamp_invalid"),   // 请求时间戳超出允许范围
    GATEWAY_SIGNATURE_INVALID(702422, "gateway.signature_invalid"),   // 请求签名校验失败
    GATEWAY_REPLAY_DETECTED(702423, "gateway.replay_detected"),       // 检测到重放攻击
    GATEWAY_RATE_LIMITED(702429, "gateway.rate_limited"),             // 触发限流，请稍后重试
    GATEWAY_DEGRADED(702503, "gateway.degraded"),                     // 服务降级，请稍后重试

    // ==================== 08 社交业务 im-business ====================
    // ---- BB=01 用户 ----
    USER_DISABLED(801403, "business.user.disabled"),                  // 账号已被禁用
    USER_NOT_FOUND(801404, "business.user.not_found"),                // 用户不存在
    USER_OPERATION_FAILED(801500, "business.user.operation_failed"),  // 用户操作失败
    // ---- BB=02 群组 ----
    GROUP_PERMISSION_DENIED(802403, "business.group.permission_denied"),    // 无权限操作该群
    GROUP_NOT_FOUND(802404, "business.group.not_found"),              // 群组不存在
    GROUP_NAME_DUPLICATE(802409, "business.group.name_duplicate"),    // 群名称已存在
    GROUP_ALREADY_DISBANDED(802410, "business.group.already_disbanded"), // 群组已解散
    GROUP_OWNER_INVALID(802422, "business.group.owner_invalid"),      // 群主无效
    GROUP_OWNER_TRANSFER_SELF(802423, "business.group.owner_transfer_self"), // 群主不能转让给自己
    GROUP_MEMBER_LIMIT_EXCEEDED(802424, "business.group.member_limit_exceeded"), // 超过群成员上限
    GROUP_CONTENT_HAS_SENSITIVE(802425, "business.group.content_has_sensitive"), // 群组相关内容存在敏感词
    GROUP_MEMBER_NOT_IN(802426, "business.group.member_not_in"),      // 用户不在群聊中
    GROUP_OWNER_CANNOT_QUIT(802427, "business.group.owner_cannot_quit"), // 群主不可退出群聊
    GROUP_ADMIN_ONLY_OWNER(802428, "business.group.admin_only_owner"),// 只有群主可以设置管理员
    GROUP_CANNOT_REMOVE_ADMIN(802429, "business.group.cannot_remove_admin"), // 管理员无法移除群主或其他管理员
    GROUP_REMOVE_SELF(802430, "business.group.remove_self"),          // 不能移除自己
    GROUP_JOIN_WAY_INVALID(802431, "business.group.join_way_invalid"),// 无效的加入方式
    GROUP_MUTED(802432, "business.group.muted"),                      // 当前群聊已被禁言
    GROUP_CANNOT_MUTE_ADMIN(802433, "business.group.cannot_mute_admin"), // 无法禁言群主或其他管理员
    GROUP_INVITE_EXPIRED(802434, "business.group.invite_expired"),    // 群邀请或申请已过期
    GROUP_APPLY_NOT_FOUND(802435, "business.group.apply_not_found"),  // 群申请不存在
    GROUP_TRANSFER_ONLY_OWNER(802436, "business.group.transfer_only_owner"), // 只有群主可以移交群主
    GROUP_DISBAND_ONLY_OWNER(802437, "business.group.disband_only_owner"),   // 只有群主可以解散群组
    GROUP_OWNER_ROLE_IMMUTABLE(802438, "business.group.owner_role_immutable"), // 不能更改群主的角色
    GROUP_OPERATION_FAILED(802500, "business.group.operation_failed"),// 群组操作失败
    // ---- BB=03 会话 ----
    CHAT_NOT_FOUND(803404, "business.chat.not_found"),                // 会话不存在
    CHAT_MESSAGE_TYPE_UNSUPPORTED(803422, "business.chat.message_type_unsupported"), // 不支持的消息类型
    CHAT_SETTING_REQUIRED(803423, "business.chat.setting_required"),  // 请指定要更新的设置项
    CHAT_OPERATION_FAILED(803500, "business.chat.operation_failed"),  // 会话操作失败
    // ---- BB=06 表情包 ----
    STICKER_NOT_FOUND(806404, "business.sticker.not_found"),          // 表情包不存在
    STICKER_ITEM_NOT_FOUND(806405, "business.sticker.item_not_found"),// 表情不存在
    STICKER_NAME_DUPLICATE(806409, "business.sticker.name_duplicate"),// 已存在同名表情
    STICKER_OPERATION_FAILED(806500, "business.sticker.operation_failed"), // 表情包处理失败
    // ---- BB=07 关系链（好友） ----
    RELATION_APPROVAL_INVALID(807400, "business.relation.approval_invalid"), // 审批状态无效
    RELATION_FRIEND_NOT_FOUND(807404, "business.relation.friend_not_found"), // 好友请求不存在
    RELATION_ALREADY_FRIEND(807409, "business.relation.already_friend"),     // 已是好友
    RELATION_REQUEST_EXPIRED(807410, "business.relation.request_expired"),   // 好友请求已过期
    RELATION_ADD_SELF(807422, "business.relation.add_self"),          // 不能添加自己为好友
    RELATION_REQUEST_SENT(807423, "business.relation.request_sent"),  // 好友请求已发送，请等待对方处理
    RELATION_REQUEST_HANDLED(807424, "business.relation.request_handled"),   // 好友请求已处理
    RELATION_REQUEST_MUTUAL(807425, "business.relation.request_mutual"),     // 对方已向你发送好友请求，请在新的好友中处理
    RELATION_NOT_FRIEND(807426, "business.relation.not_friend"),      // 对方不是您的好友
    RELATION_IN_BLACKLIST(807427, "business.relation.in_blacklist"),  // 消息已发出，但被对方拒收（拉黑）
    RELATION_BUSY(807429, "business.relation.busy"),                  // 操作繁忙，请稍后重试
    RELATION_OPERATION_FAILED(807500, "business.relation.operation_failed"), // 关系链操作失败

    // ==================== 09 位置服务 im-lbs ====================
    LBS_CONTEXT_INVALID(901400, "lbs.context_invalid"),     // 用户未认证或上下文为空
    LBS_ERROR(901500, "lbs.error"),                         // 位置服务处理失败

    // ==================== 10 日志服务 im-logging ====================
    LOGGING_ERROR(101500, "logging.error"),                 // 日志服务处理失败

    // ==================== 11 加解密 im-starter-crypto ====================
    CRYPTO_ERROR(111500, "crypto.error"),                   // 加解密异常
    SIGNATURE_ERROR(112422, "crypto.signature_error"),      // 签名校验失败

    // ==================== 12 发号器 im-leaf ====================
    LEAF_STRATEGY_NOT_FOUND(121404, "leaf.strategy_not_found"),      // 未注册的发号策略
    LEAF_ID_GENERATE_FAILED(121501, "leaf.id_generate_failed"),     // 分布式 ID 生成失败
    LEAF_SEGMENT_EXHAUSTED(121503, "leaf.segment_exhausted"),       // 号段耗尽且预取未就绪
    LEAF_WORKER_ID_UNAVAILABLE(121504, "leaf.worker_id_unavailable"), // 无可用机器号(workerId)
    LEAF_REGISTRY_UNAVAILABLE(121505, "leaf.registry_unavailable"), // 发号依赖(Nacos/Redis)均不可用
    LEAF_WORKER_ID_FENCED(121506, "leaf.worker_id_fenced"),  // workerId 租约丢失，发号已熔断待重分配
    LEAF_ERROR(121500, "leaf.error"),                       // 发号服务处理失败(兜底)

    // ==================== 13 数据访问 im-database ====================
    DB_INNER_FORBIDDEN(1301403, "database.inner_forbidden"),         // 禁止外部访问内部接口
    DB_OPERATION_FAILED(1301500, "database.operation_failed"),       // 数据访问操作失败
    DB_SHARD_INIT_FAILED(1301501, "database.shard_init_failed"),     // 分库分表初始化失败
    DB_DATA_CONVERT_FAILED(1301502, "database.data_convert_failed"), // 数据序列化/反序列化失败

    ;

    // 使用线程安全的Map缓存已解析的消息
    private static final Map<ResultCode, String> messageCache = new EnumMap<>(ResultCode.class);
    // 响应码
    private final int code;
    // 国际化消息键
    private final String messageKey;

    ResultCode(int code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    /**
     * 清除消息缓存，用于支持动态刷新国际化消息
     * 在需要重新加载国际化消息时调用
     */
    public static void clearMessageCache() {
        synchronized (messageCache) {
            messageCache.clear();
        }
    }

    /**
     * 清除指定枚举值的消息缓存
     *
     * @param resultCode 需要清除缓存的枚举值
     */
    public static void clearMessageCache(ResultCode resultCode) {
        synchronized (messageCache) {
            messageCache.remove(resultCode);
        }
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        // 先从缓存中获取消息
        String message = messageCache.get(this);
        if (message != null) {
            return message;
        }

        // 如果缓存中没有，则从I18nService获取并缓存
        synchronized (messageCache) {
            // 双重检查锁定模式，防止重复计算
            message = messageCache.get(this);
            if (message != null) {
                return message;
            }

            // 从 Spring 容器中获取 MessageSource，并根据 Locale 获取消息
            message = I18nService.getMessage(messageKey);
            messageCache.put(this, message);
            return message;
        }
    }
}
