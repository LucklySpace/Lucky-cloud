package com.xy.lucky.system.function.push.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.rpc.api.push.NotificationRpcService;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import com.xy.lucky.system.function.push.convert.PushAdminConvert;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import com.xy.lucky.system.function.push.dto.PushQuery;
import com.xy.lucky.system.function.push.service.PushAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通知模板后台 HTTP 契约测试：{@link PushAdminController} 的 templates page/import/preview/test-send。
 *
 * <p>standalone MockMvc + 真实 Bean 校验：验证 URL 路由、@Valid 请求体、与服务/Dubbo 委托，
 * 以及 im-push 不可用时测试发送不抛异常而返回受理失败。</p>
 */
class PushTemplateAdminControllerTest {

    private PushAdminService pushAdminService;
    private PushAdminConvert pushAdminConvert;
    private NotificationRpcService notificationRpcService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        pushAdminService = mock(PushAdminService.class);
        pushAdminConvert = mock(PushAdminConvert.class);
        notificationRpcService = mock(NotificationRpcService.class);
        PushAdminController controller = new PushAdminController(pushAdminService, pushAdminConvert);
        ReflectionTestUtils.setField(controller, "notificationRpcService", notificationRpcService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(controller).setValidator(validator).build();
    }

    @Test
    void pageTemplatesDelegatesWithPaginationContract() throws Exception {
        when(pushAdminService.pageTemplates(any(PushQuery.class))).thenReturn(new Page<>());
        when(pushAdminConvert.toTemplatePage(any())).thenReturn(new Page<>());

        mvc.perform(post("/api/v1/im-admin/push/templates/page")
                        .contentType("application/json")
                        .content("{\"pageNum\":1,\"pageSize\":20,\"channel\":\"SMS\",\"templateCode\":\"verify.code\"}"))
                .andExpect(status().isOk());

        verify(pushAdminService).pageTemplates(any(PushQuery.class));
    }

    @Test
    void importTemplatesReturnsCounts() throws Exception {
        when(pushAdminService.importTemplates(any()))
                .thenReturn(new PushAdminVo.TemplateImportResult(2, 1, 1, 0));

        mvc.perform(post("/api/v1/im-admin/push/templates/import")
                        .contentType("application/json")
                        .content("{\"items\":[{\"templateCode\":\"a\",\"channel\":\"PUSH\",\"category\":\"SYSTEM\","
                                + "\"locale\":\"zh-CN\",\"bodyTemplate\":\"hi\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted").value(1))
                .andExpect(jsonPath("$.updated").value(1));

        verify(pushAdminService).importTemplates(any());
    }

    @Test
    void importRejectsEmptyItems() throws Exception {
        mvc.perform(post("/api/v1/im-admin/push/templates/import")
                        .contentType("application/json")
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void previewReturnsRenderedTitleAndBody() throws Exception {
        when(pushAdminService.previewTemplate(any(PushAdminRequest.TemplatePreview.class)))
                .thenReturn(new PushAdminVo.TemplateRender("Hi Ann", "code 1234", "TEXT"));

        mvc.perform(post("/api/v1/im-admin/push/templates/preview")
                        .contentType("application/json")
                        .content("{\"titleTemplate\":\"Hi {name}\",\"bodyTemplate\":\"code {code}\","
                                + "\"variables\":{\"name\":\"Ann\",\"code\":\"1234\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Hi Ann"))
                .andExpect(jsonPath("$.body").value("code 1234"));
    }

    @Test
    void testSendReturnsAcceptedWhenRpcAccepts() throws Exception {
        NotificationSendResult result = new NotificationSendResult();
        result.setAccepted(true);
        when(pushAdminService.buildTestSendCommand(any())).thenReturn(new NotificationSendCommand());
        when(notificationRpcService.send(any())).thenReturn(result);

        mvc.perform(post("/api/v1/im-admin/push/templates/test-send")
                        .contentType("application/json")
                        .content("{\"templateCode\":\"verify.code\",\"channel\":\"SMS\",\"phone\":\"13800000000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));

        verify(notificationRpcService).send(any());
    }

    @Test
    void testSendReturnsFailureWhenRpcUnavailable() throws Exception {
        when(pushAdminService.buildTestSendCommand(any())).thenReturn(new NotificationSendCommand());
        when(notificationRpcService.send(any())).thenThrow(new RuntimeException("No provider available"));

        mvc.perform(post("/api/v1/im-admin/push/templates/test-send")
                        .contentType("application/json")
                        .content("{\"templateCode\":\"verify.code\",\"channel\":\"SMS\",\"phone\":\"13800000000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(false));
    }

    @Test
    void testSendRejectsBlankTemplateCode() throws Exception {
        mvc.perform(post("/api/v1/im-admin/push/templates/test-send")
                        .contentType("application/json")
                        .content("{\"channel\":\"SMS\",\"phone\":\"13800000000\"}"))
                .andExpect(status().isBadRequest());
    }
}
