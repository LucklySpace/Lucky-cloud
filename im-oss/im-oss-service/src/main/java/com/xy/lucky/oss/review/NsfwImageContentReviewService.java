package com.xy.lucky.oss.review;

import com.xy.lucky.resilience.ResilientCallExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Service
public class NsfwImageContentReviewService implements ImageContentReviewService {

    private final NsfwReviewProperties properties;
    private final NsfwReviewDecisionPolicy decisionPolicy;
    private final ResilientCallExecutor resilientCallExecutor;
    private final RestClient restClient;

    public NsfwImageContentReviewService(NsfwReviewProperties properties,
                                         NsfwReviewDecisionPolicy decisionPolicy,
                                         ResilientCallExecutor resilientCallExecutor,
                                         RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.decisionPolicy = decisionPolicy;
        this.resilientCallExecutor = resilientCallExecutor;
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
            NsfwReviewResponse response = resilientCallExecutor.execute(
                    "oss-nsfw-review", () -> request(imageBytes, filename, contentType));
            return decisionPolicy.decide(response.prediction(), properties);
        } catch (Exception ex) {
            log.warn("NSFW 图片审核失败: event=oss.content_review action=review-image status=failed "
                            + "endpointConfigured={} fileName={} contentType={} size={} reason={}",
                    StringUtils.hasText(properties.getEndpoint()), safeFilename(filename), contentType,
                    imageBytes.length, ex.getClass().getSimpleName());
            return ImageReviewResult.error("content review provider unavailable");
        }
    }

    private NsfwReviewResponse request(byte[] imageBytes, String filename, String contentType) {
        NsfwReviewResponse response = restClient.post()
                .uri(properties.getEndpoint())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .accept(MediaType.APPLICATION_JSON)
                .header("X-File-Name", headerSafeFilename(filename))
                .header("X-Content-Type", contentType == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : contentType)
                .body(imageBytes)
                .retrieve()
                .body(NsfwReviewResponse.class);
        if (response == null || response.prediction() == null || response.prediction().isEmpty()) {
            throw new IllegalStateException("content review provider returned empty prediction");
        }
        return response;
    }

    private String safeFilename(String filename) {
        return StringUtils.hasText(filename) ? filename : "image";
    }

    /**
     * 请求头值只允许 ASCII：中文等非 ASCII 文件名会被 JDK HttpClient 以 IllegalArgumentException 拒绝，
     * 导致整张图审核失败。按 RFC 5987 思路做 percent-encode，接收端按 UTF-8 解码即可还原。
     */
    static String headerSafeFilename(String filename) {
        String name = StringUtils.hasText(filename) ? filename : "image";
        return URLEncoder.encode(name, StandardCharsets.UTF_8);
    }
}
