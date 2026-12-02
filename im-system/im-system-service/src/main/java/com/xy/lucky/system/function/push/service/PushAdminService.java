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
import com.xy.lucky.rpc.api.push.dto.NotificationRecipient;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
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
    private static final int MAX_IMPORT_TEMPLATES = 2000;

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
                .eq(hasText(query.channel()), "channel", trim(query.channel()))
                .eq(hasText(query.templateCode()), "template_code", trim(query.templateCode()))
                .eq(hasText(query.category()), "category", trim(query.category()))
                .eq(hasText(query.locale()), "locale", trim(query.locale()))
                .eq(query.status() != null, "status", query.status())
                .orderByAsc("channel", "category", "locale", "template_code");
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
        normalizeTemplate(request);
        LocalDateTime now = LocalDateTime.now();
        request.setUpdateTime(now);
        if (request.getId() == null) {
            ImPushTemplatePo existing = findTemplate(request.getTemplateCode(), request.getChannel(), request.getLocale());
            if (existing != null) request.setId(existing.getId());
        }
        if (request.getId() == null) {
            request.setCreateTime(now);
            request.setDeleted(false);
            return templateMapper.insert(request) > 0;
        }
        return templateMapper.updateById(request) > 0;
    }

    /**
     * 批量导入通知模板：按唯一键 (templateCode, channel, locale) upsert，非法行跳过并计入 failed。
     */
    @Transactional(transactionManager = "imTransactionManager")
    public PushAdminVo.TemplateImportResult importTemplates(List<ImPushTemplatePo> items) {
        if (items == null || items.isEmpty()) {
            return new PushAdminVo.TemplateImportResult(0, 0, 0, 0);
        }
        if (items.size() > MAX_IMPORT_TEMPLATES) {
            throw new IllegalArgumentException("单次最多导入 " + MAX_IMPORT_TEMPLATES + " 个模板");
        }
        LocalDateTime now = LocalDateTime.now();
        int inserted = 0;
        int updated = 0;
        int failed = 0;
        for (ImPushTemplatePo item : items) {
            try {
                normalizeTemplate(item);
            } catch (RuntimeException ex) {
                failed++;
                continue;
            }
            ImPushTemplatePo existing = findTemplate(item.getTemplateCode(), item.getChannel(), item.getLocale());
            item.setUpdateTime(now);
            if (existing == null) {
                item.setId(null);
                item.setCreateTime(now);
                item.setDeleted(false);
                templateMapper.insert(item);
                inserted++;
            } else {
                item.setId(existing.getId());
                templateMapper.updateById(item);
                updated++;
            }
        }
        return new PushAdminVo.TemplateImportResult(items.size(), inserted, updated, failed);
    }

    /**
     * 渲染预览：优先用请求内联的 title/body，否则按 code+channel+locale 从库取，做占位符替换。
     */
    public PushAdminVo.TemplateRender previewTemplate(PushAdminRequest.TemplatePreview request) {
        String title = trim(request.titleTemplate());
        String body = trim(request.bodyTemplate());
        String contentType = normalizeContentType(request.contentType());
        if (!hasText(body) && hasText(request.templateCode())) {
            ImPushTemplatePo po = findTemplate(trim(request.templateCode()),
                    normalizeChannel(request.channel()), normalizeLocale(request.locale()));
            if (po == null) throw new IllegalArgumentException("模板不存在");
            if (!hasText(title)) title = po.getTitleTemplate();
            body = po.getBodyTemplate();
            if (!hasText(request.contentType())) contentType = normalizeContentType(po.getContentType());
        }
        return new PushAdminVo.TemplateRender(render(title, request.variables()), render(body, request.variables()), contentType);
    }

    /**
     * 构造测试发送命令（渲染交给 im-push；此处仅拼装 code/channel/收件人/变量）。
     */
    public NotificationSendCommand buildTestSendCommand(PushAdminRequest.TemplateTestSend request) {
        String channel = normalizeChannel(request.channel());
        NotificationChannel notificationChannel = NotificationChannel.of(channel);
        if (notificationChannel == null) throw new IllegalArgumentException("非法渠道: " + request.channel());
        NotificationRecipient recipient = new NotificationRecipient(trim(request.userId()), trim(request.phone()), trim(request.email()));
        if (!hasText(recipient.getUserId()) && !hasText(recipient.getPhone()) && !hasText(recipient.getEmail())) {
            throw new IllegalArgumentException("测试发送需至少一个收件地址（userId/phone/email）");
        }
        NotificationSendCommand command = new NotificationSendCommand();
        command.setTemplateCode(required(trim(request.templateCode()), "模板编码不能为空"));
        command.setChannels(List.of(notificationChannel));
        command.setRecipients(List.of(recipient));
        command.setVariables(request.variables());
        command.setLocale(normalizeLocale(request.locale()));
        command.setIdempotencyKey("admin-test:" + java.util.UUID.randomUUID());
        ImPushTemplatePo po = findTemplate(command.getTemplateCode(), channel, command.getLocale());
        if (po != null && hasText(po.getCategory())) {
            command.setCategory(toCategory(po.getCategory()));
        }
        return command;
    }

    private void normalizeTemplate(ImPushTemplatePo po) {
        po.setTemplateCode(required(trim(po.getTemplateCode()), "模板编码不能为空"));
        po.setChannel(requireChannel(po.getChannel()));
        po.setCategory(required(trim(po.getCategory()), "模板分类不能为空"));
        po.setLocale(required(normalizeLocale(po.getLocale()), "语言区域不能为空"));
        po.setContentType(normalizeContentType(po.getContentType()));
        po.setBodyTemplate(required(trim(po.getBodyTemplate()), "正文模板不能为空"));
        String title = trim(po.getTitleTemplate());
        if ("EMAIL".equals(po.getChannel()) && !hasText(title)) {
            throw new IllegalArgumentException("邮件模板必须填写标题(主题)");
        }
        po.setTitleTemplate(title == null ? "" : title);
        po.setVariables(trim(po.getVariables()));
        if (po.getPreviewSensitive() == null) po.setPreviewSensitive(false);
        if (po.getStatus() == null) po.setStatus((short) 1);
    }

    private ImPushTemplatePo findTemplate(String code, String channel, String locale) {
        return templateMapper.selectOne(new QueryWrapper<ImPushTemplatePo>()
                .eq("deleted", false)
                .eq("template_code", code)
                .eq("channel", channel)
                .eq("locale", locale)
                .last("LIMIT 1"));
    }

    private static String requireChannel(String value) {
        String channel = normalizeChannel(value);
        if (NotificationChannel.of(channel) == null) {
            throw new IllegalArgumentException("非法渠道，仅支持 PUSH/SMS/EMAIL/INBOX: " + value);
        }
        return channel;
    }

    private static String normalizeChannel(String value) {
        return hasText(value) ? value.trim().toUpperCase() : "PUSH";
    }

    private static String normalizeContentType(String value) {
        if (!hasText(value)) return "TEXT";
        String upper = value.trim().toUpperCase();
        if (!"TEXT".equals(upper) && !"HTML".equals(upper)) {
            throw new IllegalArgumentException("正文类型仅支持 TEXT/HTML: " + value);
        }
        return upper;
    }

    private static String normalizeLocale(String value) {
        return hasText(value) ? value.trim() : value;
    }

    private static PushCategory toCategory(String value) {
        try {
            return PushCategory.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /**
     * 占位符替换：支持 {key} / ${key} / {{key}} 三种写法；未提供的变量原样保留。
     */
    static String render(String template, java.util.Map<String, String> variables) {
        if (!hasText(template) || variables == null || variables.isEmpty()) {
            return template;
        }
        String result = template;
        for (java.util.Map.Entry<String, String> entry : variables.entrySet()) {
            if (entry.getKey() == null) continue;
            String value = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace("{{" + entry.getKey() + "}}", value)
                    .replace("${" + entry.getKey() + "}", value)
                    .replace("{" + entry.getKey() + "}", value);
        }
        return result;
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
