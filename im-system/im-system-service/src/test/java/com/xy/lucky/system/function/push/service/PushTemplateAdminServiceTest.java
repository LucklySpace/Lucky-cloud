package com.xy.lucky.system.function.push.service;

import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.system.function.push.config.PushAdminProperties;
import com.xy.lucky.system.function.push.domain.ImPushTemplatePo;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import com.xy.lucky.system.function.push.mapper.ImPushAttemptMapper;
import com.xy.lucky.system.function.push.mapper.ImPushDeviceMapper;
import com.xy.lucky.system.function.push.mapper.ImPushPreferenceMapper;
import com.xy.lucky.system.function.push.mapper.ImPushTaskMapper;
import com.xy.lucky.system.function.push.mapper.ImPushTemplateMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通知模板管理服务测试：{@link PushAdminService} 的多渠道模板 CRUD / 导入 / 预览 / 测试发送命令构造。
 *
 * <p>纯 Mockito 单测，不起 Spring / 不连库；只验证业务规则（渠道枚举、EMAIL 主题必填、
 * content_type 白名单、按 (code,channel,locale) upsert、导入非法跳过与上限、占位符渲染）。</p>
 */
class PushTemplateAdminServiceTest {

    private ImPushTemplateMapper templateMapper;
    private PushAdminService service;

    @BeforeEach
    void setUp() {
        ImPushDeviceMapper deviceMapper = mock(ImPushDeviceMapper.class);
        ImPushTaskMapper taskMapper = mock(ImPushTaskMapper.class);
        ImPushAttemptMapper attemptMapper = mock(ImPushAttemptMapper.class);
        templateMapper = mock(ImPushTemplateMapper.class);
        ImPushPreferenceMapper preferenceMapper = mock(ImPushPreferenceMapper.class);
        PushAdminProperties properties = mock(PushAdminProperties.class);
        service = new PushAdminService(deviceMapper, taskMapper, attemptMapper, templateMapper, preferenceMapper, properties);
    }

    private static ImPushTemplatePo template(String code, String channel, String category, String locale,
                                             String title, String body, String contentType) {
        ImPushTemplatePo po = new ImPushTemplatePo();
        po.setTemplateCode(code);
        po.setChannel(channel);
        po.setCategory(category);
        po.setLocale(locale);
        po.setTitleTemplate(title);
        po.setBodyTemplate(body);
        po.setContentType(contentType);
        return po;
    }

    @Test
    void saveTemplateInsertsWhenNoExistingAndNormalizesChannelAndContentType() {
        when(templateMapper.selectOne(any())).thenReturn(null);
        when(templateMapper.insert(any(ImPushTemplatePo.class))).thenReturn(1);

        // saveTemplate 原地规整传入的 PO，可直接对入参断言
        ImPushTemplatePo input = template("verify.code", "sms", "SECURITY", "zh-CN", null, "code {code}", null);
        boolean ok = service.saveTemplate(input);

        assertThat(ok).isTrue();
        assertThat(input.getChannel()).isEqualTo("SMS");
        assertThat(input.getContentType()).isEqualTo("TEXT");
        assertThat(input.getTitleTemplate()).isEmpty();
        assertThat(input.getStatus()).isEqualTo((short) 1);
        assertThat(input.getDeleted()).isFalse();
        verify(templateMapper).insert(any(ImPushTemplatePo.class));
        verify(templateMapper, never()).updateById(any(ImPushTemplatePo.class));
    }

    @Test
    void saveTemplateUpdatesWhenUniqueKeyExists() {
        ImPushTemplatePo existing = template("verify.code", "SMS", "SECURITY", "zh-CN", "", "old", "TEXT");
        existing.setId(77L);
        when(templateMapper.selectOne(any())).thenReturn(existing);
        when(templateMapper.updateById(any(ImPushTemplatePo.class))).thenReturn(1);

        ImPushTemplatePo input = template("verify.code", "SMS", "SECURITY", "zh-CN", "", "new {code}", "TEXT");
        boolean ok = service.saveTemplate(input);

        assertThat(ok).isTrue();
        assertThat(input.getId()).isEqualTo(77L);
        verify(templateMapper).updateById(any(ImPushTemplatePo.class));
        verify(templateMapper, never()).insert(any(ImPushTemplatePo.class));
    }

