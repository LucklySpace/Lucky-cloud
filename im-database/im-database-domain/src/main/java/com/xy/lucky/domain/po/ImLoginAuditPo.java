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
 * 登录审计（im-auth 落库，账号安全/ITDR 信号地基）。
 *
 * <p>每次登录评估落一行（成功/挑战/失败）。登录标识只存 SHA-256 摘要，密码/验证码永不入表。
 * bigserial 自增（顺序写审计表，不依赖发号服务）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "登录审计持久化实体")
@TableName("im_login_audit")
public class ImLoginAuditPo extends BasePo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 登录用户 ID（失败无法确定时为空）。 */
    @TableField("user_id")
    private Long userId;

    /** 登录标识 SHA-256 摘要（账号/手机号，喷洒关联用，不落明文）。 */
    @TableField("principal_hash")
    private String principalHash;

    /** 认证方式：form/sms/scan/oauth。 */
    @TableField("auth_type")
    private String authType;

    /** 结果：SUCCESS/CHALLENGE/FAIL。 */
    @TableField("result")
    private String result;

    /** 失败结果码（result=FAIL 时）。 */
    @TableField("fail_code")
    private String failCode;

    /** 客户端 IP。 */
    @TableField("client_ip")
    private String clientIp;

    /** IP 归属省级区划 ID（内网/解析失败为空）。 */
    @TableField("region_id")
    private Integer regionId;

    /** 设备身份键（客户端指纹优先，退化为设备 ID）。 */
    @TableField("device_key")
    private String deviceKey;

    /** 设备展示名。 */
    @TableField("device_name")
    private String deviceName;

    /** 设备类型：desktop/mobile/web。 */
    @TableField("device_type")
    private String deviceType;

    /** 风险等级：LOW/MEDIUM/HIGH。 */
    @TableField("risk_level")
    private String riskLevel;

    /** 命中的异常类型（逗号分隔）。 */
    @TableField("anomalies")
    private String anomalies;

    /** 登录时间。 */
    @TableField("login_time")
    private LocalDateTime loginTime;
}
