package com.xy.lucky.core.model;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.xy.lucky.core.enums.IMessageReadStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 抽象消息 DTO，定义通用属性
 *
 * @author dense
 */
@Data
@SuperBuilder
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
public abstract class IMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 发送者 ID
     */
    @NotBlank(message = "发送人 id 不能为空")
    private String fromId;

    /**
     * 发送者昵称（可选，denorm 展示信息，对标主流 IM senderNickname）。
     * 随消息下发后，接收端无需再查成员即可渲染，且天然兼容退群/注销成员。未提供时客户端回退本地成员查询。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String senderNickname;

    /**
     * 发送者头像（可选，denorm 展示信息，对标主流 IM senderFaceURL）。语义同 {@link #senderNickname}。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String senderAvatar;

    /**
     * 客户端请求 ID。
     *
     * <p>字段名沿用历史协议的 {@code messageTempId}，语义上等价于消息链路里的 {@code requestId}：
     * 客户端每次发送生成一次，服务端按 {@code fromId + messageTempId} 做幂等兜底；
     * {@code messageId} 仍由服务端生成，作为消息的全局身份。</p>
     */
    @NotBlank(message = "消息临时 id 不能为空")
    private String messageTempId;

    /**
     * 消息唯一 ID（服务端生成，可为空）
     */
    private String messageId;

    /**
     * 消息内容类型
     */
    @NotNull(message = "消息内容类型不能为空")
    private Integer messageContentType;

    /**
     * 消息发生时间戳，毫秒
     */
    @NotNull(message = "消息时间戳不能为空")
    //@MessageTimeValid
    private Long messageTime;

    /**
     * 消息阅读状态
     */
    private Integer readStatus = IMessageReadStatus.UNREAD.getCode();

    /**
     * 顺序号，用于排序
     */
    private Long sequence;

    /**
     * 可扩展额外字段（JSON 格式存储）
     */
    private Map<String, Object> extra;

    /* ------------------- 消息体 ------------------- */

    /**
     * 消息实体
     */
    @NotNull(message = "消息体不能为空")
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY, property = "messageContentType")
    @JsonSubTypes({
            @JsonSubTypes.Type(value = SystemMessageBody.class, name = "0"), // 系统消息
            @JsonSubTypes.Type(value = TextMessageBody.class, name = "1"), // 文本消息
            @JsonSubTypes.Type(value = ImageMessageBody.class, name = "100"),// 图片消息
            @JsonSubTypes.Type(value = VideoMessageBody.class, name = "110"),// 视频消息
            @JsonSubTypes.Type(value = AudioMessageBody.class, name = "120"),// 语音消息
            @JsonSubTypes.Type(value = StickerMessageBody.class, name = "130"), // 表情消息
            @JsonSubTypes.Type(value = FileMessageBody.class, name = "200"),// 文件消息
            @JsonSubTypes.Type(value = LocationMessageBody.class, name = "300"),// 位置消息
            @JsonSubTypes.Type(value = LocationShareMessageBody.class, name = "301"),// 实时位置共享信令(LOCATION_SHARE=301)
            @JsonSubTypes.Type(value = GroupOperationMessageBody.class, name = "421"),// 群组操作(GROUP_OPERATION=421，与发送端 GroupServiceImpl / 前端一致)
            @JsonSubTypes.Type(value = GroupInviteMessageBody.class, name = "401"),// 群组邀请(INVITE_TO_GROUP=401)
            @JsonSubTypes.Type(value = RecallMessageBody.class, name = "453"),// 撤回消息
            @JsonSubTypes.Type(value = EditMessageBody.class, name = "451"),// 编辑消息
            @JsonSubTypes.Type(value = TypingMessageBody.class, name = "457"),// 正在输入(TYPING=457)
            @JsonSubTypes.Type(value = MergeMessageBody.class, name = "459"),// 合并消息
            @JsonSubTypes.Type(value = ComplexMessageBody.class, name = "500"),// 混合消息
            @JsonSubTypes.Type(value = CallRecordMessageBody.class, name = "600"),// 通话记录(CALL_RECORD=600)
    })
    private MessageBody messageBody;

    /* ------------------- 嵌套类 ------------------- */

    // 引用消息信息
    @Getter
    @Setter
    @ToString
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReplyMessageInfo implements Serializable {
        private String messageId;   // 被引用消息ID
        private String fromId;      // 被引用消息的发送者
        private String previewText; // 摘要（如文本前30字、文件名、[图片]等）
        private Integer messageContentType;
    }

    /** 所有消息体的根基类。 */
    public static abstract class MessageBody {
    }

    /**
     * 可回复的「用户内容」消息体基类：文本/图片/贴纸/视频/语音/文件等共有引用回复字段，集中于此避免逐类重复。
     * 群操作/系统/邀请/撤回/编辑等非内容体不继承此类（语义上不可被回复）。
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static abstract class ContentMessageBody extends MessageBody implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 引用的消息（被回复的消息） */
        private ReplyMessageInfo replyMessage;
    }

    /**
     * 文本消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextMessageBody extends ContentMessageBody implements Serializable {
        @NotBlank(message = "消息内容不能为空")
        @Size(max = 20000, message = "消息内容不能超过 20000 字符")
        private String text;

        /**
         * 被 @ 的用户 ID 列表。默认 null（而非空列表）：未 @ 任何人时不写进消息体，省存储/带宽。
         */
        private List<String> mentionedUserIds;

        /**
         * 是否 @ 所有人。默认 null（而非 false）：非 @全体时经 {@link JsonInclude.Include#NON_NULL} 省略。
         */
        private Boolean mentionAll;

        /**
         * 当 mentionAll == false 且 mentionedUserIds 为空时返回 null
         */
        @JsonProperty("mentionedUserIds")
        public List<String> getMentionedUserIds() {
            if (Boolean.FALSE.equals(this.mentionAll)) {
                if (this.mentionedUserIds == null || this.mentionedUserIds.isEmpty()) {
                    return null; // 将触发 NON_NULL 忽略，从而不序列化字段
                }
            }
            return this.mentionedUserIds;
        }

    }

    /**
     * 图片消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ImageMessageBody extends ContentMessageBody implements Serializable {
        @NotBlank(message = "图片地址 不能为空")
        private String path;

        private String thumbnailPath;
        private String name;
        @PositiveOrZero(message = "图片大小不能为负数")
        private Integer size;
    }

    /**
     * 贴图消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class StickerMessageBody extends ContentMessageBody implements Serializable {
        @NotBlank(message = "贴图id 不能为空")
        private String id;

        /**
         * 表情直链。随体下发后接收端可直接渲染，免二次解析；对「自定义收藏」尤为关键——
         * 其 id 不在平台表情表、无法按 id 解析，只能靠随体 url。默认 null 经 NON_NULL 省略。
         */
        private String url;

        /** 表情名称（可选）。 */
        private String name;
    }

    /**
     * 视频消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class VideoMessageBody extends ContentMessageBody implements Serializable {

        @NotBlank(message = "视频地址 不能为空")
        private String path;
        private String name;
        // 单位：秒
        @PositiveOrZero(message = "视频时长不能为负数")
        private Integer duration;

        @PositiveOrZero(message = "视频大小不能为负数")
        private Integer size;
    }

    /**
     * 语音消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class AudioMessageBody extends ContentMessageBody implements Serializable {

        @NotBlank(message = "音频地址 不能为空")
        private String path;

        // 单位：秒
        @PositiveOrZero(message = "音频时长不能为负数")
        private Integer duration;

        @PositiveOrZero(message = "音频大小不能为负数")
        private Integer size;

        @PositiveOrZero(message = "是否已读不能为负数")
        private Integer isRead;
    }

    /**
     * 文件消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FileMessageBody extends ContentMessageBody implements Serializable {

        @NotBlank(message = "文件地址 不能为空")
        private String path;
        private String name;
        private String suffix;
        @PositiveOrZero(message = "文件大小不能为负数")
        private Integer size;
    }

    /**
     * 系统消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class SystemMessageBody extends MessageBody implements Serializable {
        @NotBlank(message = "系统消息不能为空")
        private String text;
    }

    /**
     * 通话记录消息体（CALL_RECORD=600）。
     *
     * <p>通话结束后留在会话里的那条气泡，对标微信：接通过的显示"通话时长 03:21"，没接通的显示
     * "已取消 / 已拒绝 / 对方无应答"。由 im-live 在房间关闭时组装（数据来自 CallSnapshot），
     * 客户端据此渲染并支持一键回拨。</p>
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CallRecordMessageBody extends MessageBody implements Serializable {

        /** 通话房间号（单聊为 p2p-<两 id 字典序>，群聊为 groupId）。 */
        private String roomId;

        /** 媒体类型：见 {@link com.xy.lucky.core.enums.IMCallMediaType}（1=视频，2=语音）。 */
        private Integer callMediaType;

        /** 通话结果：见 {@link com.xy.lucky.core.enums.IMCallResult}。 */
        private Integer callResult;

        /** 通话时长（秒）；未接通为 0。 */
        private Integer durationSec;

        /** 发起人 userId——决定客户端把"已取消/未接听"渲染成主叫视角还是被叫视角。 */
        private String initiatorId;
    }

    /**
     * 群组邀请消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class GroupInviteMessageBody extends MessageBody implements Serializable {

        @NotBlank(message = "邀请ID不能为空")
        private String requestId;

        @NotBlank(message = "群组ID不能为空")
        private String groupId;

        @NotBlank(message = "群组名称不能为空")
        private String groupName;

        @NotBlank(message = "群组头像不能为空")
        private String groupAvatar;

        private String inviterId;

        private String inviterName;

        @NotBlank(message = "被邀请人不能为空")
        private String userId;

        private String userName;

        @NotNull(message = "邀请状态不能为空")
        // 与 IMApproveStatus 对齐：0:待处理 1:已同意 2:已拒绝
        private Integer approveStatus;
    }

    /**
     * 群组操作消息体
     * 用于描述群组管理操作（踢人、设置管理员、禁言、移交群主、解散群等）
     * 消息封装用 messageContentType == 421（GROUP_OPERATION，见本类 @JsonSubTypes 注册），
     * 具体操作由 operationType 细分为 IMessageContentType 群组区间(400-420) 的 code。
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class GroupOperationMessageBody extends MessageBody implements Serializable {

        private static final long serialVersionUID = 1L;

        /**
         * 操作类型（对应 IMessageContentType 群组区间 400-420 的 code）
         * 如：404-踢人、405-设置管理员、407-移交群主、415-禁言、420-解散群等
         */
        @NotNull(message = "操作类型不能为空")
        private Integer operationType;

        /**
         * 群组ID
         */
        @NotBlank(message = "群组ID不能为空")
        private String groupId;

        /**
         * 群组名称（可选）
         */
        private String groupName;

        /**
         * 群组头像（可选）
         */
        private String groupAvatar;

        /**
         * 操作者ID
         */
        @NotBlank(message = "操作者ID不能为空")
        private String operatorId;

        /**
         * 操作者名称
         */
        private String operatorName;

        /**
         * 目标用户ID（被操作的成员，部分操作如全员禁言、解散群可为空）
         */
        private String targetUserId;

        /**
         * 目标用户名称
         */
        private String targetUserName;

        /**
         * 操作时间（毫秒时间戳）
         */
        @NotNull(message = "操作时间不能为空")
        private Long operationTime;

        /**
         * 扩展数据（用于存储操作相关的额外信息）
         * 常用字段：
         * - muteDuration: 禁言时长(秒)
         * - newRole: 新角色
         * - oldRole: 原角色
         * - announcement: 群公告内容
         * - joinMode: 加入方式
         * - reason: 操作原因
         */
        private Map<String, Object> extra;

        /**
         * 操作描述（如 "被移出群聊"、"被设为管理员" 等）
         */
        private String description;
    }

    /**
     * 位置消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class LocationMessageBody extends MessageBody implements Serializable {
        @NotBlank(message = "位置标题不能为空")
        private String title;

        @NotBlank(message = "位置地址不能为空")
        private String address;

        private Double latitude;

        private Double longitude;
    }

    /**
     * 实时位置共享信令体(LOCATION_SHARE=301):会话内「XX 发起/结束了位置共享」卡片。
     * 只是入口提示——房间权威状态在 im-lbs Redis(im:lbs:share:{sessionId}),实时坐标不进消息库。
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class LocationShareMessageBody extends MessageBody implements Serializable {
        /** 共享房间所在会话(= chatId;冗余承载便于跨端跳转)。 */
        @NotBlank(message = "会话不能为空")
        private String sessionId;

        /** start=发起共享,end=结束共享。 */
        @NotBlank(message = "状态不能为空")
        private String status;

        /** 发起/结束操作者。 */
        private String operatorId;
    }

    /**
     * 混合消息体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ComplexMessageBody extends MessageBody implements Serializable {

        /**
         * 可选统一的 parts：数组的顺序即为消息内容的展示顺序
         * 每个 Part.type 可为 "text"|"image"|"video"|"audio"|"file"|"location"|"invite" 等
         */
        @NotNull(message = "parts 不能为空，至少传空列表")
        private List<Part> parts = Collections.emptyList();

        // 兼容字段（可选）：保留图片/视频列表供快速索引或旧代码使用
        private List<ImageMessageBody> images = Collections.emptyList();
        private List<VideoMessageBody> videos = Collections.emptyList();

        // 嵌套 Part 类
        @Getter
        @Setter
        @ToString
        @NoArgsConstructor
        @AllArgsConstructor
        public static class Part implements Serializable {
            /**
             * 内容类型
             */
            @NotBlank
            private String type; // e.g. "text", "image", "video", "location", "file"

            /**
             * 若文本类型，则放在 content.text；否则 content 可为对象（图片/视频信息）
             */
            private Map<String, Object> content;

            /**
             * 可选元数据（例如 width/height/duration/alt 等）
             */
            private Map<String, Object> meta;
        }
    }

    /**
     * 「正在输入」消息体（ Typing ）
     * 约定：messageContentType == 457 (TYPING) 表示此体。
     * <p>
     * <b>必须在 {@link #messageBody} 的 @JsonSubTypes 中注册</b>——该字段用 messageContentType 做
     * 多态类型 id（EXTERNAL_PROPERTY），未注册的 code 会让整条上行消息反序列化失败而被静默丢弃。
     * <p>
     * 瞬时信号：不落库、不补发，对端收到后短暂展示并自动过期。
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TypingMessageBody extends MessageBody implements Serializable {

        private static final long serialVersionUID = 1L;

        /** true=正在输入；预留 false 用于「停止输入」显式通知（当前依赖对端超时过期）。 */
        private Boolean typing;
    }

    /**
     * 撤回消息体（ Recall ）
     * 用于通知其他端某条消息被撤回
     * 约定：messageContentType == 453 (RECALL_MESSAGE) 表示此体
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class RecallMessageBody extends MessageBody implements Serializable {

        private static final long serialVersionUID = 1L;

        /**
         * 被撤回的 messageId（必填）
         */
        @NotBlank(message = "被撤回的 messageId 不能为空")
        private String messageId;

        /**
         * 操作者 ID（通常为原发送者，也可能为群主/管理员）
         */
        @NotBlank(message = "操作人 ID 不能为空")
        private String operatorId;

        /**
         * 撤回原因（可选）
         */
        private String reason;

        /**
         * 撤回时间（毫秒）
         */
        @NotNull(message = "撤回时间不能为空")
        private Long recallTime;

        /**
         * 可选：所属会话 id（toId 或 groupId），便于路由/展示
         */
        private String chatId;

        /**
         * 可选：会话类型（0 单聊 1 群聊 等）
         */
        private Integer chatType;
    }

    /**
     * 编辑/更新消息体（ Edit ）
     * 用于把一条消息的内容替换为新内容（编辑）
     * 约定：messageContentType == 451 (EDIT_MESSAGE) 表示此体
     * <p>
     * 注意：newMessageBody 使用 Map 以兼容任意 messageBody 结构（text/image/file 等）
     */
    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class EditMessageBody extends MessageBody implements Serializable {

        private static final long serialVersionUID = 1L;

        /**
         * 被编辑的 messageId（必填）
         */
        @NotBlank(message = "被编辑的 messageId 不能为空")
        private String messageId;

        /**
         * 编辑者 ID（通常为原发送者）
         */
        @NotBlank(message = "编辑者 ID 不能为空")
        private String editorId;

        /**
         * 编辑时间（毫秒）
         */
        @NotNull(message = "编辑时间不能为空")
        private Long editTime;

        /**
         * 新的 messageContentType（例如 1=text,2=image...），便于 Jackson 在消费端解析 newMessageBody
         */
        private Integer newMessageContentType;

        /**
         * 新的消息体（Map 结构以兼容任意 body 类型）
         * 后端在写 DB 时可以把它序列化为 JSON 存到 message_body 字段
         */
        @NotNull(message = "newMessageBody 不能为空")
        private Map<String, Object> newMessageBody;

        /**
         * 可选：编辑前的预览文本
         */
        private String oldPreview;

        /**
         * 可选：所属会话 id（toId 或 groupId），便于路由/展示
         */
        private String chatId;

        /**
         * 可选：会话类型（0 单聊 1 群聊 等）
         */
        private Integer chatType;
    }

    @Getter
    @Setter
    @ToString(callSuper = true)
    @Accessors(chain = true)
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class MergeMessageBody extends MessageBody implements Serializable {

        private static final long serialVersionUID = 1L;

        // 以 Map 承载被合并的各子消息体，规避多态反序列化需逐元素类型信息的问题（与 EditMessageBody.newMessageBody 一致口径）
        @NotNull(message = "合并消息的 messages 不能为空")
        private List<Map<String, Object>> messages = Collections.emptyList();

    }
}
