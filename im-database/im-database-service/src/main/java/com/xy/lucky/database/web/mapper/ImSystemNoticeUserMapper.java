package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统通知-用户已读 Mapper。
 */
@Mapper
public interface ImSystemNoticeUserMapper extends BaseMapper<ImSystemNoticeUserPo> {
}

