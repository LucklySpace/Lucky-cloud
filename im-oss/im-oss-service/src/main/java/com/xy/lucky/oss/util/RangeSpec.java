package com.xy.lucky.oss.util;

import com.xy.lucky.utils.string.StringUtils;

/**
 * HTTP Range 头解析结果（闭区间 [start, end]，均为已按对象大小归一化的绝对字节偏移）。
 * <p>
 * 纯函数解析，便于单测；仅支持单区间 {@code bytes=} 语法：
 * <ul>
 *   <li>{@code bytes=a-b}：b 越界截断到 size-1（RFC 7233 §2.1）；</li>
 *   <li>{@code bytes=a-}：从 a 到文件末尾；</li>
 *   <li>{@code bytes=-N}：后缀区间，取最后 N 字节（N 大于文件大小时取整个文件）。</li>
 * </ul>
 * 不可满足（start 越界、start > end、空后缀、语法非法）抛 {@link IllegalArgumentException}，
 * 由调用方映射为 416。
 *
 * @param start 起始字节（含）
 * @param end   结束字节（含）
 */
public record RangeSpec(long start, long end) {

    private static final String BYTES_PREFIX = "bytes=";

    /**
     * 解析 Range 头。
     *
     * @param header Range 头原文（可空/空白=不带 Range）
     * @param size   对象总大小
     * @return 归一化区间；未携带 Range 或对象为空且未指定 Range 时返回 {@code null}
     * @throws IllegalArgumentException 区间不可满足或语法非法
     */
    public static RangeSpec parse(String header, long size) {
        if (StringUtils.isBlank(header) || !header.startsWith(BYTES_PREFIX)) {
            return null;
        }
        String spec = header.substring(BYTES_PREFIX.length()).trim();
        int dash = spec.indexOf('-');
        if (dash < 0 || spec.indexOf('-', dash + 1) >= 0 || spec.indexOf(',') >= 0) {
            throw new IllegalArgumentException("不支持的 Range 语法: " + header);
        }
        String first = spec.substring(0, dash).trim();
        String last = spec.substring(dash + 1).trim();
        if (first.isEmpty() && last.isEmpty()) {
            throw new IllegalArgumentException("Range 起止均为空: " + header);
        }
        if (size <= 0) {
            throw new IllegalArgumentException("空对象不可满足任何 Range: " + header);
        }
        long start;
        long end;
        if (first.isEmpty()) {
            // 后缀区间 bytes=-N：最后 N 字节
            long suffix = Long.parseLong(last);
            if (suffix <= 0) {
                throw new IllegalArgumentException("后缀 Range 长度必须大于 0: " + header);
            }
            start = Math.max(0L, size - suffix);
            end = size - 1;
        } else {
            start = Long.parseLong(first);
            end = last.isEmpty() ? size - 1 : Math.min(Long.parseLong(last), size - 1);
        }
        if (start < 0 || start >= size || start > end) {
            throw new IllegalArgumentException("Range 不可满足: " + header + " size=" + size);
        }
        return new RangeSpec(start, end);
    }

    /** 区间字节数。 */
    public long length() {
        return end - start + 1;
    }
}
