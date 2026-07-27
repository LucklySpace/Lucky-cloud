package com.xy.lucky.system.function.imconfig.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.imconfig.domain.ImConfigPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * im_config 表访问（业务库 im-core；本包须注册在 ImDataSourceConfig 的扫描列表）。
 */
@Mapper
public interface ImConfigMapper extends BaseMapper<ImConfigPo> {
}
