package com.xy.lucky.translation.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TranslationFacadeServiceImpl implements TranslationFacadeService {

    private final TranslationProperties properties;
    private final LanguageDetector languageDetector;
    private final TranslationProviderFactory providerFactory;
    private final TranslationCacheService cacheService;
    private final MessageTranslationMapper translationMapper;
    private final TranslationConverter translationConverter;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TranslationResult translate(TranslationCommand command) {
        validate(command);
        String text = command.getText().trim();
        String targetLang = normalizeLang(command.getTargetLang());
        String sourceLang = StringUtils.hasText(command.getSourceLang())
                ? normalizeLang(command.getSourceLang())
                : languageDetector.detect(text);
        if (!properties.isEnabled()) {
            TranslationResult skipped = TranslationResult.skipped(text, sourceLang, targetLang);
            skipped.setMessageId(command.getMessageId());
            return skipped;
        }
        String style = normalizeStyle(command.getStyle());
        String hash = sha256(text);
        if (Objects.equals(sourceLang, targetLang)) {
            TranslationResult skipped = TranslationResult.skipped(text, sourceLang, targetLang);
            skipped.setMessageId(command.getMessageId());
            return skipped;
        }

        String cacheKey = cacheKey(command.getMessageId(), hash, targetLang, style, command.getProviderCode());
        if (!Boolean.TRUE.equals(command.getRefresh())) {
            var cached = cacheService.get(cacheKey);
            if (cached.isPresent()) {
                return cached.get();
            }
            MessageTranslationPo stored = findStored(command.getMessageId(), targetLang, style, hash, command.getProviderCode());
            if (stored != null) {
                TranslationResult result = toResult(stored, true);
                cacheService.put(cacheKey, result);
                return result;
            }
        }

        TranslationProvider provider = providerFactory.choose(command.getProvider(), command.getProviderCode());
        try {
            TranslationProviderResult providerResult = provider.translate(
                    new TranslationProviderRequest(text, sourceLang, targetLang, style, command.getProviderCode()));
            TranslationResult result = success(command, sourceLang, targetLang, provider.type(), providerResult);
            if (StringUtils.hasText(command.getMessageId())) {
                save(command, sourceLang, targetLang, style, hash, result, null);
            }
            cacheService.put(cacheKey, result);
            return result;
        } catch (RuntimeException ex) {
            if (StringUtils.hasText(command.getMessageId())) {
                save(command, sourceLang, targetLang, style, hash, failed(command, sourceLang, targetLang, provider.type(), ex), ex.getMessage());
            }
            throw ex;
        }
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

    private MessageTranslationPo findStored(String messageId, String targetLang, String style, String hash, String providerCode) {
        if (!StringUtils.hasText(messageId)) {
            return null;
        }
        return translationMapper.selectOne(new LambdaQueryWrapper<MessageTranslationPo>()
                .eq(MessageTranslationPo::getMessageId, messageId)
                .eq(MessageTranslationPo::getTargetLang, targetLang)
                .eq(MessageTranslationPo::getStyle, style)
                .eq(MessageTranslationPo::getSourceTextHash, hash)
                .eq(StringUtils.hasText(providerCode), MessageTranslationPo::getProviderCode, providerCode)
                .eq(MessageTranslationPo::getStatus, TranslationStatus.SUCCESS.name())
                .last("limit 1"));
    }

    private void save(TranslationCommand command, String sourceLang, String targetLang, String style, String hash,
                      TranslationResult result, String failReason) {
        MessageTranslationPo po = new MessageTranslationPo();
        po.setMessageId(command.getMessageId());
        po.setSourceLang(sourceLang);
        po.setTargetLang(targetLang);
        po.setSourceTextHash(hash);
        po.setTranslatedText(result.getTranslatedText());
        po.setProvider(result.getProvider().name());
        po.setProviderCode(normalizeProviderCode(result.getProviderCode()));
        po.setModelName(result.getModelName());
        po.setStyle(style);
        po.setStatus(result.getStatus().name());
        po.setFailReason(truncate(failReason, 512));
        po.setDeleted(false);
        MessageTranslationPo existing = translationMapper.selectOne(new LambdaQueryWrapper<MessageTranslationPo>()
                .eq(MessageTranslationPo::getMessageId, command.getMessageId())
                .eq(MessageTranslationPo::getTargetLang, targetLang)
                .eq(MessageTranslationPo::getStyle, style)
                .eq(MessageTranslationPo::getSourceTextHash, hash)
                .eq(StringUtils.hasText(command.getProviderCode()), MessageTranslationPo::getProviderCode, command.getProviderCode())
                .last("limit 1"));
        po.setUpdateTime(LocalDateTime.now());
        if (existing == null) {
            po.setCreateTime(LocalDateTime.now());
            translationMapper.insert(po);
            return;
        }
        po.setId(existing.getId());
        po.setCreateTime(existing.getCreateTime());
        translationMapper.updateById(po);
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
                                     TranslationProviderType providerType, RuntimeException ex) {
        TranslationResult result = new TranslationResult();
        result.setMessageId(command.getMessageId());
        result.setSourceLang(sourceLang);
        result.setTargetLang(targetLang);
        result.setTranslatedText("");
        result.setProvider(providerType);
        result.setProviderCode(command.getProviderCode());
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

    private String cacheKey(String messageId, String hash, String targetLang, String style, String providerCode) {
        String identity = StringUtils.hasText(messageId) ? "msg:" + messageId : "text:" + hash;
        String adapter = StringUtils.hasText(providerCode) ? providerCode.trim().toLowerCase(Locale.ROOT) : "default";
        return identity + ":" + targetLang + ":" + style + ":" + adapter + ":" + hash;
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
