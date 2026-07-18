package com.xy.lucky.message.api.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 单条消息 API 视图（与分表 PO 公开字段一致）。
 *
 * <h3>时间字段一律是 epoch 毫秒，不用 LocalDateTime</h3>
 *
 * {@code LocalDateTime} 经 Jackson 序列化后是**不带时区**的 ISO 串（{@code 2026-07-14T02:29:04.512}），
 * 值虽是 UTC，但串上看不出来——契约只活在文档和注释里，客户端必须「知道」它是 UTC 才能解对。
 * 这是构造上的歧义，三端都各自栽过：Dart 的 {@code DateTime.parse} 对无时区串按本地时间解，
 * 在 UTC+8 上整体慢 8 小时；桌面端得专门写测试钉住「按 UTC 解」这件事。
 *
 * <p>epoch 毫秒是**绝对时刻**，没有歧义可言，也与 WS 下行口径一致（那条路一直发数字）。
 * 各端各自按本地时区渲染即可。<b>不要把时间字段改回 LocalDateTime。</b></p>
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "消息记录")
public class MessageRecordVo implements Serializable {

    @Schema(description = "消息 ID")
    private Long messageId;

    @Schema(description = "会话 ID")
    private Long sessionId;

    @Schema(description = "发送方用户 ID")
    private Long fromId;

    @Schema(description = "接收方用户 ID")
    private Long toId;

    @Schema(description = "群id")
    private Long groupId;

    @Schema(description = "消息内容类型编码")
    private Integer messageContentType;

    @Schema(description = "消息体（结构由业务类型决定）")
    private Object message;

    @Schema(description = "服务端消息时间（epoch 毫秒）", example = "1783996144512")
    private Long messageTime;

    @Schema(description = "会话内单调序列号")
    private Long sequence;

    @Schema(description = "客户端消息临时 ID")
    private String messageTempId;

    @Schema(description = "被回复的消息 ID")
    private Long replyToMessageId;

    @Schema(description = "扩展字段")
    private Object extra;

    @Schema(description = "创建时间（epoch 毫秒）", example = "1783996144512")
    private Long createTime;

    @Schema(description = "更新时间（epoch 毫秒）", example = "1783996144512")
    private Long updateTime;
}
