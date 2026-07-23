package com.xy.lucky.oss.review;

public interface ImageContentReviewService {

    ImageReviewResult review(byte[] imageBytes, String filename, String contentType);
}
