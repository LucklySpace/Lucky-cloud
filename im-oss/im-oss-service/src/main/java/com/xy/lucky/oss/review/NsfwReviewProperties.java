package com.xy.lucky.oss.review;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;

@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.oss.nsfw")
public class NsfwReviewProperties {

    private boolean enabled = false;
    private String endpoint = "http://localhost:3333/classify";
    private Duration connectTimeout = Duration.ofMillis(800);
    private Duration readTimeout = Duration.ofSeconds(2);
    private long maxBytes = 15 * 1024 * 1024L;
    private double blockThreshold = 0.75D;
    private double reviewThreshold = 0.55D;
    private boolean failOpen = false;
    private Set<String> blockClasses = new LinkedHashSet<>(Set.of("Porn", "Hentai", "Sexy"));
}
