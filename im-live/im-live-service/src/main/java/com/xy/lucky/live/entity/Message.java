package com.xy.lucky.live.entity;

import com.xy.lucky.live.media.MediaSession;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Message {

    private String type;
    private String roomId;
    private String userId;
    private String ownerId;
    private Set<User> users;
    private String body;
    private User user;
    /**
     * 离开原因（leave 报文携带）：hangup / cancel / reject / timeout。
     * 通话记录气泡要靠它区分"已取消"（主叫放弃）和"已拒绝"（被叫拒接）——服务端自己看不出来。
     */
    private String reason;
    /** 通话媒体类型：video / voice（join 报文携带，缺省按 video）。 */
    private String mediaType;

    /** 房间当前成员 userId 列表（join/leave/update 广播时下发，取代把逗号串塞进 stream 的旧写法）。 */
    private List<String> userIds;

    /** type=mediaSession 时非空：统一的媒体会话描述符（provider + 连接参数）。 */
    private MediaSession mediaSession;
}
