package com.xy.lucky.core.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 在线路由表的<b>瘦身值</b>——Redis 里存的就是它（{@code im:route:{bucket}} 的 field=uid 对应的 value，
 * 灰度前是 {@code im:user:{uid}} 的 value）。
 *
 * <p>从 {@link IMRegisterUser} 拆出：后者继续当入站登录/通用 DTO，这里只保留<b>下行路由真正需要</b>的字段，
 * 削掉亿级键规模下的冗余：
 * <ul>
 *   <li>{@code userId}：等于键（Hash field）本身，重复存储；</li>
 *   <li>{@code token}：路由值里恒为 null，从不落表；</li>
 *   <li>{@code Driver.deviceId}：是「本次连接的 requestId」，全项目无任何路由/展示读取，纯死重。</li>
 * </ul>
 *
 * <p><b>双 Jackson 线格式契约（不可破）</b>：这张表由 im-connect 用
 * {@code JacksonUtil}（{@code DefaultTyping.NON_FINAL_AND_RECORDS} + {@code WRAPPER_ARRAY}）写入，被两套读取：
 * im-connect 自身（同一 mapper）、以及 im-message/im-live/im-gateway（Spring
 * {@code GenericJacksonJsonRedisSerializer} 或共享 {@code JacksonUtils} 的回退链）。因此本类<b>必须</b>位于
 * {@code com.xy.lucky.} 包下（多态校验器放行），且新增字段一律用 {@code String} 承载——见 {@link Driver#loginTime()}。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
public class IMRouteValue implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 最近一次登录端所在的 brokerId（用户级单值兜底）。
     * <p>
     * <b>不要用它做多端路由</b>——后登录端会覆盖先登录端，跨 connect 节点的多端只会保留最后一个。
     * 多端路由请用 {@link #allBrokerIds()}（按设备聚合）。保留它用于兼容旧数据/单端兜底，
     * 以及网关 WS 负载均衡的连接亲和（择一 broker 即可）。
     */
    private String brokerId;

    /**
     * 多平台设备信息：key = 设备分组（MOBILE/DESKTOP/WEB），value = 该端的驱动信息（含所在 broker）。
     */
    private Map<String, Driver> drivers;

    /**
     * 该用户当前在线的**全部** brokerId（去重）。
     * <p>
     * 多端可能分别连在不同 connect 节点上，消息必须投递到每个节点，否则只有一个端能实时收到。
     * 旧数据的 driver 没有 brokerId，此时回退到用户级 {@link #brokerId}，保证灰度期不丢投递。
     *
     * @return 去重后的 brokerId 集合（保持插入序，便于日志稳定）；无在线端时为空集合
     */
    public Set<String> allBrokerIds() {
        Set<String> brokers = new LinkedHashSet<>();
        if (drivers != null) {
            for (Driver driver : drivers.values()) {
                if (driver != null && driver.brokerId() != null && !driver.brokerId().isBlank()) {
                    brokers.add(driver.brokerId());
                }
            }
        }
        // 旧数据兜底：driver 未携带 broker 时用用户级 brokerId（单端语义，与改造前一致）
        if (brokers.isEmpty() && brokerId != null && !brokerId.isBlank()) {
            brokers.add(brokerId);
        }
        return brokers;
    }

    /**
     * 单端设备信息。{@link #drivers} 按 {@code DeviceGroup}（MOBILE/DESKTOP/WEB）为键，
     * 故<b>每组只留最后登录的那一台</b>——同组互踢即由此而来。
     *
     * @param deviceType 设备类型（android/ios/mac/win/linux/web），见 {@code IMDeviceType}
     * @param brokerId   该端当前所连的 connect 节点；多端路由的依据，见 {@link #allBrokerIds()}
     * @param loginTime  该端登录时刻（epoch 毫秒，UTC），<b>以字符串承载</b>。旧记录无此字段 →
     *                   反序列化为 null，展示层需容忍缺失。为何是 String 见下方类型说明。
     */
    public record Driver(
            String deviceType,
            String brokerId,
            /*
             * loginTime 必须是 String，不能是 Long。这张注册表被两套 Jackson 读写：
             *   · 写 + im-connect 内部读：JacksonUtil（NON_FINAL_AND_RECORDS + WRAPPER_ARRAY）
             *   · im-message/im-live/im-gateway 读：Spring GenericJacksonJsonRedisSerializer / 共享 JacksonUtils
             * 类型化写入会把非 "natural type"（String/Boolean/Integer/Double 之外）包成
             * ["java.lang.Long", 123]；而按具体字段类型读的一侧不认这个包装 → 整表解析失败，
             * 连带消息路由一起挂。String 是 natural type，两边都读成裸值，是唯一能同时满足的表示。
             * （Integer 装不下 epoch 毫秒，故用 String。）给本类加任何字段都请沿用 String 承载。
             */
            String loginTime) {
    }
}
