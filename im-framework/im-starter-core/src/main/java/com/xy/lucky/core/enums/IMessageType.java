package com.xy.lucky.core.enums;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * IMessageType —— IM 协议的<b>信令 / 信封码</b>枚举，驱动连接层与客户端 core 的顶层路由分发。
 *
 * <p>只承载两类：<b>协议信令</b>（认证/连接/心跳/确认/通知）与<b>消息信封类型</b>（单聊/群聊/通话/操作）。
 * 边界（对标主流 IM，避免信令码空间被无关维度污染）：
 * <ul>
 *   <li>消息体的<b>内容类型</b>见 {@link IMessageContentType}（text/image/群操作子类型 400-421/消息操作 450-459…）。</li>
 *   <li><b>音视频通话子信令</b>（发起/接听/挂断/candidate…）走 {@code VIDEO_MESSAGE(1002)} 信封内的 body
 *       （客户端 CallType），不占独立信令码。</li>
 *   <li>好友、文件、表情反应、用户类别等经 HTTP + 业务通知(903) / 消息操作(1006) 承载，均不在此枚举。</li>
 * </ul>
 * 码值即前后端线缆契约，<b>不可随意变动</b>；新增只追加、下线只删除（勿复用旧码）。
 */
public enum IMessageType {

    /* 系统 / 协议 */
    ERROR(-1, "协议错误/非法数据包"),
    SUCCESS(0, "成功响应"),

    /* 认证 (100-199) */
    LOGIN(100, "登录"),
    LOGOUT(101, "退出登录"),
    LOGIN_EXPIRED(102, "登录过期"),
    REFRESH_TOKEN(103, "刷新 Token"),
    FORCE_LOGOUT(104, "强制下线"),
    TOKEN_ERROR(105, "Token 错误"),
    NOT_LOGIN(106, "未登录"),
    LOGIN_FAILED_TOO_MANY_TIMES(107, "登录失败次数过多"),

    /* 连接 / 会话 (200-299) */
    REGISTER(200, "用户注册"),
    CONNECT(201, "建立连接"),
    DISCONNECT(202, "断开连接"),
    HEART_BEAT_PING(206, "心跳"),
    HEART_BEAT_PONG(207, "心跳响应"),
    HEART_BEAT_FAILED(208, "心跳失败"),
    REGISTER_SUCCESS(209, "注册成功"),
    REGISTER_FAILED(210, "注册失败"),
    READ_CURSOR_UPDATED(211, "已读游标更新"),

    /* 上行确认 (300-399) */
    ACK(300, "确认"),
    ACK_RESP(301, "确认响应"),
    SEND_FAILED(304, "上行发送失败"),

    /* 通知 (900-999) */
    SYSTEM_NOTIFICATION(900, "系统通知"),
    BUSINESS_NOTIFICATION(903, "业务通知"),

    /* 消息信封 (1000+) */
    SINGLE_MESSAGE(1000, "单聊消息"),
    GROUP_MESSAGE(1001, "群聊消息"),
    VIDEO_MESSAGE(1002, "音视频通话信令"),
    GROUP_OPERATION(1005, "群组操作（通用）"),
    MESSAGE_OPERATION(1006, "消息操作（通用）"),

    /* 保底 */
    UNKNOWN(9999, "未知指令");

    /** code -> 枚举 的 O(1) 查找表（初始化一次）。 */
    private static final Map<Integer, IMessageType> CODE_MAP =
            Stream.of(values()).collect(Collectors.toMap(IMessageType::getCode, e -> e));

    private final Integer code;
    private final String description;

    IMessageType(Integer code, String description) {
        this.code = code;
        this.description = description;
    }

    public Integer getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /** 根据 code 获取枚举（Optional 风格），null/未命中返回空。 */
    public static Optional<IMessageType> fromCode(Integer code) {
        return code == null ? Optional.empty() : Optional.ofNullable(CODE_MAP.get(code));
    }

    /** 根据 code 获取枚举，null/未命中返回 null（分发路径使用）。 */
    public static IMessageType getByCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }

    @Override
    public String toString() {
        return code + ":" + name() + "(" + description + ")";
    }
}
