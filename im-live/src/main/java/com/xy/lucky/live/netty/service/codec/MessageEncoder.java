package com.xy.lucky.live.netty.service.codec;


import com.xy.lucky.live.entity.Message;
import com.xy.lucky.utils.json.JacksonUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

import java.util.List;

public class MessageEncoder extends MessageToMessageEncoder<Message> {

    @Override
    protected void encode(ChannelHandlerContext channelHandlerContext, Message message,
                          List<Object> list) throws Exception {
        list.add(new TextWebSocketFrame(JacksonUtils.toJSONString(message)));
    }
}
