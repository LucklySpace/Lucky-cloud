package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImLoginAuditPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 登录审计 Mapper（业务库 im-core）。
 */
@Mapper
public interface ImLoginAuditMapper extends BaseMapper<ImLoginAuditPo> {
}
