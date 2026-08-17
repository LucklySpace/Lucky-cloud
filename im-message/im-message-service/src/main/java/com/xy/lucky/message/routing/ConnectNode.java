package com.xy.lucky.message.routing;

/**
 * 下行路由用的连接节点视图:{@link ConnectNodeRegistry} 从服务发现 + {@code im:connect:load:*} 负载快照
 * 组装的不可变投影，喂给共享定向选择器
 * ({@link com.xy.lucky.core.connect.ConnectEndpointSelector}) 做 HRW 预测。
 *
 * <p>字段口径与登录侧 {@code ServiceInstance} 元数据严格对齐(brokerId/region/gray/连接数/容量)，
 * 保证两侧预测「source-identical」。{@code brokerId} 即 im-message 下行 routingKey / 队列名 / Kafka
 * topic 后缀，可直接 {@code connectDownlinkDestination(brokerId)}。
 *
 * @param brokerId        broker 标识(= 下行 destination)
 * @param host            主机(仅用于同 broker 多实例的确定性去重)
 * @param port            端口(仅用于同 broker 多实例的确定性去重)
 * @param region          区域标识(缺省 null)
 * @param grayVersion     灰度泳道标签(非金丝雀为 null)
 * @param connectionCount 当前连接数(来自 {@code im:connect:load} 快照，未知为 0)
 * @param maxConnections  容量上限(未知/&le;0 表示不做容量门控)
 */
public record ConnectNode(
        String brokerId,
        String host,
        int port,
        String region,
        String grayVersion,
        long connectionCount,
        long maxConnections
) {
}
