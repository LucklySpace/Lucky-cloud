package com.xy.lucky.push.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.domain.PushAttemptPo;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.push.mapper.PushAttemptMapper;
import com.xy.lucky.push.mapper.PushTaskMapper;
import com.xy.lucky.push.provider.ProviderPushResult;
import com.xy.lucky.push.provider.PushProvider;
import com.xy.lucky.push.provider.PushProviderGuard;
import com.xy.lucky.resilience.ResilientCallExecutor;
import com.xy.lucky.push.service.impl.PushTaskServiceImpl;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushTaskStatus;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 推送任务编排的核心不变量：**去重、幂等、状态机收口**。
 *
 * <p>推送的失败是<b>静默</b>的——发不出去没人报错，用户只是收不到。所以这些不变量必须由
 * 测试钉住，而不是靠读代码确认。</p>
 *
 * <p>投递器同步执行（{@code Runnable::run}），让 enqueue → dispatch 的整条链在测试里可断言。</p>
 */
class PushTaskServiceImplTest {

    private PushTaskMapper taskMapper;
    private PushAttemptMapper attemptMapper;
    private PushDeviceService deviceService;
    private PushDeliveryPolicyService policyService;
    private RedisTemplate<String, Object> redisTemplate;
    private ValueOperations<String, Object> valueOps;
    private PushProperties properties;
    private FakeProvider provider;
    private PushTaskServiceImpl service;

    /** 可控的假通道：想让它成功/失败/抛异常都行。 */
    static final class FakeProvider implements PushProvider {
        ProviderPushResult next = ProviderPushResult.sent("ok");
        RuntimeException boom;
        int calls;

