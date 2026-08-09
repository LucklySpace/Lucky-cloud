package com.xy.lucky.connect.message;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.connect.utils.ProtoMessageMapper;
import com.xy.lucky.core.model.IMessageWrap;

import java.nio.charset.StandardCharsets;

/**
 * 下行扇出的共享编码载体：同一条下行消息只编码一次，扇出到 N 个通道时共享同一份字节。
 * <p>
 * 此前 {@code fanOut} 把 POJO 逐通道 writeAndFlush，编码在每条 pipeline 的协议编解码器里
 * 各自执行一遍（proto 路径为 Map→Struct→Any→byte[] 的完整链），群消息命中本机 N 个通道
 * 即重复编码 N 次。本载体把编码结果缓存到字段上，编解码器识别后直接用
 * {@code Unpooled.wrappedBuffer(bytes)} 零拷贝装帧（服务端→客户端的 WS 帧不做掩码、
 * LengthFieldPrepender 只前置长度头，均不会原地修改共享字节，跨通道共享安全）。
 * <p>
 * 线程模型：扇出发生在 MQ 消费线程，编码在各通道的 EventLoop 上执行，可能并发触达。
 * 缓存字段用 volatile 惰性初始化——竞态时最多重复编码一次（结果等价、幂等），
 * volatile 发布保证读到的 byte[] 内容完整可见，刻意不加锁。
 */
public final class EncodedDownlink {

    private final IMessageWrap<?> wrap;
    private volatile byte[] protoBytes;
    private volatile byte[] jsonBytes;

    public EncodedDownlink(IMessageWrap<?> wrap) {
        this.wrap = wrap;
    }

    public IMessageWrap<?> wrap() {
        return wrap;
    }

    /** Protobuf 线格式（IMessageProto.IMessageWrap 序列化），首次调用编码并缓存。 */
    public byte[] protoBytes() {
        byte[] cached = protoBytes;
        if (cached == null) {
            cached = ProtoMessageMapper.toProto(wrap).toByteArray();
            protoBytes = cached;
        }
        return cached;
    }

    /** 纯 JSON 线格式的 UTF-8 字节，首次调用编码并缓存；序列化失败返回 null（由调用方决定丢弃语义）。 */
    public byte[] jsonBytes() {
        byte[] cached = jsonBytes;
        if (cached == null) {
            String json = JacksonUtil.toPlainJSONString(wrap);
            if (json == null) {
                return null;
            }
            cached = json.getBytes(StandardCharsets.UTF_8);
            jsonBytes = cached;
        }
        return cached;
    }
}
