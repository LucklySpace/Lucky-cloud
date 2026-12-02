package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 统一通知发送结果：整体受理状态 + 每渠道的分项结果。
 * 发送是异步任务化的，这里回的是「受理/入队」层面的结果，最终投递态查任务/流水。
 */
@Schema(description = "统一通知发送结果")
public class NotificationSendResult implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "是否整体受理成功（至少一个渠道受理）")
    private boolean accepted;

    @Schema(description = "幂等命中（同 key 已发过，本次跳过）")
    private boolean duplicated;

    @Schema(description = "每渠道结果")
    private List<ChannelResult> channels = new ArrayList<>();

    public boolean isAccepted() {
        return accepted;
    }

    public void setAccepted(boolean accepted) {
        this.accepted = accepted;
    }

    public boolean isDuplicated() {
        return duplicated;
    }

    public void setDuplicated(boolean duplicated) {
        this.duplicated = duplicated;
    }

    public List<ChannelResult> getChannels() {
        return channels;
    }

    public void setChannels(List<ChannelResult> channels) {
        this.channels = channels;
    }

    @Schema(description = "单渠道受理结果")
    public static class ChannelResult implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        private NotificationChannel channel;
        /** 该渠道受理的收件人数（成功入队/发出）。 */
        private int accepted;
        /** 该渠道跳过的收件人数（无地址/无模板/渠道禁用）。 */
        private int skipped;
        /** 跳过或失败原因（首个），便于排查。 */
        private String reason;

        public ChannelResult() {
        }

        public ChannelResult(NotificationChannel channel) {
            this.channel = channel;
        }

        public NotificationChannel getChannel() {
            return channel;
        }

        public void setChannel(NotificationChannel channel) {
            this.channel = channel;
        }

        public int getAccepted() {
            return accepted;
        }

        public void setAccepted(int accepted) {
            this.accepted = accepted;
        }

        public int getSkipped() {
            return skipped;
        }

        public void setSkipped(int skipped) {
            this.skipped = skipped;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }
}
