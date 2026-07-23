package com.xy.lucky.live.netty.service.codec;


import com.xy.lucky.live.constant.LogConstant;
import com.xy.lucky.live.entity.Message;
import com.xy.lucky.utils.json.JacksonUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j(topic = LogConstant.NETTY)
public class MessageDecoder extends MessageToMessageDecoder<TextWebSocketFrame> {

    @Override
    protected void decode(ChannelHandlerContext ctx,
                          TextWebSocketFrame textWebSocketFrame,
                          List<Object> list) {
        Message message;
        try {
            message = JacksonUtils.parseObject(textWebSocketFrame.text(), Message.class);
        } catch (Exception e) {
            // 单个畸形帧不能杀掉整条信令连接：异常一旦上抛，exceptionCaught 会 close()，
            // 客户端表现为通话中莫名其妙掉线重连。这里丢帧 + 记日志即可。
            log.warn("信令报文解析失败，已丢弃该帧: channelId={}, err={}",
                    ctx.channel().id().asShortText(), e.getMessage());
            return;
        }
        if (message != null) {
            list.add(message);
        }
    }
}
