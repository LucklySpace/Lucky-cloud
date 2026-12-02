package com.xy.lucky.translation.service.impl;

import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;
import com.xy.lucky.resilience.ResilientCallExecutor;
import com.xy.lucky.translation.config.TranslationProperties;
import com.xy.lucky.translation.converter.TranslationConverter;
import com.xy.lucky.translation.detector.LanguageDetector;
import com.xy.lucky.translation.domain.MessageTranslationPo;
import com.xy.lucky.translation.mapper.MessageTranslationMapper;
import com.xy.lucky.translation.provider.NoopTranslationProvider;
import com.xy.lucky.translation.provider.TranslationProvider;
import com.xy.lucky.translation.provider.TranslationProviderFactory;
import com.xy.lucky.translation.provider.TranslationProviderRequest;
import com.xy.lucky.translation.provider.TranslationProviderResult;
import com.xy.lucky.translation.service.TranslationCacheService;
import com.xy.lucky.translation.service.TranslationRecordService;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 翻译门面:事务边界(外呼不在事务内、FAILED 经独立组件落库且异常照抛)/NOOP→SKIPPED 不缓存不落库/
 * 缓存键与去重键带实际生效供应商编码/同基础语种免外呼。
 */
class TranslationFacadeServiceImplTest {

    private TranslationProperties properties;
    private LanguageDetector detector;
    private TranslationProviderFactory factory;
    private TranslationCacheService cache;
    private TranslationRecordService records;
    private TranslationFacadeServiceImpl facade;

    /** 可控的自定义供应商:code=Edge-A(故意大小写混合,验证归一化),外呼行为可注入。 */
    private static final class StubProvider implements TranslationProvider {
        RuntimeException failure;
        int calls;

        @Override public TranslationProviderType type() { return TranslationProviderType.CUSTOM_HTTP; }
        @Override public String code() { return "Edge-A"; }
        @Override public boolean enabled() { return true; }
        @Override public TranslationProviderResult translate(TranslationProviderRequest request) {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return new TranslationProviderResult("你好", "m1", code());
        }
        @Override public TranslationProviderInfo info() { return new TranslationProviderInfo(type(), code(), true, "m1", null); }
    }

    private StubProvider stub;

    @BeforeEach
    void setUp() {
        properties = new TranslationProperties();
        detector = mock(LanguageDetector.class);
        factory = mock(TranslationProviderFactory.class);
        cache = mock(TranslationCacheService.class);
        records = mock(TranslationRecordService.class);
        stub = new StubProvider();
        when(cache.get(anyString())).thenReturn(Optional.empty());
        ResilientCallExecutor executor = new ResilientCallExecutor(CircuitBreakerRegistry.ofDefaults(), BulkheadRegistry.ofDefaults());
        facade = new TranslationFacadeServiceImpl(properties, detector, factory, executor, cache, records,
                mock(MessageTranslationMapper.class), mock(TranslationConverter.class));
    }

    private static TranslationCommand command(String messageId, String text, String source, String target) {
        TranslationCommand command = new TranslationCommand();
        command.setMessageId(messageId);
        command.setText(text);
        command.setSourceLang(source);
        command.setTargetLang(target);
        return command;
    }

    // ==================== T1 事务边界 ====================

    @Test
    void translateIsNotTransactionalAndRecordUpsertIsRequiresNew() throws NoSuchMethodException {
        assertThat(TranslationFacadeServiceImpl.class.getMethod("translate", TranslationCommand.class)
                .isAnnotationPresent(Transactional.class)).isFalse();
        Transactional tx = TranslationRecordService.class.getMethod("upsert", MessageTranslationPo.class)
                .getAnnotation(Transactional.class);
        assertThat(tx).isNotNull();
        assertThat(tx.propagation()).isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
    }

