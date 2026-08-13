package com.xy.lucky.oss.review;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Slf4j
@Service
public class NsfwImageContentReviewService implements ImageContentReviewService {

    private final NsfwReviewProperties properties;
    private final NsfwReviewDecisionPolicy decisionPolicy;
    private final RestClient restClient;

    public NsfwImageContentReviewService(NsfwReviewProperties properties,
                                         NsfwReviewDecisionPolicy decisionPolicy,
                                         RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.decisionPolicy = decisionPolicy;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(properties.getConnectTimeout())
                .withReadTimeout(properties.getReadTimeout());
        this.restClient = restClientBuilder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public ImageReviewResult review(byte[] imageBytes, String filename, String contentType) {
        if (!properties.isEnabled()) {
            return ImageReviewResult.skipped();
        }
        if (imageBytes == null || imageBytes.length == 0) {
            return ImageReviewResult.error("image bytes is empty");
        }
        if (properties.getMaxBytes() > 0 && imageBytes.length > properties.getMaxBytes()) {
            return ImageReviewResult.error("image exceeds nsfw max bytes: " + imageBytes.length);
        }

        try {
            NsfwReviewResponse response = restClient.post()
                    .uri(properties.getEndpoint())
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .accept(MediaType.APPLICATION_JSON)
                    .header("X-File-Name", safeFilename(filename))
                    .header("X-Content-Type", contentType == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : contentType)
                    .body(imageBytes)
                    .retrieve()
                    .body(NsfwReviewResponse.class);
            return decisionPolicy.decide(response == null ? null : response.prediction(), properties);
        } catch (Exception ex) {
            log.warn("NSFW 图片审核失败: event=oss.content_review action=review-image status=failed endpointConfigured={} fileName={} contentType={} size={} reason={}",
                    StringUtils.hasText(properties.getEndpoint()), safeFilename(filename), contentType, imageBytes.length, ex.getMessage());
            return ImageReviewResult.error(ex.getMessage());
        }
    }

    private String safeFilename(String filename) {
        return StringUtils.hasText(filename) ? filename : "image";
    }
}
