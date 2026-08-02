package com.xy.lucky.logging.filter;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Flux;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * gzip 请求体在过滤器处被透明解压,下游拿到明文 JSON;非 gzip 请求原样放行。
 * 对应采集端 AsyncLogSender 的 Content-Encoding: gzip。
 */
class GzipRequestFilterTest {

    private final DefaultDataBufferFactory factory = new DefaultDataBufferFactory();
    private final GzipRequestFilter filter = new GzipRequestFilter();

    @Test
    void decompressesGzipRequestBodyForDownstream() throws Exception {
        String json = "[{\"level\":\"INFO\",\"module\":\"m\",\"service\":\"s\",\"message\":\"hi\"}]";
        byte[] gz = gzip(json.getBytes(StandardCharsets.UTF_8));

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/logs/batch")
                .header(HttpHeaders.CONTENT_ENCODING, "gzip")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .body(Flux.just(factory.wrap(gz)));
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<String> downstream = new AtomicReference<>();
        WebFilterChain chain = ex -> DataBufferUtils.join(ex.getRequest().getBody())
                .doOnNext(buf -> {
                    byte[] bytes = new byte[buf.readableByteCount()];
                    buf.read(bytes);
                    DataBufferUtils.release(buf);
                    downstream.set(new String(bytes, StandardCharsets.UTF_8));
                    // 解压后应去掉 Content-Encoding,避免下游二次解压
                    assertThat(ex.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING)).isNull();
                })
                .then();

        filter.filter(exchange, chain).block();

        assertThat(downstream.get()).isEqualTo(json);
    }

    @Test
    void passesThroughNonGzipRequestUnchanged() {
        String json = "[{\"level\":\"INFO\"}]";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/logs/batch")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .body(Flux.just(factory.wrap(json.getBytes(StandardCharsets.UTF_8))));
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<String> downstream = new AtomicReference<>();
        WebFilterChain chain = ex -> DataBufferUtils.join(ex.getRequest().getBody())
                .doOnNext(buf -> {
                    byte[] bytes = new byte[buf.readableByteCount()];
                    buf.read(bytes);
                    DataBufferUtils.release(buf);
                    downstream.set(new String(bytes, StandardCharsets.UTF_8));
                })
                .then();

        filter.filter(exchange, chain).block();

        assertThat(downstream.get()).isEqualTo(json);
    }

    private static byte[] gzip(byte[] raw) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(raw);
        }
        return bos.toByteArray();
    }
}
