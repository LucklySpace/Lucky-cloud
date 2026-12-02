package com.xy.lucky.translation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;
import com.xy.lucky.translation.domain.MessageTranslationPo;
import com.xy.lucky.translation.mapper.MessageTranslationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 翻译结果持久层(独立组件,使写入走<b>独立小事务</b>):
 * 供应商 HTTP 外呼不能裹在数据库事务里,且 FAILED 记录必须在外呼异常抛出前真正落库——
 * 故 facade 不开事务,只在写入这一步经本组件的 REQUIRES_NEW 提交(自调用不经代理,须拆成独立 Bean)。
 *
 * <p>去重键与唯一索引 uk_message_translation_lang_provider 一致:
 * (message_id, target_lang, style, source_text_hash, provider_code),provider_code 一律为归一化后的<b>实际生效</b>供应商编码。
 */
@Service
@RequiredArgsConstructor
public class TranslationRecordService {

    private final MessageTranslationMapper translationMapper;

    /** 查已成功的落库记录(provider_code 必须相等,不同供应商的译文互不复用)。 */
    public MessageTranslationPo findSuccess(String messageId, String targetLang, String style, String hash, String providerCode) {
        return translationMapper.selectOne(new LambdaQueryWrapper<MessageTranslationPo>()
                .eq(MessageTranslationPo::getMessageId, messageId)
                .eq(MessageTranslationPo::getTargetLang, targetLang)
                .eq(MessageTranslationPo::getStyle, style)
                .eq(MessageTranslationPo::getSourceTextHash, hash)
                .eq(MessageTranslationPo::getProviderCode, providerCode)
                .eq(MessageTranslationPo::getStatus, TranslationStatus.SUCCESS.name())
                .last("limit 1"));
    }

    /** 按唯一键 upsert(独立事务,调用方无论成败都得到已提交的记录)。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void upsert(MessageTranslationPo po) {
        MessageTranslationPo existing = translationMapper.selectOne(new LambdaQueryWrapper<MessageTranslationPo>()
                .eq(MessageTranslationPo::getMessageId, po.getMessageId())
                .eq(MessageTranslationPo::getTargetLang, po.getTargetLang())
                .eq(MessageTranslationPo::getStyle, po.getStyle())
                .eq(MessageTranslationPo::getSourceTextHash, po.getSourceTextHash())
                .eq(MessageTranslationPo::getProviderCode, po.getProviderCode())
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
}
