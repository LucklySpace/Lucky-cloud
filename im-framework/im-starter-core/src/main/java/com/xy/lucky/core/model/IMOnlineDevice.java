package com.xy.lucky.core.model;

import java.io.Serializable;

/**
 * 一台在线设备（「已登录设备」列表的传输模型）。
 *
 * <p>数据源是 connect 层写入 Redis 的在线注册表 {@link IMRegisterUser}，
 * 因此它表达的是<b>「此刻还连着的端」</b>，不是历史登录记录——用户杀进程/断网后该端即消失。
 *
 * <p><b>为什么没有设备名</b>：注册表按 {@code DeviceGroup} 为键、每组只留一台，
 * 且客户端目前不上报稳定设备标识与设备名（详见 {@link IMRegisterUser.Driver#deviceId()}）。
 * 要做到微信那样的「Dennis 的 MacBook Pro」「同时挂两台 Mac」，需要客户端上报持久化 deviceId
 * 并把注册表改为按 deviceId 存——那会动到多端 broker 路由，是另一个量级的改动。
 *
 * @param deviceGroup 设备分组：MOBILE / DESKTOP / WEB。每组至多一台，故它同时也是这条记录的唯一键
 * @param deviceType  具体类型：android/ios/mac/win/linux/web，展示与踢下线都按它
 * @param loginTime   登录时刻（epoch 毫秒）；灰度期老连接的注册表记录没有该字段，会是 null
 * @param current     是否为发起查询的这一端（客户端据此标「本机」并禁用踢下线）
 */
public record IMOnlineDevice(String deviceGroup,
                             String deviceType,
                             Long loginTime,
                             boolean current) implements Serializable {
}
