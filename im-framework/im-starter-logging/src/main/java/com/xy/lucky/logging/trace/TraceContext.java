package com.xy.lucky.logging.trace;

import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 链路上下文(MDC)工具:traceId 生成 + 跨线程/入口传播的单一来源。
 *
 * <p>tracing 全仓是自研 MDC 方案(无 Sleuth/Brave/OTel)。HTTP 入口({@link TraceIdFilter}/TraceWebFilter)
 * 与 Dubbo(im-starter-dubbo TraceContextFilter)已覆盖各自边界;本类补齐其余边界的通用能力:
 * <ul>
 *   <li><b>跨线程</b>——{@link #wrap(Runnable)} 把提交线程的 MDC 快照带到执行线程,执行后还原,
 *       供 {@link MdcTaskDecorator}/{@link MdcExecutors} 给所有线程池自动传播;</li>
 *   <li><b>入口起链</b>——{@link #beginInbound}/{@link #wrapEntry} 为 Netty 帧、定时任务这类无上游
 *       上下文的根,现起一个新 traceId。</li>
 * </ul>
 * MDC 键与 HTTP/Dubbo 侧一致({@code traceId} 等),logback pattern 用 {@code %X{traceId}} 直接取。
 */
public final class TraceContext {

    public static final String TRACE_ID = "traceId";
    public static final String SPAN_ID = "spanId";
    public static final String REQUEST_ID = "requestId";
    public static final String USER_ID = "userId";
    public static final String GRAY_TAG = "grayTag";

    private TraceContext() {
    }

    /** 生成一个 traceId(与 HTTP {@link TraceIdFilter} 同算法——单一来源,避免多处漂移)。 */
    public static String newId() {
        return Long.toHexString(ThreadLocalRandom.current().nextLong()) + Long.toHexString(System.nanoTime());
    }

    /** 当前 MDC 无 traceId 时补一个;返回是否新建(调用方据此决定收尾是否清理)。 */
    public static boolean ensureTraceId() {
        if (MDC.get(TRACE_ID) == null) {
            MDC.put(TRACE_ID, newId());
            return true;
        }
        return false;
    }

    /** 入口起链:现起新 traceId,并带上 userId/requestId(为空则不写)。调用方须在结束时 {@link #clear()}。 */
    public static void beginInbound(String userId, String requestId) {
        MDC.put(TRACE_ID, newId());
        if (userId != null && !userId.isEmpty()) {
            MDC.put(USER_ID, userId);
        }
        if (requestId != null && !requestId.isEmpty()) {
            MDC.put(REQUEST_ID, requestId);
        }
    }

    /**
     * 入口起链(调度/复用工作线程用):先清掉本线程可能残留的旧上下文,再现起一个新 traceId。
     * 与 {@link #beginInbound} 的区别:beginInbound 用于 Netty 帧(上游已保证线程 MDC 干净、不清理),
     * begin 用于 Quartz 等复用线程(必须先清残留,避免误用上一次任务的 traceId)。调用方须收尾 {@link #clear()}。
     */
    public static void begin() {
        MDC.clear();
        MDC.put(TRACE_ID, newId());
    }

    /** 清空当前线程 MDC。 */
    public static void clear() {
        MDC.clear();
    }

    /**
     * 传播式包装:提交线程的 MDC 快照在执行线程还原;若快照无 traceId 则现补一个
     * (无上游上下文的根任务也拿到链路);执行完还原执行线程原有 MDC,避免污染池化线程。
     */
    public static Runnable wrap(Runnable task) {
        if (task == null) {
            return null;
        }
        final Map<String, String> captured = MDC.getCopyOfContextMap();
        return () -> {
            final Map<String, String> previous = MDC.getCopyOfContextMap();
            setOrClear(captured);
            ensureTraceId();
            try {
                task.run();
            } finally {
                setOrClear(previous);
            }
        };
    }

    /** {@link #wrap(Runnable)} 的 Callable 版。 */
    public static <T> Callable<T> wrap(Callable<T> task) {
        if (task == null) {
            return null;
        }
        final Map<String, String> captured = MDC.getCopyOfContextMap();
        return () -> {
            final Map<String, String> previous = MDC.getCopyOfContextMap();
            setOrClear(captured);
            ensureTraceId();
            try {
                return task.call();
            } finally {
                setOrClear(previous);
            }
        };
    }

    /**
     * 入口式包装:<b>每次执行</b>都现起一个新 traceId(忽略提交时上下文),执行后还原执行线程原有 MDC。
     * 用于周期性调度(scheduleAtFixedRate/WithFixedDelay)——每一轮都是独立的链路根。
     */
    public static Runnable wrapEntry(Runnable task) {
        if (task == null) {
            return null;
        }
        return () -> {
            final Map<String, String> previous = MDC.getCopyOfContextMap();
            MDC.clear();
            MDC.put(TRACE_ID, newId());
            try {
                task.run();
            } finally {
                setOrClear(previous);
            }
        };
    }

    private static void setOrClear(Map<String, String> mdc) {
        if (mdc == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(mdc);
        }
    }
}
