package com.xy.lucky.oss.scan;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * 带鉴权的 HTTP 病毒扫描代理客户端。用于公网/跨主机场景，避免直接暴露无认证的 clamd TCP 端口。
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "lucky.im.oss.virus-scan", name = "type", havingValue = "http")
@RequiredArgsConstructor
public class HttpVirusScanner implements VirusScanner {

    private static final String ENGINE = "clamav-http";
    private static final String API_KEY_HEADER = "X-Api-Key";

    private final VirusScanProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public VirusScanResult scan(InputStream data, long size) {
        long maxScanSize = properties.getMaxScanSizeBytes();
        if (maxScanSize > 0 && size > maxScanSize) {
            return VirusScanResult.error(ENGINE, "文件大小 " + size + " 超过扫描上限 " + maxScanSize);
        }
        if (!StringUtils.hasText(properties.getEndpoint())) {
            return VirusScanResult.error(ENGINE, "HTTP 扫描代理 endpoint 未配置");
        }
        if (!StringUtils.hasText(properties.getApiKey())) {
            return VirusScanResult.error(ENGINE, "HTTP 扫描代理 apiKey 未配置");
        }

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(properties.getEndpoint()).toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout((int) properties.getConnectTimeout().toMillis());
            connection.setReadTimeout((int) properties.getReadTimeout().toMillis());
            connection.setDoOutput(true);
            connection.setRequestProperty(API_KEY_HEADER, properties.getApiKey());
            connection.setRequestProperty("Content-Type", "application/octet-stream");
            connection.setFixedLengthStreamingMode(size);

            try (OutputStream out = connection.getOutputStream();
                 InputStream in = new BufferedInputStream(data)) {
                in.transferTo(out);
            }

            int code = connection.getResponseCode();
            try (InputStream body = code >= 200 && code < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream()) {
                String response = body == null ? "" : new String(body.readAllBytes(), StandardCharsets.UTF_8);
                if (code < 200 || code >= 300) {
                    return VirusScanResult.error(ENGINE, "HTTP " + code + ": " + response);
                }
                return interpret(objectMapper.readValue(response, ScanResponse.class));
            }
        } catch (Exception e) {
            log.warn("HTTP 病毒扫描失败: event=oss.virus_scan action=scan status=failed engine={} endpointConfigured={} size={} reason={}",
                    ENGINE, StringUtils.hasText(properties.getEndpoint()), size, e.getMessage());
            return VirusScanResult.error(ENGINE, e.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private VirusScanResult interpret(ScanResponse response) throws IOException {
        if (response == null || !StringUtils.hasText(response.status())) {
            return VirusScanResult.error(ENGINE, "扫描代理空应答");
        }
        return switch (response.status().toUpperCase()) {
            case "CLEAN" -> VirusScanResult.clean(StringUtils.hasText(response.engine()) ? response.engine() : ENGINE);
            case "INFECTED" -> VirusScanResult.infected(
                    StringUtils.hasText(response.engine()) ? response.engine() : ENGINE,
                    response.signature());
            default -> VirusScanResult.error(
                    StringUtils.hasText(response.engine()) ? response.engine() : ENGINE,
                    response.detail());
        };
    }

    private record ScanResponse(String status, String engine, String signature, String detail) {
    }
}
