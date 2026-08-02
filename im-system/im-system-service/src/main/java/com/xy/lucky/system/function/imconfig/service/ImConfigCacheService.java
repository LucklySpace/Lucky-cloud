package com.xy.lucky.system.function.imconfig.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.system.function.imconfig.domain.ImConfigPo;
import com.xy.lucky.system.function.imconfig.mapper.ImConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * IM 运行时配置快照发布：{@code im_config}（业务库）→ Redis。
 *
 * <p><b>Redis 契约</b>（消费方：im-auth {@code SmsRuntimeConfig}；后续 IM 侧配置消费方同此）：
 * <ul>
 *   <li>{@code im:config:all}     Hash：field=config_key，value=config_value <b>裸串</b>（仅启用未删行）</li>
 *   <li>{@code im:config:version} String：发布时间戳</li>
 *   <li>{@code im:config:refresh} 频道：发布后广播版本（消费方可订阅；轮询 TTL 缓存亦可）</li>
 * </ul>
 * 与管理库 sys_config 的 {@code im:system:config:all}（value 为行包装 JSON）是<b>两套独立契约</b>，勿混。
 *
 * <p>发布时机：应用就绪 + 每次保存事务提交后（与 {@code SystemConfigCacheService} 同模式）。
 * 全量覆写采用「先写临时键再 RENAME」保证读侧原子可见，避免清空-重写窗口读到半份快照。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImConfigCacheService {

    public static final String CONFIG_HASH = "im:config:all";
    public static final String VERSION_KEY = "im:config:version";
    public static final String REFRESH_CHANNEL = "im:config:refresh";
    private static final String STAGING_HASH = "im:config:all:staging";

    private final ImConfigMapper imConfigMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @EventListener(ApplicationReadyEvent.class)
    public void publishOnReady() {
        publish();
    }

    /** 保存链路调用：事务提交后发布，未在事务中则立即发布。 */
    public void publishAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish();
                }
            });
        } else {
            publish();
        }
    }

    public void publish() {
        try {
            List<ImConfigPo> rows = imConfigMapper.selectList(new LambdaQueryWrapper<ImConfigPo>()
                    .eq(ImConfigPo::getEnabled, true)
                    .eq(ImConfigPo::getDeleted, false));
            Map<String, String> snapshot = rows.stream().collect(Collectors.toMap(
                    ImConfigPo::getConfigKey,
                    row -> row.getConfigValue() == null ? "" : row.getConfigValue(),
                    (a, b) -> b));
            String version = String.valueOf(System.currentTimeMillis());

            stringRedisTemplate.delete(STAGING_HASH);
            if (!snapshot.isEmpty()) {
                stringRedisTemplate.opsForHash().putAll(STAGING_HASH, snapshot);
                stringRedisTemplate.rename(STAGING_HASH, CONFIG_HASH);
            } else {
                stringRedisTemplate.delete(CONFIG_HASH);
            }
            stringRedisTemplate.opsForValue().set(VERSION_KEY, version);
            stringRedisTemplate.convertAndSend(REFRESH_CHANNEL, version);
            log.info("IM 运行时配置快照发布完成: event=system.im-config action=publish status=success keys={} version={}",
                    snapshot.size(), version);
        } catch (Exception e) {
            // fail-open:发布失败不阻断管理操作,消费方继续用旧快照/自身兜底
            log.warn("IM 运行时配置快照发布失败: event=system.im-config action=publish status=failed reason={}",
                    e.getMessage(), e);
        }
    }
}
