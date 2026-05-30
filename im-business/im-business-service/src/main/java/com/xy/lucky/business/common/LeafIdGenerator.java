package com.xy.lucky.business.common;

import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.rpc.api.leaf.ImIdDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

/**
 * 基于 im-leaf 的统一 ID 生成器，避免业务模块直接生成本地雪花 ID。
 */
@Slf4j
@Component
public class LeafIdGenerator {

    @DubboReference
    private ImIdDubboService idDubboService;

    public Long nextLong(String key) {
        try {
            Long id = idDubboService.getId(IdGeneratorConstant.snowflake, key, Long.class);
            if (id == null || id <= 0) {
                throw new IllegalStateException("leaf 生成 Long ID 失败: " + key);
            }
            return id;
        } catch (Exception ex) {
            log.error("leaf 获取 Long ID 失败: key={}", key, ex);
            throw new IllegalStateException("leaf 获取 Long ID 失败: " + key, ex);
        }
    }

    public String nextString(String key) {
        return String.valueOf(nextLong(key));
    }
}