        @Override
        public PushChannel channel() {
            return PushChannel.FCM;
        }

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
            calls++;
            if (boom != null) {
                throw boom;
            }
            return next;
        }
    }

    /**
     * MyBatis-Plus 的 Lambda 条件构造器依赖实体的 TableInfo 缓存，而那是 Spring 启动时扫描注册的。
     * 纯单测没有 Spring 容器，必须手动注册，否则一用 LambdaUpdateWrapper 就抛
     * 「can not find lambda cache for this entity」。
     */
    @BeforeAll
    static void initMybatisPlusLambdaCache() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : List.of(PushTaskPo.class, PushDevicePo.class, PushAttemptPo.class)) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        taskMapper = mock(PushTaskMapper.class);
        attemptMapper = mock(PushAttemptMapper.class);
        deviceService = mock(PushDeviceService.class);
        policyService = mock(PushDeliveryPolicyService.class);
        redisTemplate = mock(RedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        provider = new FakeProvider();

        properties = new PushProperties();
        properties.setEnabled(true);
        properties.setMaxAttempts(3);
        properties.setDedupTtlSeconds(600);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        // 默认：去重键抢占成功
        when(valueOps.setIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        // 默认：认领成功
        when(taskMapper.update(any(), any())).thenReturn(1);
        when(policyService.evaluate(any(), any())).thenReturn(PushDeliveryDecision.allow());

        service = new PushTaskServiceImpl(
                taskMapper, attemptMapper, deviceService, properties, redisTemplate,
                new ObjectMapper(), mock(PushApiConverter.class), policyService,
                new PushProviderGuard(new ResilientCallExecutor(
                        CircuitBreakerRegistry.ofDefaults(), BulkheadRegistry.ofDefaults())),
                Runnable::run, // 同步执行，使整条链可断言
                List.of(provider));
    }

    private OfflinePushCommand command(String messageId, String... receivers) {
        OfflinePushCommand c = new OfflinePushCommand();
        c.setMessageId(messageId);
        c.setReceiverIds(new ArrayList<>(List.of(receivers)));
        return c;
    }

    private PushDevicePo device(long id) {
        PushDevicePo d = new PushDevicePo();
        d.setId(id);
        d.setChannel(PushChannel.FCM.name());
        d.setToken("token-" + id);
        return d;
    }

    /** 让 dispatch 内部的「回查任务」拿到一条可用任务。 */
    private void stubReload(PushTaskStatus status, int attemptCount) {
        when(taskMapper.selectOne(any())).thenAnswer(inv -> {
            PushTaskPo po = new PushTaskPo();
            po.setTaskId("t1");
            po.setReceiverId("u1");
            po.setStatus(status.name());
            po.setAttemptCount(attemptCount);
            return po;
        });
    }

    // ==================== 去重 ====================

    @Test
    void 同一消息同一接收者只入队一次() {
        when(valueOps.setIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class)))
                .thenReturn(true, false); // 第二次抢不到
        when(deviceService.listEnabledByUser(anyString())).thenReturn(List.of());
        stubReload(PushTaskStatus.PENDING, 0);

        service.enqueueOffline(command("m1", "u1"));
        service.enqueueOffline(command("m1", "u1"));

        verify(taskMapper, org.mockito.Mockito.times(1)).insert(any(PushTaskPo.class));
    }

    /**
     * 落库失败必须把去重键**还回去**。
     *
     * <p>去重键是「已受理」的凭据，而受理的凭据是任务已落库。任务没落库就没人认领它——
     * 重试调度器只捞库里的任务。此时键若留着，Rabbit 重投会被我们自己占的坑挡掉，
     * 这条推送就永久静默丢失了。</p>
     */
    @Test
    void 任务落库失败时释放去重键_否则重投会被自己占的坑挡掉() {
        doThrow(new RuntimeException("db down")).when(taskMapper).insert(any(PushTaskPo.class));

        assertThatThrownBy(() -> service.enqueueOffline(command("m1", "u1")))
                .isInstanceOf(RuntimeException.class);

        verify(redisTemplate).delete("im:push:dedup:m1:u1");
    }

    @Test
    void 推送关闭时直接跳过_不占去重键也不落库() {
        properties.setEnabled(false);

        assertThat(service.enqueueOffline(command("m1", "u1")).getStatus()).isNotNull();
        verify(taskMapper, never()).insert(any(PushTaskPo.class));
        verify(valueOps, never()).setIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class));
    }

    // ==================== 状态机收口 ====================

    @Test
    void 无可用设备时收敛为SKIPPED() {
        stubReload(PushTaskStatus.PENDING, 0);
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of());

        service.enqueueOffline(command("m1", "u1"));

        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.SKIPPED.name());
    }

    @Test
    void 全部设备成功时收敛为SENT() {
        stubReload(PushTaskStatus.PENDING, 0);
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(1)));
        provider.next = ProviderPushResult.sent("ok");

        service.enqueueOffline(command("m1", "u1"));

        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.SENT.name());
    }

    @Test
    void 失败且仍有次数时退回PENDING等重试() {
        stubReload(PushTaskStatus.PENDING, 0); // 认领后 attempt=1，上限 3
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(1)));
        provider.next = ProviderPushResult.failed("E", "boom");

        service.enqueueOffline(command("m1", "u1"));

        PushTaskPo saved = capturedTask();
        assertThat(saved.getStatus()).isEqualTo(PushTaskStatus.PENDING.name());
        assertThat(saved.getNextRetryTime()).isNotNull();
    }

    @Test
    void 失败且次数耗尽时收敛为FAILED() {
        stubReload(PushTaskStatus.PENDING, 2); // 认领后 attempt=3 = 上限
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(1)));
        provider.next = ProviderPushResult.failed("E", "boom");

        service.enqueueOffline(command("m1", "u1"));

        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.FAILED.name());
    }

    /**
     * 认领之后抛异常，也必须收口——否则任务会**永远停在 DISPATCHING**。
     *
     * <p>claimForDispatch 已经把 attemptCount 推进了；一旦耗尽，重试扫描的
     * {@code attemptCount < maxAttempts} 就再也捞不到它：既不是成功也不是失败，无人问津。</p>
     */
    @Test
    void 投递过程抛异常且次数耗尽时收敛为FAILED_不留僵尸DISPATCHING() {
        stubReload(PushTaskStatus.PENDING, 2); // 认领后 attempt=3 = 上限
        when(deviceService.listEnabledByUser("u1"))
                .thenThrow(new RuntimeException("device query exploded"));

        service.enqueueOffline(command("m1", "u1")); // 不应把异常抛给调用方

        assertThat(capturedStatus())
                .as("投递异常后任务停在 DISPATCHING，重试扫描再也捞不到它")
                .isEqualTo(PushTaskStatus.FAILED.name());
    }

    @Test
    void 投递过程抛异常但仍有次数时退回PENDING() {
        stubReload(PushTaskStatus.PENDING, 0);
        when(deviceService.listEnabledByUser("u1"))
                .thenThrow(new RuntimeException("transient"));

        service.enqueueOffline(command("m1", "u1"));

        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.PENDING.name());
    }

    /** 通道自身抛异常由 sendOne 兜住，转成 FAILED 结果参与状态收敛，不冒泡。 */
    @Test
    void 通道抛异常按失败处理_不中断其它设备() {
        stubReload(PushTaskStatus.PENDING, 2);
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(1), device(2)));
        provider.boom = new RuntimeException("provider exploded");

        service.enqueueOffline(command("m1", "u1"));

        assertThat(provider.calls).as("第一台设备炸了不该影响第二台").isEqualTo(2);
        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.FAILED.name());
    }

    // ==================== 认领（防重复投递） ====================

    @Test
    void 认领失败时不投递_避免与其它实例重复推送() {
        stubReload(PushTaskStatus.PENDING, 0);
        when(taskMapper.update(any(), any())).thenReturn(0); // 已被他人认领

        service.enqueueOffline(command("m1", "u1"));

        assertThat(provider.calls).isZero();
        verify(deviceService, never()).listEnabledByUser(anyString());
    }

    // ==================== 设备级幂等 ====================

    @Test
    void 已成功的设备不重复推送() {
        stubReload(PushTaskStatus.PENDING, 0);
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(1)));
        PushAttemptPo done = new PushAttemptPo();
        done.setDeviceId(1L);
        done.setStatus(com.xy.lucky.rpc.api.push.enums.PushResultStatus.SENT.name());
        when(attemptMapper.selectList(any())).thenReturn(List.of(done));

        service.enqueueOffline(command("m1", "u1"));

        assertThat(provider.calls).as("该设备本任务已发过，重投时不该再发").isZero();
        assertThat(capturedStatus()).isEqualTo(PushTaskStatus.SENT.name());
    }

    @Test
    void 无效token的设备会被失效掉() {
        stubReload(PushTaskStatus.PENDING, 2);
        when(deviceService.listEnabledByUser("u1")).thenReturn(List.of(device(7)));
        provider.next = ProviderPushResult.invalidToken("UNREGISTERED", "gone");

        service.enqueueOffline(command("m1", "u1"));

        verify(deviceService).invalidate(eq(7L), eq("UNREGISTERED"));
    }

    // ==================== 断言助手 ====================

    private PushTaskPo capturedTask() {
        var captor = org.mockito.ArgumentCaptor.forClass(PushTaskPo.class);
        verify(taskMapper, org.mockito.Mockito.atLeastOnce()).updateById(captor.capture());
        return captor.getValue();
    }

    private String capturedStatus() {
        return capturedTask().getStatus();
    }
}
