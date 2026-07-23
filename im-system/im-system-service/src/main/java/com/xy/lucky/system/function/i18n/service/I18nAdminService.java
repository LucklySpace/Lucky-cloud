package com.xy.lucky.system.function.i18n.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.i18n.domain.ImI18nBundlePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nLanguagePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nMessagePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nNamespacePo;
import com.xy.lucky.system.function.i18n.dto.I18nAdminRequest;
import com.xy.lucky.system.function.i18n.dto.I18nAdminVo;
import com.xy.lucky.system.function.i18n.dto.I18nQuery;
import com.xy.lucky.system.function.i18n.mapper.ImI18nBundleMapper;
import com.xy.lucky.system.function.i18n.mapper.ImI18nLanguageMapper;
import com.xy.lucky.system.function.i18n.mapper.ImI18nMessageMapper;
import com.xy.lucky.system.function.i18n.mapper.ImI18nNamespaceMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class I18nAdminService {
    private static final short STATUS_ENABLED = 1;
    private static final short STATUS_DISABLED = 0;
    private static final short REVIEW_APPROVED = 1;
    private static final short BUNDLE_PUBLISHED = 1;

    private final ImI18nLanguageMapper languageMapper;
    private final ImI18nNamespaceMapper namespaceMapper;
    private final ImI18nMessageMapper messageMapper;
    private final ImI18nBundleMapper bundleMapper;
    private final ObjectMapper objectMapper;

    public Page<ImI18nLanguagePo> pageLanguages(I18nQuery.Language query) {
        QueryWrapper<ImI18nLanguagePo> wrapper = new QueryWrapper<ImI18nLanguagePo>()
                .eq("deleted", false)
                .eq(query.status() != null, "status", query.status())
                .orderByAsc("sort_order")
                .orderByAsc("locale_code");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "locale_code", "language_name", "native_name", "region_code");
        return AdminPageSupport.page(languageMapper, wrapper, query);
    }

    public List<LookupOption> languageOptions(String keyword) {
        QueryWrapper<ImI18nLanguagePo> wrapper = new QueryWrapper<ImI18nLanguagePo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .orderByAsc("sort_order")
                .orderByAsc("locale_code");
        AdminPageSupport.likeKeyword(wrapper, keyword, "locale_code", "language_name", "native_name");
        return languageMapper.selectList(wrapper).stream()
                .limit(80)
                .map(item -> new LookupOption(item.getLocaleCode(), item.getNativeName() + " / " + item.getLocaleCode()))
                .toList();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveLanguage(ImI18nLanguagePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setLocaleCode(normalizeLocale(po.getLocaleCode()));
        po.setDirection(StringUtils.hasText(po.getDirection()) ? po.getDirection().toLowerCase(Locale.ROOT) : "ltr");
        po.setFallbackLocale(normalizeLocale(po.getFallbackLocale()));
        if (po.getStatus() == null) {
            po.setStatus(STATUS_ENABLED);
        }
        if (po.getSortOrder() == null) {
            po.setSortOrder(100);
        }
        if (Boolean.TRUE.equals(po.getDefaultLocale())) {
            clearDefaultLanguage(po.getId());
        }
        po.setUpdateTime(now);
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return languageMapper.insert(po) > 0;
        }
        return languageMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateLanguageStatus(I18nAdminRequest.Status request) {
        ImI18nLanguagePo po = languageMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("语言不存在");
        }
        po.setStatus(request.status());
        po.setUpdateTime(LocalDateTime.now());
        return languageMapper.updateById(po) > 0;
    }

    public Page<ImI18nNamespacePo> pageNamespaces(I18nQuery.Namespace query) {
        QueryWrapper<ImI18nNamespacePo> wrapper = new QueryWrapper<ImI18nNamespacePo>()
                .eq("deleted", false)
                .eq(query.status() != null, "status", query.status())
                .eq(StringUtils.hasText(query.appCode()), "app_code", query.appCode())
                .orderByAsc("sort_order")
                .orderByAsc("namespace_code");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "namespace_code", "namespace_name", "app_code", "description");
        return AdminPageSupport.page(namespaceMapper, wrapper, query);
    }

    public List<LookupOption> namespaceOptions(String keyword) {
        QueryWrapper<ImI18nNamespacePo> wrapper = new QueryWrapper<ImI18nNamespacePo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .orderByAsc("sort_order")
                .orderByAsc("namespace_code");
        AdminPageSupport.likeKeyword(wrapper, keyword, "namespace_code", "namespace_name", "app_code");
        return namespaceMapper.selectList(wrapper).stream()
                .limit(80)
                .map(item -> new LookupOption(item.getId(), item.getNamespaceName() + " / " + item.getNamespaceCode()))
                .toList();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveNamespace(ImI18nNamespacePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setNamespaceCode(normalizeKey(po.getNamespaceCode()));
        if (po.getStatus() == null) {
            po.setStatus(STATUS_ENABLED);
        }
        if (po.getSortOrder() == null) {
            po.setSortOrder(100);
        }
        po.setUpdateTime(now);
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return namespaceMapper.insert(po) > 0;
        }
        return namespaceMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateNamespaceStatus(I18nAdminRequest.Status request) {
        ImI18nNamespacePo po = namespaceMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("命名空间不存在");
        }
        po.setStatus(request.status());
        po.setUpdateTime(LocalDateTime.now());
        return namespaceMapper.updateById(po) > 0;
    }

    public Page<ImI18nMessagePo> pageMessages(I18nQuery.Message query) {
        QueryWrapper<ImI18nMessagePo> wrapper = new QueryWrapper<ImI18nMessagePo>()
                .eq("deleted", false)
                .eq(query.namespaceId() != null, "namespace_id", query.namespaceId())
                .eq(StringUtils.hasText(query.localeCode()), "locale_code", normalizeLocale(query.localeCode()))
                .eq(query.translateStatus() != null, "translate_status", query.translateStatus())
                .eq(query.reviewStatus() != null, "review_status", query.reviewStatus())
                .orderByAsc("message_key");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "message_key", "message_value", "source_value", "remark");
        return AdminPageSupport.page(messageMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveMessage(ImI18nMessagePo po) {
        validateNamespace(po.getNamespaceId());
        validateLanguage(po.getLocaleCode());
        LocalDateTime now = LocalDateTime.now();
        po.setMessageKey(normalizeMessageKey(po.getMessageKey()));
        po.setLocaleCode(normalizeLocale(po.getLocaleCode()));
        if (!StringUtils.hasText(po.getValueType())) {
            po.setValueType("text");
        }
        if (po.getTranslateStatus() == null) {
            po.setTranslateStatus((short) 1);
        }
        if (po.getReviewStatus() == null) {
            po.setReviewStatus((short) 0);
        }
        po.setVersionHash(hash(po.getMessageValue()));
        po.setUpdateTime(now);
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return messageMapper.insert(po) > 0;
        }
        return messageMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public int bulkUpsertMessages(I18nAdminRequest.BulkUpsertMessages request) {
        validateNamespace(request.namespaceId());
        validateLanguage(request.localeCode());
        if (request.messages() == null || request.messages().isEmpty()) {
            return 0;
        }
        Map<String, String> messages = flattenMessages(request.messages());
        int count = 0;
        for (Map.Entry<String, String> entry : messages.entrySet()) {
            ImI18nMessagePo po = messageMapper.selectOne(new QueryWrapper<ImI18nMessagePo>()
                    .eq("deleted", false)
                    .eq("namespace_id", request.namespaceId())
                    .eq("locale_code", normalizeLocale(request.localeCode()))
                    .eq("message_key", normalizeMessageKey(entry.getKey()))
                    .last("LIMIT 1"));
            if (po == null) {
                po = new ImI18nMessagePo();
                po.setNamespaceId(request.namespaceId());
                po.setLocaleCode(request.localeCode());
                po.setMessageKey(entry.getKey());
            }
            po.setMessageValue(entry.getValue());
            po.setValueType(StringUtils.hasText(request.valueType()) ? request.valueType() : "text");
            po.setTranslateStatus((short) 1);
            po.setReviewStatus(REVIEW_APPROVED);
            if (saveMessage(po)) {
                count++;
            }
        }
        return count;
    }

    private Map<String, String> flattenMessages(Map<String, Object> source) {
        Map<String, String> result = new LinkedHashMap<>();
        flattenMessages("", source, result);
        return result;
    }

    private void flattenMessages(String prefix, Map<?, ?> source, Map<String, String> target) {
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = normalizeMessageKey(String.valueOf(entry.getKey()));
            if (!StringUtils.hasText(key)) {
                continue;
            }
            String messageKey = StringUtils.hasText(prefix) ? prefix + "." + key : key;
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> mapValue) {
                flattenMessages(messageKey, mapValue, target);
            } else {
                target.put(messageKey, toMessageValue(value));
            }
        }
    }

    private String toMessageValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String stringValue) {
            return stringValue;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("翻译值序列化失败", e);
        }
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean reviewMessage(I18nAdminRequest.Review request) {
        ImI18nMessagePo po = messageMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("翻译项不存在");
        }
        po.setReviewStatus(request.reviewStatus());
        po.setReviewedBy(request.reviewedBy());
        po.setReviewedAt(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        return messageMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteMessage(Long id) {
        ImI18nMessagePo po = messageMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return messageMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteMessages(List<Long> ids) {
        List<ImI18nMessagePo> records = messageMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            messageMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    public Map<String, String> exportMessages(Long namespaceId, String localeCode) {
        return messageMap(namespaceId, localeCode);
    }

    public Page<ImI18nBundlePo> pageBundles(I18nQuery.Bundle query) {
        QueryWrapper<ImI18nBundlePo> wrapper = new QueryWrapper<ImI18nBundlePo>()
                .eq("deleted", false)
                .eq(query.namespaceId() != null, "namespace_id", query.namespaceId())
                .eq(StringUtils.hasText(query.localeCode()), "locale_code", normalizeLocale(query.localeCode()))
                .eq(query.releaseStatus() != null, "release_status", query.releaseStatus())
                .orderByDesc("publish_time")
                .orderByDesc("version_no");
        return AdminPageSupport.page(bundleMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public ImI18nBundlePo publishBundle(I18nAdminRequest.PublishBundle request) {
        ImI18nNamespacePo namespace = validateNamespace(request.namespaceId());
        validateLanguage(request.localeCode());
        Map<String, String> messages = messageMap(namespace.getId(), request.localeCode());
        if (messages.isEmpty()) {
            throw new IllegalArgumentException("没有可发布的翻译项");
        }
        String json = writeJson(messages);
        ImI18nBundlePo latest = bundleMapper.selectOne(new QueryWrapper<ImI18nBundlePo>()
                .eq("deleted", false)
                .eq("namespace_id", namespace.getId())
                .eq("locale_code", normalizeLocale(request.localeCode()))
                .orderByDesc("version_no")
                .last("LIMIT 1"));
        ImI18nBundlePo po = new ImI18nBundlePo();
        po.setNamespaceId(namespace.getId());
        po.setLocaleCode(normalizeLocale(request.localeCode()));
        po.setVersionNo(latest == null || latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1);
        po.setReleaseStatus(BUNDLE_PUBLISHED);
        po.setEntryCount(messages.size());
        po.setBundleJson(json);
        po.setBundleHash(hash(json));
        po.setPublishTime(LocalDateTime.now());
        po.setCreateTime(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        po.setDeleted(false);
        bundleMapper.insert(po);
        markMessagesPublished(namespace.getId(), request.localeCode());
        return po;
    }

    public I18nAdminVo.PublicBundle publicBundle(String namespaceCode, String localeCode) {
        ImI18nNamespacePo namespace = namespaceMapper.selectOne(new QueryWrapper<ImI18nNamespacePo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .eq("namespace_code", normalizeKey(namespaceCode))
                .last("LIMIT 1"));
        if (namespace == null) {
            throw new IllegalArgumentException("命名空间不存在");
        }
        String locale = resolveLocale(localeCode);
        ImI18nBundlePo bundle = bundleMapper.selectOne(new QueryWrapper<ImI18nBundlePo>()
                .eq("deleted", false)
                .eq("release_status", BUNDLE_PUBLISHED)
                .eq("namespace_id", namespace.getId())
                .eq("locale_code", locale)
                .orderByDesc("version_no")
                .last("LIMIT 1"));
        if (bundle == null) {
            throw new IllegalArgumentException("语言包不存在");
        }
        return new I18nAdminVo.PublicBundle(namespace.getNamespaceCode(), locale, bundle.getVersionNo(),
                bundle.getBundleHash(), readJsonMap(bundle.getBundleJson()));
    }

    private void clearDefaultLanguage(Long exceptId) {
        List<ImI18nLanguagePo> defaults = languageMapper.selectList(new QueryWrapper<ImI18nLanguagePo>()
                .eq("deleted", false)
                .eq("default_locale", true));
        for (ImI18nLanguagePo item : defaults) {
            if (exceptId == null || !exceptId.equals(item.getId())) {
                item.setDefaultLocale(false);
                item.setUpdateTime(LocalDateTime.now());
                languageMapper.updateById(item);
            }
        }
    }

    private ImI18nNamespacePo validateNamespace(Long namespaceId) {
        ImI18nNamespacePo namespace = namespaceMapper.selectById(namespaceId);
        if (namespace == null || Boolean.TRUE.equals(namespace.getDeleted())) {
            throw new IllegalArgumentException("命名空间不存在");
        }
        return namespace;
    }

    private void validateLanguage(String localeCode) {
        String locale = normalizeLocale(localeCode);
        ImI18nLanguagePo language = languageMapper.selectOne(new QueryWrapper<ImI18nLanguagePo>()
                .eq("deleted", false)
                .eq("locale_code", locale)
                .last("LIMIT 1"));
        if (language == null) {
            throw new IllegalArgumentException("语言不存在");
        }
    }

    private Map<String, String> messageMap(Long namespaceId, String localeCode) {
        List<ImI18nMessagePo> rows = messageMapper.selectList(new QueryWrapper<ImI18nMessagePo>()
                .eq("deleted", false)
                .eq("namespace_id", namespaceId)
                .eq("locale_code", normalizeLocale(localeCode))
                .eq("translate_status", (short) 1)
                .eq("review_status", REVIEW_APPROVED)
                .orderByAsc("message_key"));
        Map<String, String> result = new LinkedHashMap<>();
        for (ImI18nMessagePo row : rows) {
            result.put(row.getMessageKey(), row.getMessageValue());
        }
        return result;
    }

    private void markMessagesPublished(Long namespaceId, String localeCode) {
        List<ImI18nMessagePo> rows = messageMapper.selectList(new QueryWrapper<ImI18nMessagePo>()
                .eq("deleted", false)
                .eq("namespace_id", namespaceId)
                .eq("locale_code", normalizeLocale(localeCode))
                .eq("translate_status", (short) 1)
                .eq("review_status", REVIEW_APPROVED));
        LocalDateTime now = LocalDateTime.now();
        for (ImI18nMessagePo row : rows) {
            row.setPublishedAt(now);
            row.setUpdateTime(now);
            messageMapper.updateById(row);
        }
    }

    private String resolveLocale(String localeCode) {
        String locale = normalizeLocale(localeCode);
        if (StringUtils.hasText(locale)) {
            return locale;
        }
        ImI18nLanguagePo defaultLanguage = languageMapper.selectOne(new QueryWrapper<ImI18nLanguagePo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .eq("default_locale", true)
                .last("LIMIT 1"));
        return defaultLanguage == null ? "zh-CN" : defaultLanguage.getLocaleCode();
    }

    private String normalizeLocale(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String[] parts = value.trim().replace('_', '-').split("-");
        if (parts.length == 1) {
            return parts[0].toLowerCase(Locale.ROOT);
        }
        return parts[0].toLowerCase(Locale.ROOT) + "-" + parts[1].toUpperCase(Locale.ROOT);
    }

    private String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeMessageKey(String value) {
        return value == null ? "" : value.trim();
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("计算 Hash 失败", e);
        }
    }

    private String writeJson(Map<String, String> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("语言包序列化失败", e);
        }
    }

    private Map<String, String> readJsonMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {
            });
        } catch (Exception e) {
            throw new IllegalArgumentException("语言包解析失败", e);
        }
    }
}
