package com.xy.lucky.message.routing;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * HRW-first 下行路由配置（会合哈希预测用户所在 connect 节点，稳态免读 Redis 路由）。
 *
 * <p><b>为什么</b>:亿级/十亿级消息下，每条下行都读 {@code im:user:{uid}} 选 broker 是 Redis 读的头号来源。
 * 登录侧 {@code im-auth} 已用会合哈希把用户<b>定向</b>到某 connect 节点；下行侧复用<b>同一份</b>选择器
 * ({@link com.xy.lucky.core.connect.ConnectEndpointSelector}) 本地<b>预测</b>同一节点，稳态直投其 broker
 * 队列、<b>零 Redis 路由读</b>。
 *
 * <p><b>灰度</b>:整条快路径默认关。先开 {@code shadow-enabled} 与 Redis 权威路由并行对账(不改投递)，
 * 命中率达标后再开 {@code fast-path-enabled}。两开关任一为真才装配连接节点快照
 * ({@link ConnectNodeRegistry})；都为假时本模块<b>零装配、零行为变化</b>。
 *
 * <p><b>边界</b>:预测输入不含收件人<b>登录时</b>的区域/泳道(im-message 无从得知)，故多区域/金丝雀期命中率
 * 下降、回退权威路由(仍正确)；单区域无金丝雀时与登录定向逐位一致。见对账指标。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.message.routing.hrw")
public class HrwRoutingProperties {

    /**
     * 影子对账:并行计算 HRW 预测并与 Redis {@code allBrokerIds()} 比对打点，<b>不改变投递</b>(默认关)。
     * 用于灰度前采集命中/失配/多端分裂/预测在线但实际离线等指标，决定是否可切快路径。
     */
    private boolean shadowEnabled = false;

    /**
     * 快路径:先投 HRW 预测节点，连接侧回 route-miss 时回退权威路由(Phase 2，默认关)。
     */
    private boolean fastPathEnabled = false;

    /**
     * 连接节点快照刷新间隔(毫秒)。这是<b>按 broker 的周期性</b>读(服务发现 + {@code im:connect:load:*} 批量)，
     * <b>不是每消息读</b>；与 {@code im:connect:load} TTL 同量级即可。
     */
    private long refreshIntervalMs = 5000L;

    /** im-connect 在服务发现中的服务名。 */
    private String connectServiceId = "im-connect";
}
