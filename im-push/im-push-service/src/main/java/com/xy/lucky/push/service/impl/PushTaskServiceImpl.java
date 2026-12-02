package com.xy.lucky.push.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.api.dto.PushTaskPageQuery;
import com.xy.lucky.push.api.vo.PushTaskVo;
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
import com.xy.lucky.push.service.PushDeliveryDecision;
import com.xy.lucky.push.service.PushDeliveryPolicyService;
import com.xy.lucky.push.service.PushDeviceService;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import com.xy.lucky.rpc.api.push.enums.PushResultStatus;
import com.xy.lucky.rpc.api.push.enums.PushTaskStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PushTaskServiceImpl implements PushTaskService {

    private static final String DEDUP_PREFIX = "im:push:dedup:";

    private final PushTaskMapper pushTaskMapper;
    private final PushAttemptMapper pushAttemptMapper;
    private final PushDeviceService pushDeviceService;
    private final PushProperties pushProperties;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final PushApiConverter pushApiConverter;
    private final PushDeliveryPolicyService pushDeliveryPolicyService;
    private final PushProviderGuard pushProviderGuard;
    private final Executor pushDispatchExecutor;
    private final Map<PushChannel, PushProvider> providers = new EnumMap<>(PushChannel.class);

    public PushTaskServiceImpl(PushTaskMapper pushTaskMapper,
                               PushAttemptMapper pushAttemptMapper,
                               PushDeviceService pushDeviceService,
                               PushProperties pushProperties,
                               RedisTemplate<String, Object> redisTemplate,
                               ObjectMapper objectMapper,
                               PushApiConverter pushApiConverter,
                               PushDeliveryPolicyService pushDeliveryPolicyService,
                               PushProviderGuard pushProviderGuard,
                               @Qualifier("pushDispatchExecutor") Executor pushDispatchExecutor,
                               List<PushProvider> providerList) {
        this.pushTaskMapper = pushTaskMapper;
        this.pushAttemptMapper = pushAttemptMapper;
        this.pushDeviceService = pushDeviceService;
        this.pushProperties = pushProperties;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.pushApiConverter = pushApiConverter;
        this.pushDeliveryPolicyService = pushDeliveryPolicyService;
        this.pushProviderGuard = pushProviderGuard;
        this.pushDispatchExecutor = pushDispatchExecutor;
        for (PushProvider provider : providerList) {
            providers.put(provider.channel(), provider);
        }
    }

    @Override
    public PushSendResult enqueueOffline(OfflinePushCommand command) {
        if (!pushProperties.isEnabled()) {
            return PushSendResult.skipped("push disabled");
        }
        if (command == null || CollectionUtils.isEmpty(command.getReceiverIds())) {
            return PushSendResult.skipped("empty receivers");
        }
        String firstTaskId = null;
        for (String receiverId : command.getReceiverIds()) {
            if (!StringUtils.hasText(receiverId)) {
                continue;
            }
            String dedupRedisKey = DEDUP_PREFIX + buildDedupKey(command.getMessageId(), receiverId);
            Boolean dedupOk = redisTemplate.opsForValue()
                    .setIfAbsent(dedupRedisKey, "1", Math.max(1, pushProperties.getDedupTtlSeconds()), TimeUnit.SECONDS);
            if (Boolean.FALSE.equals(dedupOk)) {
                continue;
            }
            PushTaskPo task = buildTask(command, receiverId);
            try {
                pushTaskMapper.insert(task);
            } catch (Exception e) {
                // 去重键是「本条已受理」的凭据，而受理的凭据是**任务已落库**。任务没落库就没人认领它：
                // 重试调度器只捞库里的任务，捞不到不存在的行。此时若把键留着，Rabbit 重投会被
                // 我们自己占的坑挡掉 → 这条推送永久静默丢失。故落库失败必须把坑还回去。
                redisTemplate.delete(dedupRedisKey);
                throw e;
            }
            if (firstTaskId == null) {
                firstTaskId = task.getTaskId();
            }
            // 注意：此处**不**释放去重键。任务已落库，投递失败自有重试调度器按 PENDING 捞起；
            // 释放了反而会让 Rabbit 重投再插一条任务 → 同一条消息推两次。
            dispatchAsync(task);
        }
        return firstTaskId == null ? PushSendResult.skipped("duplicated or invalid receivers") : PushSendResult.accepted(firstTaskId);
    }

    @Override
    public PushSendResult enqueueDirect(String receiverId, String title, String body, PushCategory category) {
        if (!StringUtils.hasText(receiverId)) {
            return PushSendResult.skipped("empty receiver");
        }
        OfflinePushCommand command = new OfflinePushCommand();
        command.setReceiverIds(List.of(receiverId));
        command.setTitle(title);
        command.setBody(body);
        command.setCategory(category == null ? PushCategory.MESSAGE : category);
        // 通知类推送无会话上下文，去重键退化为随机（见 buildDedupKey），逐条独立受理。
        return enqueueOffline(command);
    }

    @Override
    public IPage<PushTaskVo> pageTasks(PushTaskPageQuery query) {
        PushTaskPageQuery pageQuery = query == null ? new PushTaskPageQuery() : query;
        Page<PushTaskPo> page = pushTaskMapper.selectPage(Page.of(pageQuery.getCurrent(), pageQuery.getSize()),
                new LambdaQueryWrapper<PushTaskPo>()
                        .eq(PushTaskPo::getDeleted, false)
                        .eq(StringUtils.hasText(pageQuery.getReceiverId()), PushTaskPo::getReceiverId, pageQuery.getReceiverId())
                        .eq(StringUtils.hasText(pageQuery.getMessageId()), PushTaskPo::getMessageId, pageQuery.getMessageId())
                        .eq(StringUtils.hasText(pageQuery.getStatus()), PushTaskPo::getStatus, pageQuery.getStatus())
                        .eq(StringUtils.hasText(pageQuery.getCategory()), PushTaskPo::getCategory, pageQuery.getCategory())
                        .orderByDesc(PushTaskPo::getCreateTime));
        return page.convert(pushApiConverter::toVo);
    }

    @Override
    public void dispatchAsync(PushTaskPo task) {
        pushDispatchExecutor.execute(() -> dispatch(task));
    }

    @Override
    public int dispatchDueRetries() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleDispatchingTime = now.minusSeconds(Math.max(30, pushProperties.getDispatchLeaseSeconds()));
        List<PushTaskPo> tasks = pushTaskMapper.selectList(new LambdaQueryWrapper<PushTaskPo>()
                .eq(PushTaskPo::getDeleted, false)
                .lt(PushTaskPo::getAttemptCount, Math.max(1, pushProperties.getMaxAttempts()))
                .and(w -> w
                        .eq(PushTaskPo::getStatus, PushTaskStatus.PENDING.name())
                        .and(x -> x.le(PushTaskPo::getNextRetryTime, now).or().isNull(PushTaskPo::getNextRetryTime))
                        .or()
                        .eq(PushTaskPo::getStatus, PushTaskStatus.DISPATCHING.name())
                        .le(PushTaskPo::getUpdateTime, staleDispatchingTime))
                .orderByAsc(PushTaskPo::getNextRetryTime)
                .last("limit " + Math.max(1, pushProperties.getRetryScanLimit())));
        for (PushTaskPo task : tasks) {
            dispatchAsync(task);
        }
        return tasks.size();
    }

    private void dispatch(PushTaskPo task) {
        PushTaskPo current = pushTaskMapper.selectOne(new LambdaQueryWrapper<PushTaskPo>()
                .eq(PushTaskPo::getTaskId, task.getTaskId())
                .eq(PushTaskPo::getDeleted, false)
                .last("limit 1"));
        if (current == null) {
            return;
        }
        if (!claimForDispatch(current)) {
            return;
        }
        current.setStatus(PushTaskStatus.DISPATCHING.name());
        current.setAttemptCount((current.getAttemptCount() == null ? 0 : current.getAttemptCount()) + 1);
        current.setUpdateTime(LocalDateTime.now());

        // 认领之后的任何异常都必须自己收口：claimForDispatch 已把 attemptCount 推进了，
        // 一旦次数耗尽，重试扫描的 `attemptCount < maxAttempts` 就再也捞不到这条任务
        // —— 它会**永远停在 DISPATCHING**，既不是成功也不是失败，无人问津。
        try {
            deliver(current);
        } catch (Exception e) {
            log.error("推送任务投递异常: taskId={}", current.getTaskId(), e);
            failOrRetry(current, "dispatch error: " + e.getMessage());
        }
    }

    /**
     * 真正的投递：按设备扇出、记录尝试、据结果收敛任务状态。
     * 异常一律交由 {@link #dispatch} 收口，不在这里吞。
     */
    private void deliver(PushTaskPo current) {
        List<PushDevicePo> devices = pushDeviceService.listEnabledByUser(current.getReceiverId());
        if (devices.isEmpty()) {
            finishTask(current, PushTaskStatus.SKIPPED, "no enabled device");
            return;
        }
        Set<Long> sentDeviceIds = alreadySentDeviceIds(current.getTaskId());
        devices = devices.stream()
                .filter(device -> device.getId() == null || !sentDeviceIds.contains(device.getId()))
                .toList();
        if (devices.isEmpty()) {
            finishTask(current, PushTaskStatus.SENT, null);
            return;
        }

        int sent = 0;
        int failed = 0;
        int skipped = 0;
        for (PushDevicePo device : devices) {
            PushDeliveryDecision decision = pushDeliveryPolicyService.evaluate(device, current);
            DevicePushResult delivery = decision.allowed()
                    ? sendOne(device, current)
                    : new DevicePushResult(ProviderPushResult.skipped(decision.reason()), 0);
            ProviderPushResult result = delivery.result();
            recordAttempt(device, current, result, delivery.costMs());
            if (result.status() == PushResultStatus.SENT) {
                sent++;
            } else if (result.status() == PushResultStatus.SKIPPED) {
                skipped++;
            } else if (result.status() == PushResultStatus.FAILED) {
                failed++;
            } else if (result.status() == PushResultStatus.INVALID_TOKEN) {
                failed++;
                pushDeviceService.invalidate(device.getId(), result.errorCode());
            }
        }
        if (failed == 0 && sent + skipped == devices.size()) {
            PushTaskStatus doneStatus = sent > 0 || !sentDeviceIds.isEmpty() ? PushTaskStatus.SENT : PushTaskStatus.SKIPPED;
            finishTask(current, doneStatus, doneStatus == PushTaskStatus.SKIPPED ? "all devices skipped" : null);
        } else if (failed > 0) {
            // 部分设备已成功就不能再整体重投（会把成功的那些再推一遍）：设备级幂等只挡"本任务已发过的设备"，
            // 挡不住"重投时又把成功设备算作待发"——故有成功就收敛为 PARTIAL_SENT 终态。
            if (sent > 0 || !sentDeviceIds.isEmpty()) {
                finishTask(current, PushTaskStatus.PARTIAL_SENT, "some devices failed");
            } else {
                failOrRetry(current, "all providers failed");
            }
        } else {
            finishTask(current, PushTaskStatus.SKIPPED, "all providers skipped");
        }
    }

    /**
     * 还有次数就退回 PENDING 等下一轮，次数耗尽则落到 FAILED 终态。
     *
     * <p>耗尽时**必须**写终态：重试扫描的条件是 {@code attemptCount < maxAttempts}，
     * 耗尽的任务不会再被捞起，不收口就永远停在 DISPATCHING。</p>
     */
    private void failOrRetry(PushTaskPo current, String reason) {
        int attempt = current.getAttemptCount() == null ? 0 : current.getAttemptCount();
        if (attempt >= Math.max(1, pushProperties.getMaxAttempts())) {
            finishTask(current, PushTaskStatus.FAILED, reason);
            return;
        }
        current.setStatus(PushTaskStatus.PENDING.name());
        current.setNextRetryTime(LocalDateTime.now().plusSeconds(retryDelaySeconds(attempt)));
        current.setUpdateTime(LocalDateTime.now());
        current.setFailReason(reason);
        pushTaskMapper.updateById(current);
    }

    private boolean claimForDispatch(PushTaskPo task) {
        int currentAttempt = task.getAttemptCount() == null ? 0 : task.getAttemptCount();
        LocalDateTime staleDispatchingTime = LocalDateTime.now().minusSeconds(Math.max(30, pushProperties.getDispatchLeaseSeconds()));
        int updated = pushTaskMapper.update(null, new LambdaUpdateWrapper<PushTaskPo>()
                .set(PushTaskPo::getStatus, PushTaskStatus.DISPATCHING.name())
                .set(PushTaskPo::getAttemptCount, currentAttempt + 1)
                .set(PushTaskPo::getUpdateTime, LocalDateTime.now())
                .eq(PushTaskPo::getId, task.getId())
                .eq(PushTaskPo::getDeleted, false)
                .eq(PushTaskPo::getAttemptCount, currentAttempt)
                .lt(PushTaskPo::getAttemptCount, Math.max(1, pushProperties.getMaxAttempts()))
                .and(w -> w.eq(PushTaskPo::getStatus, PushTaskStatus.PENDING.name())
                        .or(x -> x.eq(PushTaskPo::getStatus, PushTaskStatus.DISPATCHING.name())
                                .le(PushTaskPo::getUpdateTime, staleDispatchingTime))));
        return updated == 1;
    }

    private Set<Long> alreadySentDeviceIds(String taskId) {
        return pushAttemptMapper.selectList(new LambdaQueryWrapper<PushAttemptPo>()
                        .select(PushAttemptPo::getDeviceId)
                        .eq(PushAttemptPo::getTaskId, taskId)
                        .eq(PushAttemptPo::getStatus, PushResultStatus.SENT.name()))
                .stream()
                .map(PushAttemptPo::getDeviceId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
    }

    private DevicePushResult sendOne(PushDevicePo device, PushTaskPo task) {
        PushChannel channel = PushChannel.of(device.getChannel());
        PushProvider provider = channel == null ? null : providers.get(channel);
        if (provider == null) {
            return new DevicePushResult(ProviderPushResult.skipped("no provider for " + device.getChannel()), 0);
        }
        long start = System.currentTimeMillis();
        try {
            ProviderPushResult result = pushProviderGuard.send(provider, device, task);
            return new DevicePushResult(result, System.currentTimeMillis() - start);
        } finally {
            long cost = System.currentTimeMillis() - start;
            if (cost > 3000) {
                log.warn("推送通道耗时过高: taskId={}, channel={}, cost={}ms", task.getTaskId(), device.getChannel(), cost);
            }
        }
    }

    private void recordAttempt(PushDevicePo device, PushTaskPo task, ProviderPushResult result, long costMs) {
        PushAttemptPo attempt = new PushAttemptPo();
        attempt.setTaskId(task.getTaskId());
        attempt.setDeviceId(device.getId());
        attempt.setUserId(device.getUserId());
        attempt.setChannel(device.getChannel());
        attempt.setProviderMessageId(result.providerMessageId());
        attempt.setStatus(result.status().name());
        attempt.setErrorCode(result.errorCode());
        attempt.setErrorMessage(result.errorMessage());
        attempt.setCostMs(Math.max(0, costMs));
        attempt.setCreateTime(LocalDateTime.now());
        pushAttemptMapper.insert(attempt);
    }

    private long retryDelaySeconds(int attemptCount) {
        long base = 15L * Math.max(1, attemptCount);
        return Math.min(300L, base);
    }

    private record DevicePushResult(ProviderPushResult result, long costMs) {
    }

    private void finishTask(PushTaskPo task, PushTaskStatus status, String reason) {
        task.setStatus(status.name());
        task.setFailReason(reason);
        task.setSentTime(status == PushTaskStatus.SENT || status == PushTaskStatus.PARTIAL_SENT ? LocalDateTime.now() : task.getSentTime());
        task.setUpdateTime(LocalDateTime.now());
        pushTaskMapper.updateById(task);
    }

    private PushTaskPo buildTask(OfflinePushCommand command, String receiverId) {
        LocalDateTime now = LocalDateTime.now();
        PushTaskPo task = new PushTaskPo();
        task.setTaskId(UUID.randomUUID().toString().replace("-", ""));
        task.setMessageId(command.getMessageId());
        task.setEnvelopeCode(command.getEnvelopeCode());
        task.setCategory((command.getCategory() == null ? PushCategory.MESSAGE : command.getCategory()).name());
        task.setPriority((command.getPriority() == null ? PushPriority.HIGH : command.getPriority()).name());
        task.setSenderId(command.getSenderId());
        task.setReceiverId(receiverId);
        task.setSessionId(command.getSessionId());
        task.setTitle(StringUtils.hasText(command.getTitle()) ? command.getTitle() : null);
        task.setBody(StringUtils.hasText(command.getBody()) ? command.getBody() : null);
        task.setBadge(command.getBadge());
        task.setSilent(Boolean.TRUE.equals(command.getSilent()));
        task.setCollapseKey(StringUtils.hasText(command.getCollapseKey()) ? command.getCollapseKey() : command.getSessionId());
        task.setTtlSeconds(command.getTtl() == null ? 86400 : Math.toIntExact(Math.max(1, command.getTtl().toSeconds())));
        task.setDataJson(writeJson(command.getData()));
        task.setStatus(PushTaskStatus.PENDING.name());
        task.setAttemptCount(0);
        task.setCreateTime(now);
        task.setUpdateTime(now);
        task.setDeleted(false);
        return task;
    }

    private String buildDedupKey(String messageId, String receiverId) {
        return (StringUtils.hasText(messageId) ? messageId : UUID.randomUUID().toString()) + ":" + receiverId;
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            return null;
        }
    }
}
