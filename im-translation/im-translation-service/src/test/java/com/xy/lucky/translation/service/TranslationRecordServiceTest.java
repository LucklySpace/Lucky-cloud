package com.xy.lucky.translation.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;
import com.xy.lucky.translation.domain.MessageTranslationPo;
import com.xy.lucky.translation.mapper.MessageTranslationMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 翻译记录去重/查询:provider_code 一律作为等值条件参与(与唯一索引同键),写入统一用归一化后的实际编码。
 */
class TranslationRecordServiceTest {

    private MessageTranslationMapper mapper;
    private TranslationRecordService service;

    @BeforeAll
    static void initMybatisPlusLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), MessageTranslationPo.class);
    }

    @BeforeEach
    void setUp() {
        mapper = mock(MessageTranslationMapper.class);
        service = new TranslationRecordService(mapper);
    }

    private static MessageTranslationPo po() {
        MessageTranslationPo po = new MessageTranslationPo();
        po.setMessageId("m1");
        po.setTargetLang("zh");
        po.setStyle("DEFAULT");
        po.setSourceTextHash("h");
        po.setProviderCode("edge-a");
        po.setStatus(TranslationStatus.SUCCESS.name());
        return po;
    }

    @Test
    void findSuccessAlwaysFiltersByProviderCodeAndStatus() {
        service.findSuccess("m1", "zh", "DEFAULT", "h", "edge-a");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<MessageTranslationPo>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(mapper).selectOne(captor.capture());
        LambdaQueryWrapper<MessageTranslationPo> w = captor.getValue();
        assertThat(w.getSqlSegment()).contains("provider_code =").contains("status =");
        assertThat(w.getParamNameValuePairs().values()).contains("edge-a", TranslationStatus.SUCCESS.name());
    }

    @Test
    void upsertInsertsWhenNoDuplicateAndDedupQueryCarriesProviderCode() {
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(null);

        service.upsert(po());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<MessageTranslationPo>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(mapper).selectOne(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("provider_code =").doesNotContain("status");
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains("edge-a");
        verify(mapper).insert(any(MessageTranslationPo.class));
        verify(mapper, never()).updateById(any(MessageTranslationPo.class));
    }

    @Test
    void upsertUpdatesExistingRowKeepingIdAndCreateTime() {
        MessageTranslationPo existing = po();
        existing.setId(42L);
        existing.setCreateTime(LocalDateTime.of(2026, 1, 1, 0, 0));
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(existing);

        MessageTranslationPo incoming = po();
        incoming.setStatus(TranslationStatus.FAILED.name());
        service.upsert(incoming);

        ArgumentCaptor<MessageTranslationPo> saved = ArgumentCaptor.forClass(MessageTranslationPo.class);
        verify(mapper).updateById(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo(42L);
        assertThat(saved.getValue().getCreateTime()).isEqualTo(existing.getCreateTime());
        assertThat(saved.getValue().getStatus()).isEqualTo(TranslationStatus.FAILED.name());
        verify(mapper, never()).insert(any(MessageTranslationPo.class));
    }
}
