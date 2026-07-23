package com.xy.lucky.oss.review;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NsfwReviewDecisionPolicyTest {

    private final NsfwReviewDecisionPolicy policy = new NsfwReviewDecisionPolicy();
    private final NsfwReviewProperties properties = new NsfwReviewProperties();

    @Test
    void shouldBlockHighRiskPrediction() {
        ImageReviewResult result = policy.decide(List.of(
                new NsfwPrediction("Neutral", 0.05D),
                new NsfwPrediction("Porn", 0.91D)
        ), properties);

        assertThat(result.status()).isEqualTo(ImageReviewStatus.BLOCK);
        assertThat(result.label()).isEqualTo("Porn");
        assertThat(result.score()).isEqualTo(0.91D);
    }

    @Test
    void shouldRequireManualReviewForMediumRiskPrediction() {
        ImageReviewResult result = policy.decide(List.of(
                new NsfwPrediction("Drawing", 0.20D),
                new NsfwPrediction("Sexy", 0.60D)
        ), properties);

        assertThat(result.status()).isEqualTo(ImageReviewStatus.REVIEW);
        assertThat(result.label()).isEqualTo("Sexy");
        assertThat(result.score()).isEqualTo(0.60D);
    }

    @Test
    void shouldPassSafePrediction() {
        ImageReviewResult result = policy.decide(List.of(
                new NsfwPrediction("Neutral", 0.99D),
                new NsfwPrediction("Drawing", 0.01D)
        ), properties);

        assertThat(result.status()).isEqualTo(ImageReviewStatus.PASS);
        assertThat(result.label()).isEqualTo("Neutral");
        assertThat(result.score()).isEqualTo(0.99D);
    }
}
