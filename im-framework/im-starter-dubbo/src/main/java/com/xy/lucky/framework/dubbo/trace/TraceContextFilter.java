package com.xy.lucky.framework.dubbo.trace;

import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.common.extension.Activate;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.Result;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.RpcException;
import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;

/**
 * Dubbo 链路上下文透传：把调用方 MDC 里的 traceId/spanId/requestId/userId 通过 RPC attachment
 * 带到提供方并回填其 MDC，使一次请求的<b>跨服务日志</b>能用同一 traceId 串联。
 *
 * <p>补齐了此前的断链：HTTP 入口有 {@code TraceIdFilter} 生成 traceId，但经 Dubbo 调用下游服务时
 * 上下文丢失、下游各自新生成，日志无法关联。本过滤器对全部 provider/consumer 生效（{@link Activate}），
 * 无需业务改动。提供方调用后还原 MDC，避免污染线程池复用的后续调用。
 */
@Activate(group = {CommonConstants.PROVIDER, CommonConstants.CONSUMER})
public class TraceContextFilter implements Filter {

    // grayTag：灰度/金丝雀标签随 RPC 透传，provider 回填 MDC 后多跳 RPC 由 GrayTagRoutingFilter 继续标签路由
    static final String[] CONTEXT_KEYS = {"traceId", "spanId", "requestId", "userId", "grayTag"};

    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {
        if (RpcContext.getServiceContext().isProviderSide()) {
            Map<String, String> previous = importFromAttachments(invocation);
            try {
                return invoker.invoke(invocation);
            } finally {
                restore(previous);
            }
        }
        exportToAttachments(invocation);
        return invoker.invoke(invocation);
    }

    /** 消费方：把本地 MDC 上下文写入 RPC attachment 随调用下行。 */
    static void exportToAttachments(Invocation invocation) {
        for (String key : CONTEXT_KEYS) {
            String value = MDC.get(key);
            if (value != null && !value.isEmpty()) {
                invocation.setAttachment(key, value);
            }
        }
    }

    /** 提供方：把 attachment 里的上下文回填 MDC，返回被覆盖的旧值以便调用后还原。 */
    static Map<String, String> importFromAttachments(Invocation invocation) {
        Map<String, String> previous = new HashMap<>();
        for (String key : CONTEXT_KEYS) {
            String value = invocation.getAttachment(key);
            if (value != null && !value.isEmpty()) {
                previous.put(key, MDC.get(key));
                MDC.put(key, value);
            }
        }
        return previous;
    }

    /** 还原提供方调用前的 MDC：原本没有的移除，原本有的还原，避免污染线程池后续任务。 */
    static void restore(Map<String, String> previous) {
        previous.forEach((key, old) -> {
            if (old == null) {
                MDC.remove(key);
            } else {
                MDC.put(key, old);
            }
        });
    }
}
