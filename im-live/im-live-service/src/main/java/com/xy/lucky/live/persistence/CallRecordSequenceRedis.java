package com.xy.lucky.live.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * 通话记录消息的会话序号分配——与 im-message 的序号计数器<b>同键同脚本</b>，保证两模块写入同一会话
 * 的消息序号严格单调、互不重号。
 *
 * <p>键 {@code im:message:session:sequence:<sessionId>}、Lua「按需初始化 baseline + INCR」与
 * {@code SessionSequenceConfig}/{@code SessionSequenceRedis}（im-message）逐字一致；通话记录低频，
 * 故用步长 1（等价原逐条 INCR，零风险），不做块式预取。冷启动 key 不存在时用调用方给的 DB 最大序号
 * 作 baseline 重试（与 im-message 冷启动口径一致）。</p>
 */
@Component
@RequiredArgsConstructor
public class CallRecordSequenceRedis {

    /** 与 im-message SessionSequenceConfig.SESSION_SEQUENCE_KEY_PREFIX 逐字一致。 */
    private static final String KEY_PREFIX = "im:message:session:sequence:";
    /** baseline 缺失哨兵：脚本据此返回 -1，提示调用方加载 DB 最大序号后重试（与 im-message 一致）。 */
    private static final String NEED_BASELINE = "-1";

    /** 与 im-message SessionSequenceRedis.INIT_AND_INCRBY 逐字一致（step=1 即等价逐条 INCR）。 */
    private static final DefaultRedisScript<Long> INIT_AND_INCRBY = new DefaultRedisScript<>(
            """
                    local key = KEYS[1]
                    local baseline = ARGV[1]
                    local step = tonumber(ARGV[2])
                    local current = redis.call('GET', key)
                    if current == false or tonumber(current) == nil then
                      if baseline == '-1' then
                        return -1
                      end
                      redis.call('SET', key, baseline)
                    end
                    return redis.call('INCRBY', key, step)
                    """,
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 取会话下一个序号；冷启动时以 {@code baselineLoader}（DB 最大序号）播种。
     *
     * @param sessionId      会话 ID
     * @param baselineLoader 冷启动 baseline 加载器（DB 最大序号；返回 null 视为 0）
     * @return 单调序号（&gt;0）
     */
    public long next(long sessionId, Supplier<Long> baselineLoader) {
        String key = KEY_PREFIX + sessionId;
        long seq = exec(key, NEED_BASELINE);
        if (seq == -1L) {
            Long baseline = baselineLoader.get();
            seq = exec(key, String.valueOf(baseline == null ? 0L : baseline));
        }
        if (seq <= 0L) {
            throw new IllegalStateException("生成通话记录消息序号失败, sessionId=" + sessionId);
        }
        return seq;
    }

    private long exec(String key, String baselineArg) {
        Long result = stringRedisTemplate.execute(INIT_AND_INCRBY, List.of(key), baselineArg, "1");
        if (result == null) {
            throw new IllegalStateException("session sequence script returned null, key=" + key);
        }
        return result;
    }
}
