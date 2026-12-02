package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 短信发送记录（im-push 通知中心 SMS 渠道落库，im-system 后台查询/统计/运维）。
 *
 * <p>手机号只存 {@code phoneHash}（SHA-256，精确查询）+ {@code phoneMasked}（脱敏展示），
 * 永不落明文；验证码永不入表。审计表顺序写、主键只增，故用 {@link IdType#AUTO} bigserial 自增
 * （不依赖发号服务）。{@code taskId} 唯一：受理落 ACCEPTED、投递终态按 taskId 回改。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "短信发送记录持久化实体")
@TableName("im_sms_send_log")
public class ImSmsSendLogPo extends BasePo {

    /** 主键（DB 自增）。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 发送任务 ID（outbox 任务，贯穿受理/投递审计主线索）。 */
    @TableField("task_id")
    private String taskId;

    /** 手机号 SHA-256 摘要（查询定位用，不落明文）。 */
    @TableField("phone_hash")
    private String phoneHash;

    /** 脱敏手机号（如 138****8000，展示用）。 */
    @TableField("phone_masked")
    private String phoneMasked;

    /** 国家码（不含 +，如 86 / 1）。 */
    @TableField("country_code")
    private String countryCode;

    /** 业务场景：LOGIN 等。 */
    @TableField("scene")
    private String scene;

    /** 泳道：domestic 国内 / international 国际。 */
    @TableField("lane")
    private String lane;

    /** 实际发送（或最后尝试）渠道：aliyun/tencent/twilio/vonage/console。 */
    @TableField("channel")
    private String channel;

    /** 状态：ACCEPTED/SENT/FAILED/DEAD/EXPIRED（见 SmsSendStatus）。 */
    @TableField("status")
    private String status;

    /** 投递尝试轮数。 */
    @TableField("attempts")
    private Integer attempts;

    /** 失败错误码（渠道 HTTP 状态或业务码）。 */
    @TableField("error_code")
    private String errorCode;

    /** 失败原因（脱敏，不含凭证）。 */
    @TableField("error_msg")
    private String errorMsg;

    /** 请求客户端 IP。 */
    @TableField("client_ip")
    private String clientIp;

    /** 请求设备 ID。 */
    @TableField("device_id")
    private String deviceId;

    /** 受理时间。 */
    @TableField("accepted_at")
    private LocalDateTime acceptedAt;

    /** 发出时间。 */
    @TableField("sent_at")
    private LocalDateTime sentAt;
}
