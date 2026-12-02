package com.xy.lucky.system.function.email.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.email.domain.ImEmailSendLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 邮件发送记录 Mapper（业务库 im-core，只读；须登记进 ImDataSourceConfig 的 @MapperScan 白名单）。
 */
@Mapper
public interface ImEmailSendLogMapper extends BaseMapper<ImEmailSendLogPo> {
}
