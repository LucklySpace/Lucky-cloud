package com.xy.lucky.framework.dubbo.gray;

import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.common.extension.Activate;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.Result;
import org.apache.dubbo.rpc.RpcException;
import org.apache.dubbo.rpc.cluster.filter.ClusterFilter;
import org.slf4j.MDC;

/**
 * 灰度 / 金丝雀标签路由（消费方）。
 *
 * <p>把当前线程 MDC 里的 {@code grayTag} 翻译成 Dubbo 内建标签路由所需的请求标签 attachment
 * {@code dubbo.tag}（{@link CommonConstants#TAG_KEY}）。Dubbo 的 {@code TagStateRouter} 即便<b>没有</b>
 * 任何动态 tag 规则，也会按「静态标签组」路由：请求带标签 → 只选 provider URL 参数 {@code dubbo.tag}
 * 相同的实例；无匹配且未强制（{@code dubbo.force.tag}）时 <b>failover 到无标签（稳定版）provider</b>——
 * 正是金丝雀「灰度优先、缺灰度回退稳定」的语义；请求无标签时只落无标签 provider，灰度实例被天然隔离。
 * 因此本方案零 Nacos 规则即可生效。
 *
 * <p><b>为什么是 {@link ClusterFilter} 而不是普通 {@code Filter}</b>：标签路由发生在 cluster invoker 的
 * {@code list()}（Directory 路由）阶段，早于普通 consumer {@code Filter}（后者已在选定单个 invoker 之后）。
 * {@code ClusterFilter} 包裹在 {@code AbstractClusterInvoker} 之外、路由之前执行，此处写入 invocation 的
 * attachment 才能被路由读到。（同理 —— 不要把这段逻辑并进 {@code TraceContextFilter}，那是普通 Filter，太晚。）
 *
 * <p><b>grayTag 从哪来、怎么多跳</b>：HTTP 入口由 im-starter-logging 的 {@code TraceIdFilter} 读 {@code X-Gray-Tag}
 * 头写入 MDC；跨 RPC 由 {@code TraceContextFilter} 随 attachment 透传并在 provider 侧回填 MDC，故多跳 RPC 的
 * 每一跳都能在本过滤器重新据 MDC 打标，保证整条链路始终落在同一泳道。
 */
@Activate(group = CommonConstants.CONSUMER)
public class GrayTagRoutingFilter implements ClusterFilter {

    /** 与 im-starter-logging LoggingProperties.mdcGrayKey / TraceContextFilter CONTEXT_KEYS 中的 grayTag 同名。 */
    static final String MDC_GRAY_KEY = "grayTag";

    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {
        String grayTag = MDC.get(MDC_GRAY_KEY);
        if (grayTag != null && !grayTag.isEmpty()) {
            // 直接写 invocation attachment；AbstractClusterInvoker 后续以 addObjectAttachmentsIfAbsent
            // 合并 RpcContext，不会覆盖此值，路由 TagStateRouter 即以此选灰度实例。
            invocation.setAttachment(CommonConstants.TAG_KEY, grayTag);
        }
        return invoker.invoke(invocation);
    }
}
