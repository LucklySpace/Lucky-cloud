package com.xy.lucky.live.mq;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.utils.json.JacksonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;

/**
 * im-live 的下行发布器：把呼叫信令帧<b>直接</b>下发到用户所在 connect 节点，不再经 im-message 中转。
 *
 * <p>与 im-message 的在线推送同一套机制、同一交换机（{@code IM-SERVER}）：
 * <ol>
 *   <li>读 connect 写入 Redis 的在线注册表（{@code im:user:<userId>} → {@link IMRegisterUser}），
 *       取该用户当前全部在线端所在的 broker（{@link IMRegisterUser#allBrokerIds()}）；</li>
 *   <li>按 {@code IMessageWrap{code,data,ids}} 组一份纯 JSON，向每个 broker 的 per-broker 队列
 *       （routingKey=brokerId）发布，connect 侧按 code 分发到对应 process 再落到用户 channel。</li>
 * </ol>
 *
 * <p>瞬时语义：只发在线端、不落离线库（通话状态过期即无意义）。用户不在线直接跳过；发布失败只告警，
 * 绝不反噬状态机——有界重试由 {@link com.xy.lucky.live.call.CallStateBroadcaster} 负责。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LiveDownlinkPublisher {

    private final LiveBrokerPublisher liveBrokerPublisher;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 把一帧控制消息下发给单个用户的全部在线端。
     *
     * <p>返回值只区分「在线与否」，把是否重试的决定权交给调用方：
     * <ul>
     *   <li>用户不在线（无 broker）→ 返回 {@code false}，<b>不抛异常</b>：与旧口径一致，通话状态过期即无意义，无需补投；</li>
     *   <li>在线但全部 broker 发布均异常 → <b>抛出</b>最后一个异常：由 {@link com.xy.lucky.live.call.CallStateBroadcaster}
     *       的有界重试（同 seq，客户端幂等）吸收 broker 抖动；</li>
     *   <li>在线且至少一端投递成功 → 返回 {@code true}。</li>
     * </ul>
     *
     * @param code   下行消息类型码（如 {@code VIDEO_MESSAGE}）
     * @param data   帧体（如 {@code IMCallState}）
     * @param userId 目标用户
     * @return true=至少投递到一个 broker；false=用户不在线
     */
    public boolean push(Integer code, Object data, String userId) {
        if (code == null || !StringUtils.hasText(userId)) {
            return false;
        }
        Set<String> brokers = onlineBrokersOf(userId);
        if (brokers.isEmpty()) {
            log.debug("通话下行跳过离线用户: event=call.downlink action=route status=skipped code={} userId={}",
                    code, userId);
            return false;
        }
        String payload = JacksonUtils.toJSONString(new IMessageWrap<>()
                .setCode(code)
                .setData(data)
                .setIds(List.of(userId)));
        boolean delivered = false;
        RuntimeException lastError = null;
        for (String broker : brokers) {
            try {
                liveBrokerPublisher.publishDownlink(broker, payload);
                delivered = true;
            } catch (RuntimeException e) {
                lastError = e;
                log.warn("通话下行发布失败: event=call.downlink action=publish status=failed transport={} code={} userId={} broker={} reason={}",
                        liveBrokerPublisher.transport(), code, userId, broker, e.getMessage());
            }
        }
        if (!delivered && lastError != null) {
            throw lastError; // 在线却一端未投出：交由上层重试，勿静默吞掉首帧
        }
        return delivered;
    }

    /** 读在线注册表，取该用户全部在线端的 broker 集合；不在线/脏数据返回空集。 */
    private Set<String> onlineBrokersOf(String userId) {
        try {
            String json = stringRedisTemplate.opsForValue().get(IMConstant.USER_CACHE_PREFIX + userId);
            if (!StringUtils.hasText(json)) {
                return Set.of();
            }
            IMRegisterUser registerUser = JacksonUtils.parseObject(json, IMRegisterUser.class);
            return registerUser == null ? Set.of() : registerUser.allBrokerIds();
        } catch (Exception e) {
            log.warn("读取在线注册表失败: event=call.downlink action=route-read status=degraded userId={} reason={}",
                    userId, e.getMessage(), e);
            return Set.of();
        }
    }
}
