package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.count.PortConnectionCounterTemplate;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.util.ReferenceCountUtil;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 长连接节点健康探测端点（HTTP {@code GET /health}）。
 * <p>
 * 复用 WebSocket 端口上已有的 HTTP 编解码，向 im-system「服务监控」暴露：节点存活 +
 * 本端口/全节点的<b>实时长连接数</b>（已鉴权在线连接，来源 {@link PortConnectionCounterTemplate}）。
 * <p>
 * 处理器置于握手鉴权(auth)之前：命中 {@code /health} 直接短路应答并关闭连接，其余请求原样透传给
 * 后续的 WebSocket 握手鉴权，不影响正常业务链路；因未触发鉴权注册，健康探测连接也不会污染连接计数。
 */
@Slf4j(topic = LogConstant.Netty)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class ConnectHealthHandler extends ChannelInboundHandlerAdapter {

    /** 健康探测路径，与 im-system 探测端一致。 */
    public static final String HEALTH_PATH = "/health";
    /** Prometheus 指标抓取路径（连接层无 actuator，由此暴露）。 */
    public static final String METRICS_PATH = "/metrics";

    private final ConnectionLimitHandler connectionLimitHandler;
    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;
    private final RouteHeartbeatBatcher routeHeartbeatBatcher;
    private final PrometheusMeterRegistry meterRegistry;

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof FullHttpRequest request && HttpMethod.GET.equals(request.method())) {
            String path = new QueryStringDecoder(request.uri()).path();
            if (HEALTH_PATH.equals(path) || METRICS_PATH.equals(path)) {
                try {
                    if (METRICS_PATH.equals(path)) {
                        writeMetricsResponse(ctx);
                    } else {
                        writeHealthResponse(ctx);
                    }
                } finally {
                    ReferenceCountUtil.release(request);
                }
                return;
            }
        }
        // 非探测/指标请求：透传给后续握手鉴权（保留引用所有权，不释放）
        ctx.fireChannelRead(msg);
    }

    /** Prometheus 文本格式指标（text/plain; version=0.0.4）。探测短连接，应答后关闭。 */
    private void writeMetricsResponse(ChannelHandlerContext ctx) {
        ByteBuf content = Unpooled.copiedBuffer(meterRegistry.scrape(), StandardCharsets.UTF_8);
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, HttpResponseStatus.OK, content);
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; version=0.0.4; charset=utf-8");
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, content.readableBytes());
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private void writeHealthResponse(ChannelHandlerContext ctx) {
        int localPort = resolveLocalPort(ctx);
        int portConnections = localPort > 0 ? PortConnectionCounterTemplate.getConnectionCount(localPort) : 0;
        int nodeConnections = PortConnectionCounterTemplate.getAllConnectionCounts().values()
                .stream().mapToInt(AtomicInteger::get).sum();

        String json = "{\"status\":\"UP\",\"service\":\"im-connect\",\"port\":" + localPort
                + ",\"connections\":" + portConnections
                + ",\"nodeConnections\":" + nodeConnections
                + ",\"rawConnections\":" + connectionLimitHandler.getCurrentConnections()
                + ",\"heartbeatTracked\":" + heartbeatTimeoutWheel.getTrackedConnections()
                + ",\"heartbeatRefreshQueue\":" + routeHeartbeatBatcher.getQueueSize()
                + ",\"heartbeatRefreshRejected\":" + routeHeartbeatBatcher.getRejected()
                + ",\"heartbeatRefreshFailedBatches\":" + routeHeartbeatBatcher.getFailedBatches()
                + ",\"heartbeatRefreshCompleted\":" + routeHeartbeatBatcher.getRefreshed()
                + ",\"rejectedConnections\":" + connectionLimitHandler.getRejectedConnections() + "}";

        ByteBuf content = Unpooled.copiedBuffer(json, StandardCharsets.UTF_8);
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, HttpResponseStatus.OK, content);
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, content.readableBytes());
        // 探测为一次性短连接，应答后即关闭，避免占用长连接资源
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private int resolveLocalPort(ChannelHandlerContext ctx) {
        SocketAddress address = ctx.channel().localAddress();
        return address instanceof InetSocketAddress socketAddress ? socketAddress.getPort() : -1;
    }
}
