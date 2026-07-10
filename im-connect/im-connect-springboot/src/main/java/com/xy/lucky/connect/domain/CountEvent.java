package com.xy.lucky.connect.domain;

import io.netty.channel.Channel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 连接计数事件。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CountEvent {

    public static final int INCREMENT = 1;
    public static final int DECREMENT = 0;

    private Channel ctx;
    private Integer flag;
}
