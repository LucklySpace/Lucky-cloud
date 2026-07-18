package com.xy.lucky.system.framework.common.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.dto.AdminPage;
import org.springframework.util.StringUtils;

public final class AdminPageSupport {

    private AdminPageSupport() {
    }

    /**
     * 统一分页：交由 MyBatis-Plus 分页插件处理 COUNT 与 LIMIT。
     * <p>分页插件会为 COUNT 查询剥离 ORDER BY，兼容 PostgreSQL；wrapper 的排序仅作用于数据查询。
     */
    public static <T> Page<T> page(BaseMapper<T> mapper, QueryWrapper<T> wrapper, AdminPage query) {
        return mapper.selectPage(new Page<>(query.current(), query.size()), wrapper);
    }

    public static void likeKeyword(QueryWrapper<?> wrapper, String keyword, String... columns) {
        if (!StringUtils.hasText(keyword) || columns.length == 0) {
            return;
        }
        wrapper.and(q -> {
            for (int i = 0; i < columns.length; i++) {
                if (i == 0) {
                    q.like(columns[i], keyword);
                } else {
                    q.or().like(columns[i], keyword);
                }
            }
        });
    }

    private static String limitSql(long current, long size) {
        long safeSize = Math.max(size, 1);
        long offset = (Math.max(current, 1) - 1) * safeSize;
        return "LIMIT " + safeSize + " OFFSET " + offset;
    }
}
