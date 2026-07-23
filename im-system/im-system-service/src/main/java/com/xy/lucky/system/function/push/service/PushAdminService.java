package com.xy.lucky.system.function.push.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.push.domain.ImPushAttemptPo;
import com.xy.lucky.system.function.push.domain.ImPushDevicePo;
import com.xy.lucky.system.function.push.domain.ImPushPreferencePo;
import com.xy.lucky.system.function.push.domain.ImPushTaskPo;
import com.xy.lucky.system.function.push.domain.ImPushTemplatePo;
import com.xy.lucky.system.function.push.config.PushAdminProperties;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import com.xy.lucky.system.function.push.dto.PushQuery;
import com.xy.lucky.system.function.push.mapper.ImPushAttemptMapper;
import com.xy.lucky.system.function.push.mapper.ImPushDeviceMapper;
import com.xy.lucky.system.function.push.mapper.ImPushPreferenceMapper;
import com.xy.lucky.system.function.push.mapper.ImPushTaskMapper;
import com.xy.lucky.system.function.push.mapper.ImPushTemplateMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PushAdminService {
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_CANCELED = "CANCELED";
    private static final String ATTEMPT_SENT = "SENT";

    private final ImPushDeviceMapper deviceMapper;
    private final ImPushTaskMapper taskMapper;
    private final ImPushAttemptMapper attemptMapper;
    private final ImPushTemplateMapper templateMapper;
    private final ImPushPreferenceMapper preferenceMapper;
    private final PushAdminProperties pushProperties;

    public PushAdminVo.Overview overview() {
        LocalDateTime today = LocalDate.now().atStartOfDay();
        return new PushAdminVo.Overview(
                countDevices(new QueryWrapper<ImPushDevicePo>().eq("deleted", false)),
                countDevices(new QueryWrapper<ImPushDevicePo>().eq("deleted", false).eq("status", 1)),
                countDevices(new QueryWrapper<ImPushDevicePo>().eq("deleted", false).eq("status", -1)),
                countTasks(new QueryWrapper<ImPushTaskPo>().eq("deleted", false)),
                countTasks(new QueryWrapper<ImPushTaskPo>().eq("deleted", false).eq("status", STATUS_PENDING)),
                countTasks(new QueryWrapper<ImPushTaskPo>().eq("deleted", false).eq("status", STATUS_FAILED)),
                countTasks(new QueryWrapper<ImPushTaskPo>().eq("deleted", false).ge("create_time", today)),
                countAttempts(new QueryWrapper<ImPushAttemptPo>().eq("status", ATTEMPT_SENT).ge("create_time", today)),
                countAttempts(new QueryWrapper<ImPushAttemptPo>().in("status", STATUS_FAILED, "INVALID_TOKEN").ge("create_time", today)),
                countTemplates(new QueryWrapper<ImPushTemplatePo>().eq("deleted", false)),
                countPreferences(new QueryWrapper<ImPushPreferencePo>().eq("deleted", false))
        );
    }

    public List<PushAdminVo.Provider> listProviders() {
        return List.of(
                provider("APNS", pushProperties.getApns(), configuredApns(pushProperties.getApns(), false), topicOf("APNS", pushProperties.getApns())),
                provider("APNS_VOIP", pushProperties.getApnsVoip(), configuredApns(pushProperties.getApnsVoip(), true), topicOf("APNS_VOIP", pushProperties.getApnsVoip())),
                provider("FCM", pushProperties.getFcm(), configuredFcm(pushProperties.getFcm()), topicOf("FCM", pushProperties.getFcm())),
                provider("HUAWEI", pushProperties.getHuawei(), configuredHuawei(pushProperties.getHuawei()), topicOf("HUAWEI", pushProperties.getHuawei())),
                provider("XIAOMI", pushProperties.getXiaomi(), hasText(pushProperties.getXiaomi().getAppSecret()), topicOf("XIAOMI", pushProperties.getXiaomi())),
                provider("OPPO", pushProperties.getOppo(), configuredEndpoint(pushProperties.getOppo()), topicOf("OPPO", pushProperties.getOppo())),
                provider("VIVO", pushProperties.getVivo(), configuredEndpoint(pushProperties.getVivo()), topicOf("VIVO", pushProperties.getVivo())),
                provider("HONOR", pushProperties.getHonor(), configuredEndpoint(pushProperties.getHonor()), topicOf("HONOR", pushProperties.getHonor())),
                provider("MEIZU", pushProperties.getMeizu(), configuredEndpoint(pushProperties.getMeizu()), topicOf("MEIZU", pushProperties.getMeizu())),
                provider("WEB_PUSH", pushProperties.getWebPush(), configuredEndpoint(pushProperties.getWebPush()), topicOf("WEB_PUSH", pushProperties.getWebPush()))
        );
    }

    public Page<ImPushDevicePo> pageDevices(PushQuery query) {
        QueryWrapper<ImPushDevicePo> wrapper = new QueryWrapper<ImPushDevicePo>()
                .eq("deleted", false)
                .eq(hasText(query.userId()), "user_id", trim(query.userId()))
                .eq(hasText(query.appCode()), "app_code", trim(query.appCode()))
                .eq(hasText(query.deviceId()), "device_id", trim(query.deviceId()))
                .eq(hasText(query.platform()), "platform", trim(query.platform()))
                .eq(hasText(query.channel()), "channel", trim(query.channel()))
                .eq(query.status() != null, "status", query.status())
                .eq(query.notificationEnabled() != null, "notification_enabled", query.notificationEnabled())
                .orderByDesc("last_active_time", "update_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "user_id", "device_id", "token_hash", "package_name", "device_name", "device_model");
        return AdminPageSupport.page(deviceMapper, wrapper, query);
    }

    public Page<ImPushTaskPo> pageTasks(PushQuery query) {
        QueryWrapper<ImPushTaskPo> wrapper = new QueryWrapper<ImPushTaskPo>()
                .eq("deleted", false)
                .eq(hasText(query.taskId()), "task_id", trim(query.taskId()))
                .eq(hasText(query.messageId()), "message_id", trim(query.messageId()))
                .eq(hasText(query.category()), "category", trim(query.category()))
                .eq(hasText(query.priority()), "priority", trim(query.priority()))
                .eq(hasText(query.senderId()), "sender_id", trim(query.senderId()))
                .eq(hasText(query.receiverId()), "receiver_id", trim(query.receiverId()))
                .eq(hasText(query.sessionId()), "session_id", trim(query.sessionId()))
                .eq(hasText(query.taskStatus()), "status", trim(query.taskStatus()))
                .orderByDesc("create_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "task_id", "message_id", "receiver_id", "session_id", "title", "body", "fail_reason");
        return AdminPageSupport.page(taskMapper, wrapper, query);
    }

    public Page<ImPushAttemptPo> pageAttempts(PushQuery query) {
        QueryWrapper<ImPushAttemptPo> wrapper = new QueryWrapper<ImPushAttemptPo>()
                .eq(hasText(query.taskId()), "task_id", trim(query.taskId()))
                .eq(hasText(query.userId()), "user_id", trim(query.userId()))
                .eq(hasText(query.channel()), "channel", trim(query.channel()))
                .eq(hasText(query.taskStatus()), "status", trim(query.taskStatus()))
                .orderByDesc("create_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "task_id", "user_id", "provider_message_id", "error_code", "error_message");
        return AdminPageSupport.page(attemptMapper, wrapper, query);
    }

    public Page<ImPushTemplatePo> pageTemplates(PushQuery query) {
        QueryWrapper<ImPushTemplatePo> wrapper = new QueryWrapper<ImPushTemplatePo>()
                .eq("deleted", false)
                .eq(hasText(query.category()), "category", trim(query.category()))
                .eq(hasText(query.locale()), "locale", trim(query.locale()))
                .eq(query.status() != null, "status", query.status())
                .orderByAsc("category", "locale", "template_code");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "template_code", "title_template", "body_template");
        return AdminPageSupport.page(templateMapper, wrapper, query);
    }

    public Page<ImPushPreferencePo> pagePreferences(PushQuery query) {
        QueryWrapper<ImPushPreferencePo> wrapper = new QueryWrapper<ImPushPreferencePo>()
                .eq("deleted", false)
                .eq(hasText(query.userId()), "user_id", trim(query.userId()))
                .eq(hasText(query.appCode()), "app_code", trim(query.appCode()))
                .eq(query.enabled() != null, "enabled", query.enabled())
                .orderByDesc("update_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "user_id", "app_code", "timezone", "muted_session_ids");
        return AdminPageSupport.page(preferenceMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean changeDeviceStatus(PushAdminRequest.DeviceStatus request) {
        ImPushDevicePo po = requireDevice(request.id());
        LocalDateTime now = LocalDateTime.now();
        po.setStatus(request.status());
        po.setNotificationEnabled(request.status() != null && request.status() == 1);
        po.setUpdateTime(now);
        if (request.status() != null && request.status() == -1) {
            po.setInvalidTime(now);
            po.setInvalidReason(defaultReason(request.reason(), "管理员标记失效"));
        } else if (request.status() != null && request.status() == 1) {
            po.setInvalidTime(null);
            po.setInvalidReason(null);
        } else if (hasText(request.reason())) {
            po.setInvalidReason(trim(request.reason()));
        }
        return deviceMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean invalidateDevice(PushAdminRequest.DeviceInvalidate request) {
        return changeDeviceStatus(new PushAdminRequest.DeviceStatus(request.id(), (short) -1, request.reason()));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteDevice(Long id) {
        ImPushDevicePo po = requireDevice(id);
        po.setDeleted(true);
        po.setNotificationEnabled(false);
        po.setStatus((short) -1);
        po.setInvalidTime(LocalDateTime.now());
        po.setInvalidReason("管理员删除");
        po.setUpdateTime(LocalDateTime.now());
        return deviceMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteDevices(List<Long> ids) {
        List<ImPushDevicePo> records = deviceMapper.selectBatchIds(ids).stream()
                .filter(po -> !Boolean.TRUE.equals(po.getDeleted()))
                .toList();
        LocalDateTime now = LocalDateTime.now();
        records.forEach(po -> {
            po.setDeleted(true);
            po.setNotificationEnabled(false);
            po.setStatus((short) -1);
            po.setInvalidTime(now);
            po.setInvalidReason("管理员批量删除");
            po.setUpdateTime(now);
            deviceMapper.updateById(po);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean retryTask(PushAdminRequest.TaskAction request) {
        ImPushTaskPo po = requireTask(request.id());
        po.setStatus(STATUS_PENDING);
        po.setNextRetryTime(LocalDateTime.now());
        po.setFailReason(hasText(request.reason()) ? trim(request.reason()) : null);
        po.setUpdateTime(LocalDateTime.now());
        return taskMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean cancelTask(PushAdminRequest.TaskAction request) {
        ImPushTaskPo po = requireTask(request.id());
        po.setStatus(STATUS_CANCELED);
        po.setNextRetryTime(null);
        po.setFailReason(defaultReason(request.reason(), "管理员取消"));
        po.setUpdateTime(LocalDateTime.now());
        return taskMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTask(Long id) {
        ImPushTaskPo po = requireTask(id);
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return taskMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTasks(List<Long> ids) {
        List<ImPushTaskPo> records = taskMapper.selectBatchIds(ids).stream()
                .filter(po -> !Boolean.TRUE.equals(po.getDeleted()))
                .toList();
        LocalDateTime now = LocalDateTime.now();
        records.forEach(po -> {
            po.setDeleted(true);
            po.setUpdateTime(now);
            taskMapper.updateById(po);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteAttempts(List<Long> ids) {
        return attemptMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveTemplate(ImPushTemplatePo request) {
        LocalDateTime now = LocalDateTime.now();
        request.setTemplateCode(required(trim(request.getTemplateCode()), "模板编码不能为空"));
        request.setCategory(required(trim(request.getCategory()), "模板分类不能为空"));
        request.setLocale(required(trim(request.getLocale()), "语言区域不能为空"));
        request.setTitleTemplate(required(trim(request.getTitleTemplate()), "标题模板不能为空"));
        request.setBodyTemplate(required(trim(request.getBodyTemplate()), "正文模板不能为空"));
        if (request.getPreviewSensitive() == null) request.setPreviewSensitive(false);
        if (request.getStatus() == null) request.setStatus((short) 1);
        request.setUpdateTime(now);
        if (request.getId() == null) {
            ImPushTemplatePo existing = templateMapper.selectOne(new QueryWrapper<ImPushTemplatePo>()
                    .eq("deleted", false)
                    .eq("template_code", request.getTemplateCode())
                    .eq("locale", request.getLocale())
                    .last("LIMIT 1"));
            if (existing != null) request.setId(existing.getId());
        }
        if (request.getId() == null) {
            request.setCreateTime(now);
            request.setDeleted(false);
            return templateMapper.insert(request) > 0;
        }
        return templateMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean changeTemplateStatus(PushAdminRequest.TemplateStatus request) {
        ImPushTemplatePo po = requireTemplate(request.id());
        po.setStatus(request.status());
        po.setUpdateTime(LocalDateTime.now());
        return templateMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTemplate(Long id) {
        ImPushTemplatePo po = requireTemplate(id);
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return templateMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTemplates(List<Long> ids) {
        List<ImPushTemplatePo> records = templateMapper.selectBatchIds(ids).stream()
                .filter(po -> !Boolean.TRUE.equals(po.getDeleted()))
                .toList();
        LocalDateTime now = LocalDateTime.now();
        records.forEach(po -> {
            po.setDeleted(true);
            po.setUpdateTime(now);
            templateMapper.updateById(po);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean savePreference(ImPushPreferencePo request) {
        LocalDateTime now = LocalDateTime.now();
        request.setUserId(required(trim(request.getUserId()), "用户ID不能为空"));
        request.setAppCode(hasText(request.getAppCode()) ? trim(request.getAppCode()) : "default");
        if (request.getEnabled() == null) request.setEnabled(true);
        if (request.getShowPreview() == null) request.setShowPreview(false);
        request.setQuietStart(trim(request.getQuietStart()));
        request.setQuietEnd(trim(request.getQuietEnd()));
        request.setTimezone(trim(request.getTimezone()));
        request.setMutedSessionIds(trim(request.getMutedSessionIds()));
        request.setUpdateTime(now);
        if (request.getId() == null) {
            ImPushPreferencePo existing = preferenceMapper.selectOne(new QueryWrapper<ImPushPreferencePo>()
                    .eq("deleted", false)
                    .eq("user_id", request.getUserId())
                    .eq("app_code", request.getAppCode())
                    .last("LIMIT 1"));
            if (existing != null) request.setId(existing.getId());
        }
        if (request.getId() == null) {
            request.setCreateTime(now);
            request.setDeleted(false);
            return preferenceMapper.insert(request) > 0;
        }
        return preferenceMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePreference(Long id) {
        ImPushPreferencePo po = requirePreference(id);
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return preferenceMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePreferences(List<Long> ids) {
        List<ImPushPreferencePo> records = preferenceMapper.selectBatchIds(ids).stream()
                .filter(po -> !Boolean.TRUE.equals(po.getDeleted()))
                .toList();
        LocalDateTime now = LocalDateTime.now();
        records.forEach(po -> {
            po.setDeleted(true);
            po.setUpdateTime(now);
            preferenceMapper.updateById(po);
        });
        return !records.isEmpty();
    }

    private ImPushDevicePo requireDevice(Long id) {
        ImPushDevicePo po = deviceMapper.selectById(id);
        if (po == null || Boolean.TRUE.equals(po.getDeleted())) throw new IllegalArgumentException("推送设备不存在");
        return po;
    }

    private ImPushTaskPo requireTask(Long id) {
        ImPushTaskPo po = taskMapper.selectById(id);
        if (po == null || Boolean.TRUE.equals(po.getDeleted())) throw new IllegalArgumentException("推送任务不存在");
        return po;
    }

    private ImPushTemplatePo requireTemplate(Long id) {
        ImPushTemplatePo po = templateMapper.selectById(id);
        if (po == null || Boolean.TRUE.equals(po.getDeleted())) throw new IllegalArgumentException("推送模板不存在");
        return po;
    }

    private ImPushPreferencePo requirePreference(Long id) {
        ImPushPreferencePo po = preferenceMapper.selectById(id);
        if (po == null || Boolean.TRUE.equals(po.getDeleted())) throw new IllegalArgumentException("推送偏好不存在");
        return po;
    }

    private long countDevices(QueryWrapper<ImPushDevicePo> wrapper) {
        return deviceMapper.selectCount(wrapper);
    }

    private long countTasks(QueryWrapper<ImPushTaskPo> wrapper) {
        return taskMapper.selectCount(wrapper);
    }

    private long countAttempts(QueryWrapper<ImPushAttemptPo> wrapper) {
        return attemptMapper.selectCount(wrapper);
    }

    private long countTemplates(QueryWrapper<ImPushTemplatePo> wrapper) {
        return templateMapper.selectCount(wrapper);
    }

    private long countPreferences(QueryWrapper<ImPushPreferencePo> wrapper) {
        return preferenceMapper.selectCount(wrapper);
    }

    private static boolean hasText(String value) {
        return StringUtils.hasText(value);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String defaultReason(String value, String fallback) {
        return hasText(value) ? trim(value) : fallback;
    }

    private static String required(String value, String message) {
        if (!hasText(value)) throw new IllegalArgumentException(message);
        return value;
    }

    private PushAdminVo.Provider provider(String channel, PushAdminProperties.Provider properties, boolean configured, String topic) {
        return new PushAdminVo.Provider(
                channel,
                pushProperties.isEnabled(),
                properties.isEnabled(),
                configured,
                properties.isDryRun(),
                properties.isProduction(),
                hasText(properties.getEndpoint()),
                hasText(properties.getAppId()),
                hasText(properties.getAppKey()),
                hasSecret(properties),
                hasText(properties.getProjectId()),
                topic,
                properties.getPackageName(),
                properties.getRegion(),
                properties.getClickAction(),
                properties.getConnectTimeoutMs(),
                properties.getReadTimeoutMs()
        );
    }

    private static boolean configuredApns(PushAdminProperties.Provider properties, boolean voip) {
        String topic = topicOf(voip ? "APNS_VOIP" : "APNS", properties);
        return hasText(properties.getTeamId())
                && hasText(properties.getKeyId())
                && hasText(topic)
                && (hasText(properties.getAuthKeyPath()) || hasText(properties.getAuthKeyContent()));
    }

    private static boolean configuredFcm(PushAdminProperties.Provider properties) {
        return hasText(properties.getCredentialsJson())
                || hasText(properties.getCredentialsPath())
                || hasText(System.getenv("GOOGLE_APPLICATION_CREDENTIALS"));
    }

    private static boolean configuredHuawei(PushAdminProperties.Provider properties) {
        return hasText(properties.getAppId())
                && hasText(properties.getAppSecret())
                && hasText(properties.getEndpoint())
                && hasText(properties.getAuthTokenEndpoint());
    }

    private static boolean configuredEndpoint(PushAdminProperties.Provider properties) {
        return hasText(properties.getEndpoint());
    }

    private static boolean hasSecret(PushAdminProperties.Provider properties) {
        return hasText(properties.getAppSecret())
                || hasText(properties.getAuthKeyPath())
                || hasText(properties.getAuthKeyContent())
                || hasText(properties.getCredentialsPath())
                || hasText(properties.getCredentialsJson())
                || hasText(properties.getAuthorization());
    }

    private static String topicOf(String channel, PushAdminProperties.Provider properties) {
        if (hasText(properties.getTopic())) {
            return trim(properties.getTopic());
        }
        if ("APNS_VOIP".equals(channel) && hasText(properties.getBundleId())) {
            String bundleId = trim(properties.getBundleId());
            return bundleId.endsWith(".voip") ? bundleId : bundleId + ".voip";
        }
        return trim(properties.getBundleId());
    }
}
