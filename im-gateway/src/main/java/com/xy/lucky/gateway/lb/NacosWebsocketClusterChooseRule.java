package com.xy.lucky.gateway.lb;

import com.xy.lucky.core.constants.NacosMetadataConstants;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.utils.json.JacksonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.*;
import org.springframework.cloud.loadbalancer.core.NoopServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;


/**
 * 自定义 im-connect 长连接服务的负载均衡
 * <p>
 * 自定义负载均衡实现需要实现 ReactorServiceInstanceLoadBalancer 接口 以及重写choose方法
 * 主类定义：
 * 自定义负载均衡处理类，只针对转发地址为im-connect的请求生效
 *
 * @LoadBalancerClient(value = "im-connect", configuration = {NacosWebsocketClusterChooseRule.class})
 * <p>
 * 配置开启负载均衡
 */
@Slf4j
public class NacosWebsocketClusterChooseRule implements ReactorServiceInstanceLoadBalancer {

    // 机器码
    private static final String IM_BROKER = NacosMetadataConstants.BROKER_ID;

    // metadata 中的连接数
    private static final String CONNECTION_COUNT = NacosMetadataConstants.CONNECTION_COUNT;

    // 轮询计数器
    private final AtomicInteger position = new AtomicInteger(0);

    private final ObjectProvider<ServiceInstanceListSupplier> serviceInstanceListSupplierProvider;

    private final ReactiveRedisTemplate<String, Object> reactiveRedisTemplate;

    /**
     * 路由表读模式：灰度期决定亲和查询走 Hash 桶还是旧 String 键。默认旧行为、绑定失败也回落安全默认。
     */
    @Value("${lucky.im.route.read-mode:STRING_ONLY}")
    private RouteReadMode routeReadMode = RouteReadMode.STRING_ONLY;

    public NacosWebsocketClusterChooseRule(ObjectProvider<ServiceInstanceListSupplier> serviceInstanceListSupplierProvider, ReactiveRedisTemplate<String, Object> reactiveRedisTemplate) {
        this.serviceInstanceListSupplierProvider = serviceInstanceListSupplierProvider;
        this.reactiveRedisTemplate = reactiveRedisTemplate;
    }

    @Override
    public Mono<Response<ServiceInstance>> choose(Request request) {
        RequestDataContext context = (RequestDataContext) request.getContext();
        String rawQuery = context.getClientRequest().getUrl().getRawQuery();
        String uid = extractQueryParam(rawQuery, "uid");

        if (uid == null) {
            log.warn("长连接负载均衡失败: event=gateway.websocket_lb action=choose status=failed reason=missing_uid queryParamCount={}",
                    countQueryParams(rawQuery));
            return Mono.just(new EmptyResponse());
        }

        log.debug("长连接负载均衡开始: event=gateway.websocket_lb action=choose status=start uid={} queryParamCount={}",
                uid, countQueryParams(rawQuery));

        ServiceInstanceListSupplier supplier = serviceInstanceListSupplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);
        return supplier.get(request).next().flatMap(instances -> {
            List<ServiceInstance> websocketInstances = instances.stream()
                    .filter(instance -> "ws".equalsIgnoreCase(
                            instance.getMetadata().get(NacosMetadataConstants.NETTY)))
                    .toList();
            if (websocketInstances.isEmpty()) {
                log.warn("长连接负载均衡失败: event=gateway.websocket_lb action=choose status=failed uid={} reason=no_connect_instance",
                        uid);
                return Mono.just(new EmptyResponse());
            }

            return getUserBroker(uid).map(brokerId -> {
                if (StringUtils.hasText(brokerId)) {
                    Optional<ServiceInstance> match = websocketInstances.stream()
                            .filter(i -> brokerId.equals(i.getMetadata().get(IM_BROKER)))
                            .findFirst();
                    if (match.isPresent()) {
                        return (Response<ServiceInstance>) new DefaultResponse(match.get());
                    }
                }
                return chooseByLeastConnection(websocketInstances);
            });
        });
    }

    /**
     * 最少连接数负载均衡算法
     */
    private Response<ServiceInstance> chooseByLeastConnection(List<ServiceInstance> instances) {
        ServiceInstance instance = instances.stream()
                .min(Comparator.comparingInt(this::getConnectionCount))
                .orElse(instances.get(Math.abs(position.incrementAndGet()) % instances.size()));

        log.debug("长连接负载均衡完成: event=gateway.websocket_lb action=choose status=success brokerId={} connectionCount={}",
                instance.getMetadata().get(IM_BROKER), getConnectionCount(instance));
        return new DefaultResponse(instance);
    }

    private Integer getConnectionCount(ServiceInstance instance) {
        try {
            String count = instance.getMetadata().get(CONNECTION_COUNT);
            return count != null ? Integer.parseInt(count) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 异步从 Redis 获取用户当前所在的一个 brokerId（新连接亲和到用户已在的节点）。
     *
     * <p>灰度期按 read-mode 读 Hash 桶 {@code im:route:{bucket}} 的 uid 字段（miss 回退旧 String 键）或旧 {@code im:user:{uid}}。
     * 路由值经统一 {@link JacksonUtils} 还原为 {@link IMRouteValue}——<b>修正旧实现的隐性失效</b>：注册表以类型化
     * WRAPPER_ARRAY 写入，反序列化得到的是 {@code List} 而非 {@code LinkedHashMap}，旧的
     * {@code instanceof LinkedHashMap} 恒为 false、亲和早已退化为轮询。取用户级 brokerId，缺失则取任一在线端 broker。
     */
    private Mono<String> getUserBroker(String uid) {
        Mono<Object> raw;
        if (routeReadMode.readsHash()) {
            Mono<Object> hash = reactiveRedisTemplate.opsForHash().get(RouteKeys.bucketKey(uid), uid);
            raw = routeReadMode.fallbackToString()
                    ? hash.switchIfEmpty(reactiveRedisTemplate.opsForValue().get(RouteKeys.legacyStringKey(uid)))
                    : hash;
        } else {
            raw = reactiveRedisTemplate.opsForValue().get(RouteKeys.legacyStringKey(uid));
        }
        return raw.map(this::brokerOf).defaultIfEmpty("");
    }

    /**
     * 把注册表原始载荷还原为 {@link IMRouteValue} 并取一个 broker；脏数据/解析失败返回空串（触发最少连接兜底）。
     */
    private String brokerOf(Object routeObj) {
        try {
            IMRouteValue routeValue = JacksonUtils.parseObject(routeObj, IMRouteValue.class);
            if (routeValue == null) {
                return "";
            }
            if (StringUtils.hasText(routeValue.getBrokerId())) {
                return routeValue.getBrokerId();
            }
            return routeValue.allBrokerIds().stream().findFirst().orElse("");
        } catch (Exception e) {
            return "";
        }
    }

    private String extractQueryParam(String query, String param) {
        if (!StringUtils.hasText(query)) {
            return null;
        }
        try {
            for (String p : query.split("&")) {
                String[] kv = p.split("=", 2);
                if (kv.length > 1 && kv[0].equals(param)) {
                    return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                }
            }
        } catch (Exception e) {
            log.debug("解析网关查询参数失败: event=gateway.websocket_lb action=parse-query status=failed param={} queryParamCount={}",
                    param, countQueryParams(query), e);
        }
        return null;
    }

    private int countQueryParams(String query) {
        if (!StringUtils.hasText(query)) {
            return 0;
        }
        return query.split("&").length;
    }
}
