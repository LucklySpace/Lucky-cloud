package com.xy.lucky.system.function.sms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.sms.domain.ImSmsSendLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 短信发送记录 Mapper（业务库 im-core，只读查询/统计）。
 */
@Mapper
public interface ImSmsSendLogMapper extends BaseMapper<ImSmsSendLogPo> {
}
