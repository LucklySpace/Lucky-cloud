package com.xy.lucky.logging.trace;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

public class TraceIdFilter implements Filter {
    private static final Logger log = LoggerFactory.getLogger("request");

    private String traceHeader = "X-Trace-Id";
    private String spanHeader = "X-Span-Id";
    private String requestHeader = "X-Request-Id";
    private String userHeader = "X-User-Id";
    private String mdcTraceKey = "traceId";
    private String mdcSpanKey = "spanId";
    private String mdcRequestKey = "requestId";
    private String mdcUserKey = "userId";
    private boolean requestLogEnabled = true;
    private double requestLogSampleRate = 0.01D;
    private long slowRequestThresholdMs = 1000L;
    private int maxUserAgentLength = 160;

    public TraceIdFilter() {
    }

    public TraceIdFilter(String traceHeader, String spanHeader, String mdcTraceKey, String mdcSpanKey) {
        this.traceHeader = traceHeader;
        this.spanHeader = spanHeader;
        this.mdcTraceKey = mdcTraceKey;
        this.mdcSpanKey = mdcSpanKey;
    }

    public TraceIdFilter(String traceHeader, String spanHeader, String requestHeader, String userHeader,
                         String mdcTraceKey, String mdcSpanKey, String mdcRequestKey, String mdcUserKey) {
        this.traceHeader = traceHeader;
        this.spanHeader = spanHeader;
        this.requestHeader = requestHeader;
        this.userHeader = userHeader;
        this.mdcTraceKey = mdcTraceKey;
        this.mdcSpanKey = mdcSpanKey;
        this.mdcRequestKey = mdcRequestKey;
        this.mdcUserKey = mdcUserKey;
    }

    public TraceIdFilter(String traceHeader, String spanHeader, String requestHeader, String userHeader,
                         String mdcTraceKey, String mdcSpanKey, String mdcRequestKey, String mdcUserKey,
                         boolean requestLogEnabled, double requestLogSampleRate,
                         long slowRequestThresholdMs, int maxUserAgentLength) {
        this(traceHeader, spanHeader, requestHeader, userHeader,
                mdcTraceKey, mdcSpanKey, mdcRequestKey, mdcUserKey);
        this.requestLogEnabled = requestLogEnabled;
        this.requestLogSampleRate = normalizeSampleRate(requestLogSampleRate);
        this.slowRequestThresholdMs = Math.max(0L, slowRequestThresholdMs);
        this.maxUserAgentLength = Math.max(32, maxUserAgentLength);
    }

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        String th = filterConfig.getInitParameter("traceHeader");
        String sh = filterConfig.getInitParameter("spanHeader");
        String rh = filterConfig.getInitParameter("requestHeader");
        String uh = filterConfig.getInitParameter("userHeader");
        String tk = filterConfig.getInitParameter("mdcTraceKey");
        String sk = filterConfig.getInitParameter("mdcSpanKey");
        String rk = filterConfig.getInitParameter("mdcRequestKey");
        String uk = filterConfig.getInitParameter("mdcUserKey");
        if (th != null && !th.isBlank()) traceHeader = th;
        if (sh != null && !sh.isBlank()) spanHeader = sh;
        if (rh != null && !rh.isBlank()) requestHeader = rh;
        if (uh != null && !uh.isBlank()) userHeader = uh;
        if (tk != null && !tk.isBlank()) mdcTraceKey = tk;
        if (sk != null && !sk.isBlank()) mdcSpanKey = sk;
        if (rk != null && !rk.isBlank()) mdcRequestKey = rk;
        if (uk != null && !uk.isBlank()) mdcUserKey = uk;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String traceId = getOrGenerate(req, traceHeader, mdcTraceKey);
        String spanId = getOrGenerate(req, spanHeader, mdcSpanKey);
        String requestId = getOrGenerate(req, requestHeader, mdcRequestKey);
        String userId = req.getHeader(userHeader);
        if (userId != null && !userId.isBlank()) {
            MDC.put(mdcUserKey, userId);
        }
        long start = System.nanoTime();
        try {
            resp.setHeader(traceHeader, traceId);
            resp.setHeader(spanHeader, spanId);
            resp.setHeader(requestHeader, requestId);
            chain.doFilter(request, response);
        } finally {
            long costMs = (System.nanoTime() - start) / 1_000_000L;
            int status = resp.getStatus();
            if (shouldLog(status, costMs)) {
                log.info("接口请求完成: method={}, uri={}, status={}, costMs={}, clientIp={}, userAgent={}, traceId={}, spanId={}, requestId={}, userId={}",
                        req.getMethod(),
                        req.getRequestURI(),
                        status,
                        costMs,
                        resolveClientIp(req),
                        trim(req.getHeader("User-Agent"), maxUserAgentLength),
                        traceId,
                        spanId,
                        requestId,
                        userId);
            }
            MDC.remove(mdcTraceKey);
            MDC.remove(mdcSpanKey);
            MDC.remove(mdcRequestKey);
            MDC.remove(mdcUserKey);
        }
    }

    private String getOrGenerate(HttpServletRequest request, String header, String mdcKey) {
        String id = request.getHeader(header);
        if (id == null || id.isBlank()) {
            id = newId();
        }
        MDC.put(mdcKey, id);
        return id;
    }

    private boolean shouldLog(int status, long costMs) {
        if (!requestLogEnabled) {
            return false;
        }
        if (status >= 400 || costMs >= slowRequestThresholdMs) {
            return true;
        }
        return requestLogSampleRate >= 1D || ThreadLocalRandom.current().nextDouble() < requestLogSampleRate;
    }

    private double normalizeSampleRate(double sampleRate) {
        if (Double.isNaN(sampleRate) || sampleRate <= 0D) {
            return 0D;
        }
        return Math.min(sampleRate, 1D);
    }

    private String newId() {
        return Long.toHexString(ThreadLocalRandom.current().nextLong()) + Long.toHexString(System.nanoTime());
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            int comma = forwardedFor.indexOf(',');
            return comma >= 0 ? forwardedFor.substring(0, comma).trim() : forwardedFor.trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private String trim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
