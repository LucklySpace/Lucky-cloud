package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImSmsSendLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 短信发送记录 Mapper（业务库 im-core）。
 */
@Mapper
public interface ImSmsSendLogMapper extends BaseMapper<ImSmsSendLogPo> {
}
