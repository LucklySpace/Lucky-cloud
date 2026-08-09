package com.xy.lucky.system.function.imconfig.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * IM 运行时配置行（业务库 im-core 的 {@code im_config} 表，经 im 数据源访问）。
 *
 * <p>与管理库的 {@code sys_config}（后台系统参数）分离：本表承载 IM 运行链路的结构化配置
 * （如短信渠道 {@code sms.channels}），保存后经 {@code ImConfigCacheService} 发布 Redis 快照,
 * IM 服务只读快照、不直连库。
 */
@Data
@TableName("im_config")
public class ImConfigPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 配置键（唯一，如 sms.channels）。 */
    private String configKey;

    /** 配置名称（后台展示）。 */
    private String configName;

    /** 配置值（valueType=json 时为 JSON 串）。 */
    private String configValue;

    /** 值类型：json/string/number/boolean。 */
    private String valueType;

    /** 可见范围：SERVER/CLIENT/BOTH（见 {@link ConfigScope}）。默认 SERVER=不下发客户端。 */
    private String scope;

    /** 是否启用：禁用行不发布到 Redis 快照。 */
    private Boolean enabled;

    /** 配置说明（含 JSON 结构约定）。 */
    private String description;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
