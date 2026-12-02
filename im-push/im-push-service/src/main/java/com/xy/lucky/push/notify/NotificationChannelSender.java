package com.xy.lucky.push.notify;

import com.xy.lucky.rpc.api.push.enums.NotificationChannel;

/**
 * 通知渠道适配 SPI：每种触达方式（PUSH/SMS/EMAIL/INBOX）实现一份，编排层按 {@link #channel()} 路由。
 *
 * <p>实现只负责「把一条已渲染好的消息投给一个目标地址」，不关心模板、多语言、幂等与收件人解析——
 * 那些是编排层 {@code NotificationService} 的职责。新增渠道只需再实现一个本接口的 Bean，编排层零改动。</p>
 */
public interface NotificationChannelSender {

    /** 本实现负责的渠道。 */
    NotificationChannel channel();

    /**
     * 渠道是否可用（配置开关/凭证齐备）。关闭时编排层直接跳过该渠道，不做任何投递尝试。
     */
    boolean enabled();

    /**
     * {@link #send} 是否为「持久化受理」而非真实外呼。
     *
     * <p>true：send 只做耗时可控的落盘/入队（如 SMS 入 outbox，真正外呼由后台投递），编排层<b>同步</b>调用，
     * 并把受理结果如实反映到返回值——调用方拿到 accepted 即表示任务已持久化，不会因进程/线程池异常静默丢失
     * （验证码这类关键路径依赖此语义）。false（默认）：send 是真实外呼，编排层丢到异步线程池尽力投递。</p>
     */
    default boolean acceptInline() {
        return false;
    }

    /**
     * 向单个目标投递一条已渲染的消息。异常应在实现内收口为 {@link ChannelDeliveryResult#failed(String)}，
     * 不向编排层抛（一个收件人失败不应影响同渠道其余收件人）。
     */
    ChannelDeliveryResult send(NotificationTarget target, RenderedMessage message);
}
