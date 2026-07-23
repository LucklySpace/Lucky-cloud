package com.xy.lucky.live.netty;

import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.live.constant.Constants;
import com.xy.lucky.live.constant.LogConstant;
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
import io.netty.util.AttributeKey;
import io.netty.util.ReferenceCountUtil;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * 信令握手鉴权：WebSocket upgrade 前校验 JWT，把 userId 绑到 Channel 上。
 *
 * <p>网关对 {@code /live/**} 放行（与 {@code /im/**} 同口径），鉴权下沉到本服务，理由是 WS upgrade
 * 中途返回 401 对客户端很难处理，且信令服务需要一个<b>可信</b>的 userId —— 在此之前
 * {@link LiveChatServerHandler} 只能信任 join 报文里客户端自报的 userId，等于没有鉴权。</p>
 *
 * <p>握手通过后必须把 URI 重写为 {@link Constants#WS_PATH}：Netty 的
 * {@code WebSocketServerProtocolHandler} 默认 {@code checkStartsWith=false}，要求 {@code uri.equals(path)}
 * 严格相等，带上 {@code ?token=...} 就不再匹配，握手会静默穿透。im-connect 的 AuthHandler 同此做法。</p>
 */
@Slf4j(topic = LogConstant.NETTY)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class LiveAuthHandler extends ChannelInboundHandlerAdapter {

    /** 握手鉴权得到的可信 userId，后续所有信令都以它为准。 */
    public static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf("live.userId");
    /** Prometheus 指标抓取路径（通话层无 actuator，鉴权前短路暴露）。 */
    public static final String METRICS_PATH = "/metrics";

    private static final String BEARER_PREFIX = "bearer ";

    private final PrometheusMeterRegistry meterRegistry;

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof FullHttpRequest request)) {
            ctx.fireChannelRead(msg);
            return;
        }

        // 指标抓取：鉴权前短路（Netty 无 actuator），应答 Prometheus 文本并关闭，不进握手鉴权
        if (HttpMethod.GET.equals(request.method())
                && METRICS_PATH.equals(new QueryStringDecoder(request.uri()).path())) {
            try {
                writeMetricsResponse(ctx);
            } finally {
                ReferenceCountUtil.release(request);
            }
            return;
        }

        String token = extractToken(request);
        String userId = (token != null && JwtUtil.validateAccessToken(token)) ? JwtUtil.getUsername(token) : null;
        if (userId == null || userId.isBlank()) {
            // 打出失败原因（不含 token 明文）：排查时要能区分"客户端没带"和"带了但过期/签名不对"
            log.warn("信令握手鉴权失败: uri={}, reason={}, channelId={}",
                    sanitize(request.uri()), failureReason(token), ctx.channel().id().asShortText());
            ReferenceCountUtil.release(request);
            rejectAndClose(ctx);
            return;
        }

        log.debug("信令握手鉴权成功: userId={}, channelId={}", userId, ctx.channel().id().asShortText());
        ctx.channel().attr(USER_ID_ATTR).set(userId);

        // 抹掉 query，否则下游 WebSocketServerProtocolHandler 的严格路径比较不通过
        request.setUri(Constants.WS_PATH);

        removeSelf(ctx);
        ctx.fireChannelRead(request);
    }

    private String extractToken(FullHttpRequest request) {
        QueryStringDecoder decoder = new QueryStringDecoder(request.uri());
        // token 与 IM 主连接同名；accessToken 与网关 IMConstant.ACCESS_TOKEN_PARAM 同名，两者都收
        String fromQuery = firstParam(decoder, "token");
        if (fromQuery == null) {
            fromQuery = firstParam(decoder, "accessToken");
        }
        if (fromQuery != null) {
            return stripBearer(fromQuery);
        }

        String auth = request.headers().get(HttpHeaderNames.AUTHORIZATION);
        return auth != null && !auth.isBlank() ? stripBearer(auth) : null;
    }

    private String firstParam(QueryStringDecoder decoder, String name) {
        List<String> values = decoder.parameters().get(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        String value = values.getFirst();
        return value != null && !value.isBlank() ? value : null;
    }

    private String stripBearer(String token) {
        String trimmed = token.trim();
        return trimmed.toLowerCase().startsWith(BEARER_PREFIX) ? trimmed.substring(BEARER_PREFIX.length()).trim() : trimmed;
    }

    /** 回一个真正的 401，客户端 WebSocket 才能拿到明确的握手失败而不是空连接被断。 */
    private void rejectAndClose(ChannelHandlerContext ctx) {
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, HttpResponseStatus.UNAUTHORIZED, Unpooled.EMPTY_BUFFER);
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, 0);
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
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

    /** 单次鉴权：握手放行后本 handler 已完成使命，从 pipeline 摘掉。 */
    private void removeSelf(ChannelHandlerContext ctx) {
        try {
            ctx.pipeline().remove(this);
        } catch (NoSuchElementException ignored) {
        }
    }

    /** 鉴权失败原因，只用于日志，不泄露 token 内容。 */
    private String failureReason(String token) {
        if (token == null) {
            return "no_token(缺少 token/accessToken 参数与 Authorization 头)";
        }
        if (!JwtUtil.validateAccessToken(token)) {
            return "invalid_token(签名不符或已过期), len=" + token.length();
        }
        return "no_username_claim";
    }

    /** 日志里不打印 token 明文。 */
    private String sanitize(String uri) {
        int idx = uri.indexOf('?');
        return idx < 0 ? uri : uri.substring(0, idx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("信令握手鉴权异常，关闭连接: channelId={}, err={}",
                ctx.channel().id().asShortText(), cause.getMessage());
        ctx.close();
    }
}
