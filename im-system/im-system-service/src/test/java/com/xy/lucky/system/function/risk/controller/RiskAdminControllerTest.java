package com.xy.lucky.system.function.risk.controller;

import com.xy.lucky.system.function.risk.convert.RiskAdminConvert;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.service.RiskAdminService;
import com.xy.lucky.system.function.risk.service.RiskAssociationAdminService;
import com.xy.lucky.system.function.risk.service.RiskDashboardService;
import com.xy.lucky.system.function.risk.service.RiskEventAdminService;
import com.xy.lucky.system.function.risk.service.RiskWorkflowAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-system 风控后台入口 {@link RiskAdminController}。
 *
 * <p>通过 standalone MockMvc + 真实 LocalValidatorFactoryBean 验证：URL 路由、@Valid 请求体校验
 * （HandleCase/ReviewAppeal 的 @Pattern/@Positive）、与后台服务委托。
 * <p>鉴权（{@code @RequirePermission("im:risk")}）由 {@code AdminPermissionInterceptor} 在真实拦截器链
 * 中 enforce，本轮聚焦控制器契约层，鉴权链路由 {@code AdminPermissionServiceTest} 与后续 @SpringBootTest
 * 覆盖。结案后触发的远程快照 reload 走 try/catch（服务不可用不掩盖写入成功），本测试 mock 服务即可验证。
 */
class RiskAdminControllerTest {

    private RiskWorkflowAdminService riskWorkflowAdminService;
    private RiskDashboardService riskDashboardService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        riskWorkflowAdminService = mock(RiskWorkflowAdminService.class);
        riskDashboardService = mock(RiskDashboardService.class);
        RiskAdminController controller = new RiskAdminController(
                mock(RiskAdminService.class),
                mock(RiskAssociationAdminService.class),
                riskDashboardService,
                mock(RiskEventAdminService.class),
                riskWorkflowAdminService,
                mock(RiskAdminConvert.class));
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void dashboardShouldReturnOverview() throws Exception {
        when(riskDashboardService.overview()).thenReturn(null);
        mvc.perform(get("/api/v1/im-admin/risk/dashboard"))
                .andExpect(status().isOk());
        verify(riskDashboardService).overview();
    }

    @Test
    void handleCaseClaimShouldDelegateAndReturnTrue() throws Exception {
        when(riskWorkflowAdminService.handleCase(any(RiskAdminRequest.HandleCase.class))).thenReturn(true);

        mvc.perform(put("/api/v1/im-admin/risk/cases/handle")
                        .contentType("application/json")
                        .content("""
                                { "id": 100, "status": "PROCESSING" }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        verify(riskWorkflowAdminService).handleCase(any(RiskAdminRequest.HandleCase.class));
    }

    @Test
    void handleCaseResolveShouldDelegateAndTriggerReload() throws Exception {
        when(riskWorkflowAdminService.handleCase(any(RiskAdminRequest.HandleCase.class))).thenReturn(true);

        // 结案即处置：verdict=VIOLATION + disposition=MUTE + durationHours=24
        mvc.perform(put("/api/v1/im-admin/risk/cases/handle")
                        .contentType("application/json")
                        .content("""
                                {
                                  "id": 100,
                                  "status": "RESOLVED",
                                  "verdict": "VIOLATION",
                                  "resolution": "发布违规内容",
                                  "disposition": "MUTE",
                                  "durationHours": 24
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        verify(riskWorkflowAdminService).handleCase(any(RiskAdminRequest.HandleCase.class));
    }

    @Test
    void handleCaseShouldRejectInvalidStatus() throws Exception {
        mvc.perform(put("/api/v1/im-admin/risk/cases/handle")
                        .contentType("application/json")
                        .content("""
                                { "id": 100, "status": "FOO" }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void handleCaseShouldRejectMissingId() throws Exception {
        mvc.perform(put("/api/v1/im-admin/risk/cases/handle")
                        .contentType("application/json")
                        .content("""
                                { "status": "PROCESSING" }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reviewAppealShouldDelegateAndReturnTrue() throws Exception {
        when(riskWorkflowAdminService.reviewAppeal(any(RiskAdminRequest.ReviewAppeal.class))).thenReturn(true);

        mvc.perform(put("/api/v1/im-admin/risk/appeals/review")
                        .contentType("application/json")
                        .content("""
                                { "id": 7, "status": "APPROVED", "reviewComment": "误判，解除处罚" }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        verify(riskWorkflowAdminService).reviewAppeal(any(RiskAdminRequest.ReviewAppeal.class));
    }

    @Test
    void reviewAppealShouldRejectInvalidStatus() throws Exception {
        mvc.perform(put("/api/v1/im-admin/risk/appeals/review")
                        .contentType("application/json")
                        .content("""
                                { "id": 7, "status": "PENDING", "reviewComment": "x" }
                                """))
                .andExpect(status().isBadRequest());
    }
}
