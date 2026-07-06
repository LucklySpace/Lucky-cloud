package com.xy.lucky.leaf.segment;

/**
 * 从远端（Redis + DB）加载新号段。
 */
@FunctionalInterface
public interface SegmentLoader {

    LocalSegment load(String key);
}