    @Test
    void saveTemplateRejectsIllegalChannel() {
        assertThatThrownBy(() -> service.saveTemplate(template("x", "WECHAT", "SYSTEM", "zh-CN", "t", "b", "TEXT")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("渠道");
    }

    @Test
    void saveTemplateRejectsIllegalContentType() {
        assertThatThrownBy(() -> service.saveTemplate(template("x", "EMAIL", "SYSTEM", "zh-CN", "subject", "b", "MARKDOWN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TEXT/HTML");
    }

    @Test
    void saveTemplateRequiresSubjectForEmail() {
        assertThatThrownBy(() -> service.saveTemplate(template("x", "EMAIL", "SYSTEM", "zh-CN", "  ", "body", "HTML")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("标题");
    }

    @Test
    void importUpsertsInsertsNewAndUpdatesExistingAndSkipsInvalid() {
        // 第一条(新增): 无同键；第二条(更新): 命中同键；第三条(非法渠道)跳过
        ImPushTemplatePo existing = template("b", "SMS", "SYSTEM", "zh-CN", "", "old", "TEXT");
        existing.setId(5L);
        when(templateMapper.selectOne(any())).thenReturn(null, existing);
        when(templateMapper.insert(any(ImPushTemplatePo.class))).thenReturn(1);
        when(templateMapper.updateById(any(ImPushTemplatePo.class))).thenReturn(1);

        List<ImPushTemplatePo> items = List.of(
                template("a", "PUSH", "SYSTEM", "zh-CN", "hi", "body a", "TEXT"),
                template("b", "SMS", "SYSTEM", "zh-CN", "", "body b", "TEXT"),
                template("c", "TELEGRAM", "SYSTEM", "zh-CN", "t", "body c", "TEXT"));

        PushAdminVo.TemplateImportResult result = service.importTemplates(items);

        assertThat(result.total()).isEqualTo(3);
        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        verify(templateMapper, times(1)).insert(any(ImPushTemplatePo.class));
        verify(templateMapper, times(1)).updateById(any(ImPushTemplatePo.class));
    }

    @Test
    void importRejectsOverLimit() {
        List<ImPushTemplatePo> big = java.util.Collections.nCopies(2001,
                template("a", "PUSH", "SYSTEM", "zh-CN", "t", "b", "TEXT"));
        assertThatThrownBy(() -> service.importTemplates(big))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2000");
    }

    @Test
    void importEmptyReturnsZeroCounts() {
        PushAdminVo.TemplateImportResult result = service.importTemplates(List.of());
        assertThat(result.total()).isZero();
        assertThat(result.inserted()).isZero();
    }

    @Test
    void previewRendersInlineTemplateWithAllPlaceholderSyntaxes() {
        PushAdminRequest.TemplatePreview request = new PushAdminRequest.TemplatePreview(
                null, null, null,
                "Hi {name}",
                "code={code} again ${code} and {{code}}",
                "TEXT",
                Map.of("name", "Ann", "code", "1234"));

        PushAdminVo.TemplateRender render = service.previewTemplate(request);

        assertThat(render.title()).isEqualTo("Hi Ann");
        assertThat(render.body()).isEqualTo("code=1234 again 1234 and 1234");
        assertThat(render.contentType()).isEqualTo("TEXT");
        verify(templateMapper, never()).selectOne(any());
    }

    @Test
    void previewFallsBackToStoredTemplateByCodeChannelLocale() {
        ImPushTemplatePo stored = template("welcome", "EMAIL", "SYSTEM", "zh-CN", "Hi {name}", "<b>${name}</b>", "HTML");
        when(templateMapper.selectOne(any())).thenReturn(stored);

        PushAdminRequest.TemplatePreview request = new PushAdminRequest.TemplatePreview(
                "welcome", "EMAIL", "zh-CN", null, null, null, Map.of("name", "Bob"));

        PushAdminVo.TemplateRender render = service.previewTemplate(request);

        assertThat(render.title()).isEqualTo("Hi Bob");
        assertThat(render.body()).isEqualTo("<b>Bob</b>");
        assertThat(render.contentType()).isEqualTo("HTML");
    }

    @Test
    void previewThrowsWhenStoredTemplateMissing() {
        when(templateMapper.selectOne(any())).thenReturn(null);
        PushAdminRequest.TemplatePreview request = new PushAdminRequest.TemplatePreview(
                "missing", "PUSH", "zh-CN", null, null, null, Map.of());
        assertThatThrownBy(() -> service.previewTemplate(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("模板不存在");
    }

    @Test
    void buildTestSendCommandAssemblesChannelRecipientAndCategory() {
        ImPushTemplatePo stored = template("verify.code", "SMS", "SECURITY", "zh-CN", "", "code {code}", "TEXT");
        when(templateMapper.selectOne(any())).thenReturn(stored);

        PushAdminRequest.TemplateTestSend request = new PushAdminRequest.TemplateTestSend(
                "verify.code", "sms", "zh-CN", null, "13800000000", null, Map.of("code", "9999"));

        NotificationSendCommand command = service.buildTestSendCommand(request);

        assertThat(command.getTemplateCode()).isEqualTo("verify.code");
        assertThat(command.getChannels()).containsExactly(NotificationChannel.SMS);
        assertThat(command.getRecipients()).hasSize(1);
        assertThat(command.getRecipients().get(0).getPhone()).isEqualTo("13800000000");
        assertThat(command.getVariables()).containsEntry("code", "9999");
        assertThat(command.getIdempotencyKey()).startsWith("admin-test:");
        assertThat(command.getCategory()).isNotNull();
    }

    @Test
    void buildTestSendCommandRejectsMissingRecipientAddress() {
        PushAdminRequest.TemplateTestSend request = new PushAdminRequest.TemplateTestSend(
                "verify.code", "PUSH", "zh-CN", null, null, null, Map.of());
        assertThatThrownBy(() -> service.buildTestSendCommand(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("收件地址");
    }

    @Test
    void renderLeavesUnknownPlaceholderUntouched() {
        assertThat(PushAdminService.render("Hi {name}", Map.of())).isEqualTo("Hi {name}");
        assertThat(PushAdminService.render(null, Map.of("a", "b"))).isNull();
    }
}
