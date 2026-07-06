package com.xy.lucky.leaf.segment;

import lombok.Data;

/**
 * 号段持久化快照，用于进程重启后快速恢复。
 */
@Data
public class SegmentSnapshot {

    private long currentStart;
    private long currentEnd;
    private long currentCursor;
    private int currentStep;

    private Long nextStart;
    private Long nextEnd;
    private Integer nextStep;
}
