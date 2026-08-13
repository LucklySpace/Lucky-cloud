package com.xy.lucky.general.version;

import org.springframework.util.StringUtils;
import org.springframework.web.accept.ApiVersionParser;
import org.springframework.web.accept.SemanticApiVersionParser;

import java.util.regex.Pattern;

/**
 * Parses semantic API versions while allowing the conventional {@code v} path prefix.
 * Mapping declarations remain semantic versions such as {@code 1} or {@code 1.1};
 * request paths may use {@code v1} or {@code v1.1}.
 */
public final class PrefixedSemanticApiVersionParser
        implements ApiVersionParser<SemanticApiVersionParser.Version> {

    private static final Pattern SEMANTIC_VERSION_PATTERN = Pattern.compile("\\d+(?:\\.\\d+){0,2}");

    private final SemanticApiVersionParser delegate = new SemanticApiVersionParser();

    @Override
    public SemanticApiVersionParser.Version parseVersion(String version) {
        if (!StringUtils.hasText(version)) {
            throw new IllegalArgumentException("API version must not be blank");
        }

        String candidate = version.trim();
        if (candidate.length() > 1 && (candidate.charAt(0) == 'v' || candidate.charAt(0) == 'V')) {
            candidate = candidate.substring(1);
        }
        if (!SEMANTIC_VERSION_PATTERN.matcher(candidate).matches()) {
            throw new IllegalArgumentException("Invalid semantic API version: " + version);
        }
        return delegate.parseVersion(candidate);
    }
}
