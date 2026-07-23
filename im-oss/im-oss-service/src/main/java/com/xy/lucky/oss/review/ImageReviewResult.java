package com.xy.lucky.oss.review;

import java.time.LocalDateTime;

public record ImageReviewResult(
        ImageReviewStatus status,
        String provider,
        String label,
        Double score,
        String detail,
        LocalDateTime reviewTime
) {

    private static final String PROVIDER = "nsfwjs";

    public static ImageReviewResult skipped() {
        return new ImageReviewResult(ImageReviewStatus.SKIPPED, PROVIDER, null, null, null, null);
    }

    public static ImageReviewResult error(String message) {
        return new ImageReviewResult(ImageReviewStatus.ERROR, PROVIDER, null, null, message, LocalDateTime.now());
    }

    public boolean blocked() {
        return status == ImageReviewStatus.BLOCK;
    }

    public boolean failed() {
        return status == ImageReviewStatus.ERROR;
    }
}
