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
 * 邮件发送记录（im-push 通知中心 EMAIL 渠道落库，im-system 后台查询/统计）。
 *
 * <p>邮箱只存 {@code emailHash}（SHA-256，精确查询）+ {@code emailMasked}（脱敏展示），永不落明文；
 * 正文永不入表，只落主题。EMAIL 渠道为同步 SMTP 投递、一次投递一行（SENT/FAILED），
 * 审计表顺序写、主键只增，故用 {@link IdType#AUTO} bigserial 自增。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "邮件发送记录持久化实体")
@TableName("im_email_send_log")
public class ImEmailSendLogPo extends BasePo {

    @Schema(description = "主键ID（自增）")
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "投递任务ID（唯一）")
    @TableField("task_id")
    private String taskId;

    @Schema(description = "邮箱 SHA-256 摘要")
    @TableField("email_hash")
    private String emailHash;

    @Schema(description = "脱敏邮箱")
    @TableField("email_masked")
    private String emailMasked;

    @Schema(description = "通知模板 code")
    @TableField("template_code")
    private String templateCode;

    @Schema(description = "业务场景")
    @TableField("scene")
    private String scene;

    @Schema(description = "邮件主题")
    @TableField("subject")
    private String subject;

    @Schema(description = "状态：SENT/FAILED")
    @TableField("status")
    private String status;

    @Schema(description = "失败原因")
    @TableField("error_msg")
    private String errorMsg;

    @Schema(description = "发出时间")
    @TableField("sent_at")
    private LocalDateTime sentAt;
}
