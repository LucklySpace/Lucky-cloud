package com.xy.lucky.gateway.gray;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 灰度 / 金丝雀发布配置。
 *
 * <p>放在网关这个统一入口做「命中判定」：据规则决定一次请求是否进灰度泳道，命中后注入下游头
 * {@code X-Gray-Tag=version},该标签随 HTTP → 负载均衡 → 下游 → Dubbo RPC 全链路透传,始终落到灰度实例;
 * 无灰度实例时自动回退稳定版。规则托管 Nacos 配置,改后由 Spring Cloud 的 ConfigurationProperties 重绑定
 * 热更(与 {@code GatewayAuthProperties} 同机制),放量比例可无需重启逐步调大。
 *
 * <p>默认 {@code enabled=false}——不部署灰度实例时零行为变化。
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.gray")
public class GrayProperties {

    /** 灰度总开关。关闭时网关不做任何灰度判定,全部走稳定版。 */
    private boolean enabled = false;

    /**
     * 当前灰度批次标签,须与灰度实例的 {@code LUCKY_GRAY_VERSION}(Nacos 元数据 gray-version /
     * Dubbo provider URL 参数 dubbo.tag)一致。命中后即以此值作为 X-Gray-Tag。
     */
    private String version = "gray";

    /** 显式指定灰度的请求头(QA/内测定向验证)。带该头且非 false/0 即命中。 */
    private String grayHeader = "X-Gray";

    /** 注入下游、贯穿全链路的灰度标签头。须与 im-starter-logging 的 grayHeader 一致。 */
    private String tagHeader = "X-Gray-Tag";

    /** 网关认证注入的用户标识头(白名单/比例规则据此取 uid)。须与 im-auth/网关一致。 */
    private String userHeader = "X-User-Id";

    /**
     * WebSocket 握手取 uid 的查询参数名。im-connect/im-live 的 /im、/live 鉴权下沉到 Netty 握手、
     * 未走网关 GatewayAuthFilter(白名单),故 X-User-Id 头缺失;长连接以 {@code ?uid=xxx} 携带用户,
     * 网关据此让白名单/比例规则对 WS 也生效。与 im-connect NacosWebsocketClusterChooseRule 取参一致。
     */
    private String uidParam = "uid";

    /** 用户白名单:命中的 uid 进灰度(内部员工、种子用户)。 */
    private List<String> uidWhitelist = new ArrayList<>();

    /**
     * 按比例放量:对 uid 做稳定哈希取模 100,{@code floorMod(uid.hashCode(),100) < percentage} 命中。
     * 取值 0~100,0=不按比例放量。逐步调大即渐进放量。匿名请求(无 uid)不参与比例,恒走稳定版。
     */
    private int percentage = 0;
}
