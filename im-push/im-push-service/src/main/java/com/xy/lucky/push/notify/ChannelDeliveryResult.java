package com.xy.lucky.push.notify;

/**
 * 单次渠道投递结果：{@code accepted} 表示该渠道受理/投出成功，{@code reason} 记跳过或失败原因（成功时可空）。
 *
 * <p>通知投递是尽力而为、异步进行的，这里回的是渠道侧「是否受理/发出」的判定，不代表终端一定收到。
 * 用三个静态工厂区分语义：{@link #success()} 成功、{@link #skipped(String)} 主动跳过（无地址/渠道关闭）、
 * {@link #failed(String)} 尝试后失败（网络/对端错误）。skipped 与 failed 都 {@code accepted=false}，靠 reason 区分。</p>
 */
public record ChannelDeliveryResult(boolean accepted, String reason) {

    private static final ChannelDeliveryResult SUCCESS = new ChannelDeliveryResult(true, null);

    public static ChannelDeliveryResult success() {
        return SUCCESS;
    }

    public static ChannelDeliveryResult success(String reason) {
        return new ChannelDeliveryResult(true, reason);
    }

    public static ChannelDeliveryResult skipped(String reason) {
        return new ChannelDeliveryResult(false, reason);
    }

    public static ChannelDeliveryResult failed(String reason) {
        return new ChannelDeliveryResult(false, reason);
    }
}
