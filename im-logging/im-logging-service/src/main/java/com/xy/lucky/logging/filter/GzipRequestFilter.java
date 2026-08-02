package com.xy.lucky.logging.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.GZIPInputStream;

/**
 * 解压 gzip 请求体的 WebFilter(与业务侧 {@code AsyncLogSender} 的 {@code Content-Encoding: gzip} 对接)。
 *
 * <p>WebFlux 默认<b>不</b>解压请求体,故日志批量上报若压缩,需在此透明解压后交给下游按 JSON 解析。
 * 请求无 gzip 头则直接放行(幂等);解压设 {@link #MAX_DECOMPRESSED} 上限防 gzip 炸弹 OOM。
 * 只压缩体的采集是<b>网络低消耗</b>(带宽↓),CPU 代价换带宽,内网按需开(采集端 gzipEnabled 控制)。
 */
@Slf4j
@Component
public class GzipRequestFilter implements WebFilter, Ordered {

    /** 防 gzip 炸弹:单请求解压上限(日志批量远小于此)。 */
    private static final long MAX_DECOMPRESSED = 64L * 1024 * 1024;

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE; // 先于编解码读取请求体
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String encoding = exchange.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING);
        if (encoding == null || !encoding.toLowerCase().contains("gzip")) {
            return chain.filter(exchange);
        }

        ServerHttpRequest decorated = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public Flux<DataBuffer> getBody() {
                return DataBufferUtils.join(super.getBody())
                        .map(joined -> {
                            byte[] compressed = new byte[joined.readableByteCount()];
                            joined.read(compressed);
                            DataBufferUtils.release(joined);
                            byte[] plain = gunzip(compressed);
                            return exchange.getResponse().bufferFactory().wrap(plain);
                        })
                        .flux();
            }

            @Override
            public HttpHeaders getHeaders() {
                HttpHeaders headers = new HttpHeaders();
                headers.putAll(super.getHeaders());
                headers.remove(HttpHeaders.CONTENT_ENCODING);   // 已解压,勿让下游再解
                headers.remove(HttpHeaders.CONTENT_LENGTH);      // 长度已变,交由流式读取
                return headers;
            }
        };

        return chain.filter(exchange.mutate().request(decorated).build());
    }

    private byte[] gunzip(byte[] compressed) {
        try (ByteArrayInputStream bis = new ByteArrayInputStream(compressed);
             GZIPInputStream gz = new GZIPInputStream(bis);
             ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, compressed.length * 3))) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int n;
            while ((n = gz.read(buffer)) > 0) {
                total += n;
                if (total > MAX_DECOMPRESSED) {
                    throw new IllegalStateException("gzip 解压超过上限,疑似 gzip 炸弹");
                }
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } catch (Exception e) {
            // 解压失败:退回原始字节(也许其实未压缩),交由下游按 JSON 解析(不合法则 400),不影响服务
            log.debug("gzip 请求体解压失败,按原始字节透传: {}", e.getMessage());
            return compressed;
        }
    }
}
