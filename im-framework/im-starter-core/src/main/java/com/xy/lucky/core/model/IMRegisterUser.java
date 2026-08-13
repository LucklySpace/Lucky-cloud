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
 * IM 用户注册/登录请求实体，用于客户端连接 Netty 时的身份认证。
 * 支持多端登录，每个设备需唯一标识。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
public class IMRegisterUser implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 用户唯一标识（账号 ID）
     */
    private String userId;

    /**
     * 登录授权令牌（后端校验）
     */
    private String token;

    /**
     * 最近一次登录端所在的 brokerId。
     * <p>
     * <b>不要用它做多端路由</b>——它是用户级单值，后登录的端会覆盖先登录的端；跨 connect 节点的
     * 多端登录只会保留最后一个。多端路由请用 {@link #allBrokerIds()}（按设备聚合）。
     * 此字段保留用于兼容旧数据与单端场景兜底。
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
     * @param deviceId   本次连接的标识。<b>注意</b>：当前由 LoginProcess 传入的是 <i>requestId</i>，
     *                   即「本次连接」而非「这台设备」——客户端尚未上报稳定设备标识，重连即变。
     *                   仅可用于排查，<b>不可</b>当作设备身份持久化或对外暴露。
     * @param deviceType 设备类型（android/ios/mac/win/linux/web），见 {@code IMDeviceType}
     * @param brokerId   该端当前所连的 connect 节点；多端路由的依据，见 {@link #allBrokerIds()}
     * @param loginTime  该端登录时刻（epoch 毫秒，UTC），<b>以字符串承载</b>。旧记录无此字段 →
     *                   反序列化为 null，展示层需容忍缺失（灰度期老连接不会消失在设备列表里）。
     *                   为何是 String 见下方类型说明。
     */
    public record Driver(
            String deviceId,
            String deviceType,
            String brokerId,
            /*
             * loginTime 必须是 String，不能是 Long。这张注册表被两套 Jackson 读写：
             *   · 写 + im-connect 内部读：JacksonUtil（DefaultTyping.EVERYTHING）
             *   · im-message 读：Spring GenericJacksonJsonRedisSerializer（Jackson 3）
             * EVERYTHING 会把非 "natural type"（String/Boolean/Integer/Double 之外）包成
             * ["java.lang.Long", 123]；而 Spring 那套按具体字段类型读、不认这个包装 → 整表解析失败，
             * 连带消息路由一起挂。反过来若强行让写入不包装，EVERYTHING 自己又读不回来——
             * 两个读取方对 Long 的期望相互矛盾，无解。String 是 natural type，两边都读成裸值，
             * 是唯一能同时满足的表示。（Integer 装不下 epoch 毫秒，故用 String。）
             * 此坑此前被掩盖：Driver 原本三个字段全是 String，碰巧都落在 natural type 里。
             * 给注册表加任何字段都请沿用 String 承载。
             */
            String loginTime) {
    }
}
