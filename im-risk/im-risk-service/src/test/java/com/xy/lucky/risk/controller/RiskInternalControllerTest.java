package com.xy.lucky.risk.controller;

import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.risk.engine.RuleSnapshotManager;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-risk 内部端点 {@link RiskInternalController}。
 *
 * <p>对应测试方案 RISK-INT-001（check 返回决策）/ RISK-INT-002（@Valid 校验）/ RISK-INT-003（snapshot）。
 * 通过 standalone MockMvc + 真实 LocalValidatorFactoryBean 验证真实 URL 路由、请求体绑定、Bean Validation
 * 与 Jackson 序列化；决策引擎与快照管理器 mock，聚焦 HTTP 契约层。
 */
class RiskInternalControllerTest {

    private RiskDecider decider;
    private RuleSnapshotManager snapshotManager;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        decider = mock(RiskDecider.class);
        snapshotManager = mock(RuleSnapshotManager.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new RiskInternalController(decider, snapshotManager))
                .setValidator(validator)
                .build();
    }

    // ---------- RISK-INT-001 : 合法命令返回 RiskDecision ----------

    @Test
    void checkShouldReturnRiskDecision() throws Exception {
        RiskDecision decision = new RiskDecision(RiskAction.ALLOW, RiskLevel.NONE, 0, "NO_RULE_MATCHED",
                List.of(), 0, List.of(), 1L, 42L);
        when(decider.decide(any(RiskCheckCommand.class))).thenReturn(decision);

        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                {
                                  "eventId": "evt-001",
                                  "scene": "MESSAGE_SEND",
                                  "subject": { "userId": 1001, "deviceId": "dev-1", "ip": "10.0.0.1", "targetId": "target-1" },
                                  "occurredAtEpochMillis": 1750000000000,
                                  "attributes": { "hasUrl": "true" }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("ALLOW"))
                .andExpect(jsonPath("$.level").value("NONE"))
                .andExpect(jsonPath("$.score").value(0))
                .andExpect(jsonPath("$.reasonCode").value("NO_RULE_MATCHED"))
                .andExpect(jsonPath("$.snapshotVersion").value(1));

        verify(decider).decide(any(RiskCheckCommand.class));
    }

    @Test
    void checkShouldBindCommandAndDelegateToEngine() throws Exception {
        when(decider.decide(any(RiskCheckCommand.class)))
                .thenReturn(new RiskDecision(RiskAction.RECORD, RiskLevel.LOW, 20, "FEATURE_RULE_MATCHED",
                        List.of("CONTENT_RISK"), 0, List.of(7L), 2L, 10L));

        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                {
                                  "eventId": "evt-002",
                                  "scene": "LOGIN",
                                  "subject": { "account": "13800000000", "ip": "2001:db8::1" },
                                  "occurredAtEpochMillis": 1750000000000,
                                  "attributes": { "authType": "sms" }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("RECORD"))
                .andExpect(jsonPath("$.riskTags[0]").value("CONTENT_RISK"))
                .andExpect(jsonPath("$.matchedRuleIds[0]").value(7));
    }

    // ---------- RISK-INT-002 : @Valid 校验（非法命令） ----------

    @Test
    void checkShouldRejectBlankEventId() throws Exception {
        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                { "eventId": "", "scene": "LOGIN", "subject": { "userId": 1 } }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkShouldRejectOversizedEventId() throws Exception {
        String longEventId = "e".repeat(65);
        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                { "eventId": "%s", "scene": "LOGIN", "subject": { "userId": 1 } }
                                """.formatted(longEventId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkShouldRejectNullScene() throws Exception {
        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                { "eventId": "evt-003", "scene": null, "subject": { "userId": 1 } }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkShouldRejectNullSubject() throws Exception {
        mvc.perform(post("/api/v1/internal/risk/check")
                        .contentType("application/json")
                        .content("""
                                { "eventId": "evt-004", "scene": "LOGIN", "subject": null }
                                """))
                .andExpect(status().isBadRequest());
    }

    // ---------- RISK-INT-003 : 快照视图 ----------

    @Test
    void snapshotShouldReturnSnapshotView() throws Exception {
        when(snapshotManager.current()).thenAnswer(invocation -> {
            com.xy.lucky.risk.domain.RuleSnapshot snapshot = mock(com.xy.lucky.risk.domain.RuleSnapshot.class);
            when(snapshot.view()).thenReturn(new RiskSnapshotView(3L, 1750000000000L, 10, 2, 4, 5, 1));
            return snapshot;
        });

        mvc.perform(get("/api/v1/internal/risk/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.rateRuleCount").value(10))
                .andExpect(jsonPath("$.featureRuleCount").value(2))
                .andExpect(jsonPath("$.ipRuleCount").value(4))
                .andExpect(jsonPath("$.profileCount").value(5))
                .andExpect(jsonPath("$.punishmentCount").value(1));
    }
}
