package com.xy.lucky.translation.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;
import com.xy.lucky.resilience.ResilientCallExecutor;
import com.xy.lucky.translation.api.dto.TranslationPageQuery;
import com.xy.lucky.translation.api.vo.TranslationVo;
import com.xy.lucky.translation.config.TranslationProperties;
import com.xy.lucky.translation.converter.TranslationConverter;
import com.xy.lucky.translation.detector.LanguageDetector;
import com.xy.lucky.translation.domain.MessageTranslationPo;
import com.xy.lucky.translation.mapper.MessageTranslationMapper;
import com.xy.lucky.translation.provider.TranslationProvider;
import com.xy.lucky.translation.provider.TranslationProviderFactory;
import com.xy.lucky.translation.provider.TranslationProviderRequest;
import com.xy.lucky.translation.provider.TranslationProviderResult;
import com.xy.lucky.translation.service.TranslationCacheService;
import com.xy.lucky.translation.service.TranslationFacadeService;
import com.xy.lucky.translation.service.TranslationRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * 翻译门面:命中顺序 = 无需翻译(未启用/同语种/NOOP)→ Redis 缓存 → 库存 SUCCESS 记录 → 供应商外呼。
 *
 * <p>本类<b>不开事务</b>:供应商 HTTP 外呼不能被数据库事务裹住;落库经 {@link TranslationRecordService}
 * 的 REQUIRES_NEW 小事务独立提交,FAILED 记录在异常抛出前已真正落库。SKIPPED 结果不缓存、不落库。
 * 缓存键/去重键均带<b>实际生效</b>的供应商编码(而非请求里可能为空的 providerCode)。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TranslationFacadeServiceImpl implements TranslationFacadeService {

    private final TranslationProperties properties;
    private final LanguageDetector languageDetector;
    private final TranslationProviderFactory providerFactory;
    private final ResilientCallExecutor resilientCallExecutor;
    private final TranslationCacheService cacheService;
    private final TranslationRecordService recordService;
    private final MessageTranslationMapper translationMapper;
    private final TranslationConverter translationConverter;

    @Override
    public TranslationResult translate(TranslationCommand command) {
        validate(command);
        String text = command.getText().trim();
        String targetLang = normalizeLang(command.getTargetLang());
        String sourceLang = StringUtils.hasText(command.getSourceLang())
                ? normalizeLang(command.getSourceLang())
                : languageDetector.detect(text);
        if (!properties.isEnabled() || sameLanguage(sourceLang, targetLang)) {
            return skipped(command, text, sourceLang, targetLang, null);
        }
        // 先定供应商:指定的供应商不可用直接抛业务异常;默认落到 NOOP 视为「无需翻译」,不缓存不落库
        TranslationProvider provider = providerFactory.choose(command.getProvider(), command.getProviderCode());
        if (provider.type() == TranslationProviderType.NOOP) {
            return skipped(command, text, sourceLang, targetLang, provider.code());
        }
        String providerCode = normalizeProviderCode(provider.code());
        String style = normalizeStyle(command.getStyle());
        String hash = sha256(text);
        String cacheKey = cacheKey(command.getMessageId(), hash, targetLang, style, providerCode);
        if (!Boolean.TRUE.equals(command.getRefresh())) {
            var cached = cacheService.get(cacheKey);
            if (cached.isPresent()) {
                return cached.get();
            }
            if (StringUtils.hasText(command.getMessageId())) {
                MessageTranslationPo stored = recordService.findSuccess(command.getMessageId(), targetLang, style, hash, providerCode);
                if (stored != null) {
                    TranslationResult result = toResult(stored, true);
                    cacheService.put(cacheKey, result);
                    return result;
                }
            }
        }

        try {
            TranslationProviderResult providerResult = resilientCallExecutor.execute(
                    resilienceName(provider),
                    () -> provider.translate(new TranslationProviderRequest(
                            text, sourceLang, targetLang, style, command.getProviderCode())));
            TranslationResult result = success(command, sourceLang, targetLang, provider.type(), providerResult);
            if (StringUtils.hasText(command.getMessageId())) {
                save(command, sourceLang, targetLang, style, hash, providerCode, result, null);
            }
            cacheService.put(cacheKey, result);
            return result;
        } catch (Exception ex) {
            RuntimeException failure = ex instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("translation provider call failed", ex);
            if (StringUtils.hasText(command.getMessageId())) {
                saveFailureQuietly(command, sourceLang, targetLang, style, hash, providerCode, provider, failure);
            }
            throw failure;
        }
    }

    private TranslationResult skipped(TranslationCommand command, String text, String sourceLang, String targetLang,
                                      String providerCode) {
        TranslationResult skipped = TranslationResult.skipped(text, sourceLang, targetLang);
        skipped.setMessageId(command.getMessageId());
        skipped.setProviderCode(providerCode);
        return skipped;
    }

    /** 源/目标语言按基础语言码比较(zh 与 zh-cn 视为同语种,免外呼);未识别语种(und)不视为相同。 */
    static boolean sameLanguage(String sourceLang, String targetLang) {
        String source = baseLang(sourceLang);
        return !"und".equals(source) && source.equals(baseLang(targetLang));
    }

    private static String baseLang(String lang) {
        if (lang == null) {
            return "und";
        }
        int idx = lang.indexOf('-');
        return idx > 0 ? lang.substring(0, idx) : lang;
    }

    /** 失败记录落库是旁路:落库自身失败只 WARN,不得掩盖供应商的原始异常。 */
    private void saveFailureQuietly(TranslationCommand command, String sourceLang, String targetLang, String style,
                                    String hash, String providerCode, TranslationProvider provider, RuntimeException failure) {
        try {
            save(command, sourceLang, targetLang, style, hash, providerCode,
                    failed(command, sourceLang, targetLang, provider, failure), failure.getMessage());
        } catch (Exception saveEx) {
            log.warn("翻译失败记录落库失败: event=translation.record action=save-failed status=failed messageId={} provider={} reason={}",
                    command.getMessageId(), providerCode, saveEx.getMessage());
        }
    }

    private String resilienceName(TranslationProvider provider) {
        String code = provider.code().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "-");
        return "translation-" + (code.length() <= 64 ? code : code.substring(0, 64));
    }

    @Override
    public IPage<TranslationVo> page(TranslationPageQuery query) {
        Page<MessageTranslationPo> page = new Page<>(Math.max(query.getCurrent(), 1), Math.min(Math.max(query.getSize(), 1), 100));
        LambdaQueryWrapper<MessageTranslationPo> wrapper = new LambdaQueryWrapper<MessageTranslationPo>()
                .eq(StringUtils.hasText(query.getMessageId()), MessageTranslationPo::getMessageId, query.getMessageId())
                .eq(StringUtils.hasText(query.getTargetLang()), MessageTranslationPo::getTargetLang, normalizeLang(query.getTargetLang()))
                .eq(StringUtils.hasText(query.getProvider()), MessageTranslationPo::getProvider, query.getProvider())
                .eq(StringUtils.hasText(query.getStatus()), MessageTranslationPo::getStatus, query.getStatus())
                .orderByDesc(MessageTranslationPo::getCreateTime);
        return translationMapper.selectPage(page, wrapper).convert(translationConverter::toVo);
    }

    @Override
    public List<TranslationProviderInfo> providers() {
        return providerFactory.infos();
    }

    @Override
    public void delete(Long id) {
        translationMapper.deleteById(id);
    }

    @Override
    public void deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        translationMapper.deleteBatchIds(ids);
    }

    private void save(TranslationCommand command, String sourceLang, String targetLang, String style, String hash,
                      String providerCode, TranslationResult result, String failReason) {
        MessageTranslationPo po = new MessageTranslationPo();
        po.setMessageId(command.getMessageId());
        po.setSourceLang(sourceLang);
        po.setTargetLang(targetLang);
        po.setSourceTextHash(hash);
        po.setTranslatedText(result.getTranslatedText());
        po.setProvider(result.getProvider().name());
        po.setProviderCode(providerCode);
        po.setModelName(result.getModelName());
        po.setStyle(style);
        po.setStatus(result.getStatus().name());
        po.setFailReason(truncate(failReason, 512));
        po.setDeleted(false);
        recordService.upsert(po);
    }

    private TranslationResult success(TranslationCommand command, String sourceLang, String targetLang,
                                      TranslationProviderType providerType, TranslationProviderResult providerResult) {
        TranslationResult result = new TranslationResult();
        result.setMessageId(command.getMessageId());
        result.setSourceLang(sourceLang);
        result.setTargetLang(targetLang);
        result.setTranslatedText(providerResult.translatedText());
        result.setProvider(providerType);
        result.setProviderCode(providerResult.providerCode());
        result.setModelName(providerResult.modelName());
        result.setStatus(TranslationStatus.SUCCESS);
        result.setCached(false);
        return result;
    }

    private TranslationResult failed(TranslationCommand command, String sourceLang, String targetLang,
                                     TranslationProvider provider, RuntimeException ex) {
        TranslationResult result = new TranslationResult();
        result.setMessageId(command.getMessageId());
        result.setSourceLang(sourceLang);
        result.setTargetLang(targetLang);
        result.setTranslatedText("");
        result.setProvider(provider.type());
        result.setProviderCode(provider.code());
        result.setStatus(TranslationStatus.FAILED);
        result.setFailReason(truncate(ex.getMessage(), 512));
        return result;
    }

    private TranslationResult toResult(MessageTranslationPo po, boolean cached) {
        TranslationResult result = new TranslationResult();
        result.setMessageId(po.getMessageId());
        result.setSourceLang(po.getSourceLang());
        result.setTargetLang(po.getTargetLang());
        result.setTranslatedText(po.getTranslatedText());
        result.setProvider(TranslationProviderType.of(po.getProvider()));
        result.setProviderCode(po.getProviderCode());
        result.setModelName(po.getModelName());
        result.setStatus(TranslationStatus.valueOf(po.getStatus()));
        result.setCached(cached);
        result.setFailReason(po.getFailReason());
        return result;
    }

    private void validate(TranslationCommand command) {
        if (command == null || !StringUtils.hasText(command.getText()) || !StringUtils.hasText(command.getTargetLang())) {
            throw new IllegalArgumentException("text and targetLang are required");
        }
        if (command.getText().length() > properties.getMaxTextLength()) {
            throw new IllegalArgumentException("translation text exceeds max length: " + properties.getMaxTextLength());
        }
    }

    /** providerCode 须为归一化后的实际生效供应商编码。 */
    private String cacheKey(String messageId, String hash, String targetLang, String style, String providerCode) {
        String identity = StringUtils.hasText(messageId) ? "msg:" + messageId : "text:" + hash;
        return identity + ":" + targetLang + ":" + style + ":" + providerCode + ":" + hash;
    }

    private String normalizeLang(String lang) {
        return lang == null ? "und" : lang.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private String normalizeStyle(String style) {
        return StringUtils.hasText(style) ? style.trim().toUpperCase(Locale.ROOT) : "DEFAULT";
    }

    private String normalizeProviderCode(String providerCode) {
        return StringUtils.hasText(providerCode) ? providerCode.trim().toLowerCase(Locale.ROOT) : "default";
    }

    private String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