    @Test
    void failedCallPersistsFailedRecordAndRethrows() {
        when(factory.choose(any(), any())).thenReturn(stub);
        stub.failure = new IllegalStateException("upstream 502");

        assertThatThrownBy(() -> facade.translate(command("m1", "hello", "en", "zh")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("upstream 502");

        ArgumentCaptor<MessageTranslationPo> po = ArgumentCaptor.forClass(MessageTranslationPo.class);
        verify(records).upsert(po.capture());
        assertThat(po.getValue().getStatus()).isEqualTo(TranslationStatus.FAILED.name());
        assertThat(po.getValue().getFailReason()).isEqualTo("upstream 502");
        assertThat(po.getValue().getProviderCode()).isEqualTo("edge-a"); // 实际生效供应商,归一化
        assertThat(po.getValue().getProvider()).isEqualTo(TranslationProviderType.CUSTOM_HTTP.name());
        verify(cache, never()).put(anyString(), any());
    }

    /** 失败记录落库自身抛错不得掩盖供应商原始异常。 */
    @Test
    void failedRecordSaveErrorDoesNotMaskProviderFailure() {
        when(factory.choose(any(), any())).thenReturn(stub);
        stub.failure = new IllegalStateException("upstream 502");
        org.mockito.Mockito.doThrow(new RuntimeException("db down")).when(records).upsert(any());

        assertThatThrownBy(() -> facade.translate(command("m1", "hello", "en", "zh")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("upstream 502");
    }

    // ==================== T2 NOOP → SKIPPED,不缓存不落库 ====================

    @Test
    void noopProviderYieldsSkippedWithoutCacheOrPersistence() {
        when(factory.choose(any(), any())).thenReturn(new NoopTranslationProvider());

        TranslationResult result = facade.translate(command("m1", "hello", "en", "zh"));

        assertThat(result.getStatus()).isEqualTo(TranslationStatus.SKIPPED);
        assertThat(result.getTranslatedText()).isEqualTo("hello");
        assertThat(result.getProviderCode()).isEqualTo("noop");
        assertThat(result.getMessageId()).isEqualTo("m1");
        verifyNoInteractions(cache, records);
    }

    /** 指定供应商不可用:工厂抛业务异常直接外抛,不缓存不落库。 */
    @Test
    void unavailableRequestedProviderPropagatesFactoryError() {
        when(factory.choose(any(), eq("ghost")))
                .thenThrow(new com.xy.lucky.general.exception.BusinessException("translation provider not available: ghost"));
        TranslationCommand command = command("m1", "hello", "en", "zh");
        command.setProviderCode("ghost");

        assertThatThrownBy(() -> facade.translate(command))
                .isInstanceOf(com.xy.lucky.general.exception.BusinessException.class);
        verifyNoInteractions(cache, records);
    }

    // ==================== T2/T3 缓存键与去重键带实际生效供应商编码 ====================

    @Test
    void cacheKeyAndStoredLookupUseEffectiveNormalizedProviderCode() {
        when(factory.choose(any(), any())).thenReturn(stub);
        TranslationCommand command = command("m1", "hello", "en", "zh");
        // 请求不带 providerCode(走默认解析),但键仍须带实际生效的 edge-a

        TranslationResult result = facade.translate(command);

        assertThat(result.getStatus()).isEqualTo(TranslationStatus.SUCCESS);
        assertThat(result.getTranslatedText()).isEqualTo("你好");
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(cache).get(key.capture());
        assertThat(key.getValue()).startsWith("msg:m1:zh:DEFAULT:edge-a:");
        verify(cache).put(eq(key.getValue()), any());
        verify(records).findSuccess(eq("m1"), eq("zh"), eq("DEFAULT"), anyString(), eq("edge-a"));
        ArgumentCaptor<MessageTranslationPo> po = ArgumentCaptor.forClass(MessageTranslationPo.class);
        verify(records).upsert(po.capture());
        assertThat(po.getValue().getProviderCode()).isEqualTo("edge-a");
        assertThat(po.getValue().getStatus()).isEqualTo(TranslationStatus.SUCCESS.name());
    }

    @Test
    void storedSuccessShortCircuitsProviderCall() {
        when(factory.choose(any(), any())).thenReturn(stub);
        MessageTranslationPo stored = new MessageTranslationPo();
        stored.setMessageId("m1");
        stored.setSourceLang("en");
        stored.setTargetLang("zh");
        stored.setTranslatedText("你好(库)");
        stored.setProvider(TranslationProviderType.CUSTOM_HTTP.name());
        stored.setProviderCode("edge-a");
        stored.setStatus(TranslationStatus.SUCCESS.name());
        when(records.findSuccess(eq("m1"), eq("zh"), eq("DEFAULT"), anyString(), eq("edge-a"))).thenReturn(stored);

        TranslationResult result = facade.translate(command("m1", "hello", "en", "zh"));

        assertThat(result.isCached()).isTrue();
        assertThat(result.getTranslatedText()).isEqualTo("你好(库)");
        assertThat(stub.calls).isZero();
        verify(records, never()).upsert(any());
    }

    // ==================== T4 同基础语种免外呼 ====================

    @Test
    void sameBaseLanguageSkipsWithoutProviderCall() {
        TranslationResult result = facade.translate(command("m1", "你好", "zh", "zh-CN"));

        assertThat(result.getStatus()).isEqualTo(TranslationStatus.SKIPPED);
        assertThat(result.getTranslatedText()).isEqualTo("你好");
        assertThat(result.getTargetLang()).isEqualTo("zh-cn");
        verifyNoInteractions(factory, cache, records);
    }

    @Test
    void sameLanguageComparesBaseCode() {
        assertThat(TranslationFacadeServiceImpl.sameLanguage("zh", "zh-cn")).isTrue();
        assertThat(TranslationFacadeServiceImpl.sameLanguage("zh-tw", "zh-cn")).isTrue();
        assertThat(TranslationFacadeServiceImpl.sameLanguage("en-us", "en")).isTrue();
        assertThat(TranslationFacadeServiceImpl.sameLanguage("en", "zh")).isFalse();
        assertThat(TranslationFacadeServiceImpl.sameLanguage("und", "und")).isFalse(); // 未识别不算同语种
        assertThat(TranslationFacadeServiceImpl.sameLanguage(null, "en")).isFalse();
    }

    /** 未给 sourceLang 时经检测器判定,检测为同语种同样免外呼。 */
    @Test
    void detectedSameLanguageSkips() {
        when(detector.detect("你好")).thenReturn("zh");

        TranslationResult result = facade.translate(command(null, "你好", null, "zh-Hans"));

        assertThat(result.getStatus()).isEqualTo(TranslationStatus.SKIPPED);
        verifyNoInteractions(factory);
    }
}
