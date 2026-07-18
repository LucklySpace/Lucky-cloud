package com.xy.lucky.system.framework.common.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 分页请求统一契约：所有后台分页查询 DTO 均实现此接口。
 * <p>请求字段固定为 {@code pageNum} / {@code pageSize}，与前端保持一致。
 * {@link #current()} / {@link #size()} 在代码层做兜底与上限裁剪，
 * 即使校验未生效也能保证 pageSize 不越界（防御性设计）。
 */
public interface AdminPage {

    /** 默认每页条数。 */
    int DEFAULT_PAGE_SIZE = 20;

    /** 每页条数硬上限，避免超大分页拖垮数据库/内存。 */
    int MAX_PAGE_SIZE = 500;

    @Min(1)
    long pageNum();

    @Min(1)
    @Max(MAX_PAGE_SIZE)
    long pageSize();

    default long current() {
        return pageNum() <= 0 ? 1 : pageNum();
    }

    default long size() {
        long size = pageSize() <= 0 ? DEFAULT_PAGE_SIZE : pageSize();
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
