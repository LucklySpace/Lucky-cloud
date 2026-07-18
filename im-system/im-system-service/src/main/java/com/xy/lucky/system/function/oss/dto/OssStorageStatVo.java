package com.xy.lucky.system.function.oss.dto;

public record OssStorageStatVo(
        String bucketName,
        Long totalFiles,
        Long finishedFiles,
        Long unfinishedFiles,
        Long imageFiles,
        Long totalBytes
) {
}
