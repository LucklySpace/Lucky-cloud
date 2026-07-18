package com.xy.lucky.system.function.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.rbac.domain.SysUserPo;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUserPo> {

    @Update("""
            UPDATE sys_user
            SET last_login_at = #{lastLoginAt}, last_login_ip = #{lastLoginIp}, updated_at = NOW()
            WHERE id = #{userId} AND deleted = 0
            """)
    int updateLastLogin(@Param("userId") Long userId, @Param("lastLoginAt") OffsetDateTime lastLoginAt, @Param("lastLoginIp") String lastLoginIp);
}
