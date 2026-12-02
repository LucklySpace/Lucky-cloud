package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImEmailSendLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 邮件发送记录 Mapper（业务库 im-core）。
 */
@Mapper
public interface ImEmailSendLogMapper extends BaseMapper<ImEmailSendLogPo> {
}
