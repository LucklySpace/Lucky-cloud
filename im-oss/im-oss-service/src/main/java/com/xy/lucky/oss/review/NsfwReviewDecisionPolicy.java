package com.xy.lucky.oss.review;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class NsfwReviewDecisionPolicy {

    private static final String PROVIDER = "nsfwjs";

    public ImageReviewResult decide(List<NsfwPrediction> predictions, NsfwReviewProperties properties) {
        if (predictions == null || predictions.isEmpty()) {
            return ImageReviewResult.error("NSFW response prediction is empty");
        }

        Set<String> blockClasses = properties.getBlockClasses().stream()
                .filter(Objects::nonNull)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        NsfwPrediction risky = predictions.stream()
                .filter(item -> item != null && item.className() != null)
                .filter(item -> blockClasses.contains(item.className().toLowerCase(Locale.ROOT)))
                .max(Comparator.comparingDouble(NsfwPrediction::probability))
                .orElse(null);

        if (risky == null) {
            return new ImageReviewResult(ImageReviewStatus.PASS, PROVIDER, bestLabel(predictions),
                    bestScore(predictions), detail(predictions), LocalDateTime.now());
        }

        ImageReviewStatus status = ImageReviewStatus.PASS;
        if (risky.probability() >= properties.getBlockThreshold()) {
            status = ImageReviewStatus.BLOCK;
        } else if (risky.probability() >= properties.getReviewThreshold()) {
            status = ImageReviewStatus.REVIEW;
        }

        return new ImageReviewResult(status, PROVIDER, risky.className(), risky.probability(),
                detail(predictions), LocalDateTime.now());
    }

    private String bestLabel(List<NsfwPrediction> predictions) {
        return predictions.stream()
                .filter(item -> item != null && item.className() != null)
                .max(Comparator.comparingDouble(NsfwPrediction::probability))
                .map(NsfwPrediction::className)
                .orElse(null);
    }

    private Double bestScore(List<NsfwPrediction> predictions) {
        return predictions.stream()
                .filter(Objects::nonNull)
                .max(Comparator.comparingDouble(NsfwPrediction::probability))
                .map(NsfwPrediction::probability)
                .orElse(null);
    }

    private String detail(List<NsfwPrediction> predictions) {
        return predictions.stream()
                .filter(Objects::nonNull)
                .map(item -> item.className() + ":" + String.format(Locale.ROOT, "%.6f", item.probability()))
                .collect(Collectors.joining(","));
    }
}
