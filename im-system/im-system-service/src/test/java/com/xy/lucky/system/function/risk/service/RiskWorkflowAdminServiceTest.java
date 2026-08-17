package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.function.risk.domain.ImRiskAppealPo;
import com.xy.lucky.system.function.risk.domain.ImRiskCasePo;
import com.xy.lucky.system.function.risk.domain.ImRiskPunishmentPo;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.mapper.ImReportEvidenceMapper;
import com.xy.lucky.system.function.risk.mapper.ImReportMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskAppealMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskCaseMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskPunishmentMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import com.xy.lucky.system.function.user.service.UserStatusPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RiskWorkflowAdminServiceTest {

    private ImRiskCaseMapper caseMapper;
    private ImReportMapper reportMapper;
    private ImRiskAppealMapper appealMapper;
    private ImRiskPunishmentMapper punishmentMapper;
    private ImUserAdminMapper userMapper;
    private UserStatusPublisher userStatusPublisher;
    private RiskWorkflowAdminService service;

    @BeforeEach
    void setUp() {
        caseMapper = mock(ImRiskCaseMapper.class);
        reportMapper = mock(ImReportMapper.class);
        appealMapper = mock(ImRiskAppealMapper.class);
        punishmentMapper = mock(ImRiskPunishmentMapper.class);
        userMapper = mock(ImUserAdminMapper.class);
        userStatusPublisher = mock(UserStatusPublisher.class);
        service = new RiskWorkflowAdminService(caseMapper, reportMapper, mock(ImReportEvidenceMapper.class),
                appealMapper, punishmentMapper, userMapper, userStatusPublisher, JsonMapper.builder().build());
        AdminSecurityContext.set(new AdminSecurityContext.AdminPrincipal(99L, 1));
    }

    @AfterEach
    void tearDown() {
        AdminSecurityContext.clear();
    }

    @Test
    void claimUsesAtomicOpenToProcessingTransition() {
        when(caseMapper.update(any(ImRiskCasePo.class), any(Wrapper.class))).thenReturn(1);

        boolean handled = service.handleCase(new RiskAdminRequest.HandleCase(10L, "PROCESSING", null, null, null, null));

        assertThat(handled).isTrue();
        verify(reportMapper).update(any(), any(Wrapper.class));
    }

    @Test
    void resolveRejectsConcurrentOrForeignAssignee() {
        when(caseMapper.update(any(ImRiskCasePo.class), any(Wrapper.class))).thenReturn(0);

        assertThatThrownBy(() -> service.handleCase(
                new RiskAdminRequest.HandleCase(10L, "RESOLVED", "VIOLATION", "证据确认违规", null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("当前认领人");
    }

    @Test
    void resolveWithDispositionCreatesCaseLinkedPunishment() {
        when(caseMapper.update(any(ImRiskCasePo.class), any(Wrapper.class))).thenReturn(1);
        ImRiskCasePo casePo = new ImRiskCasePo();
        casePo.setId(10L);
        casePo.setCaseNo("case-x");
        casePo.setTargetType("USER");
        casePo.setTargetId("777");
        when(caseMapper.selectById(10L)).thenReturn(casePo);
        when(punishmentMapper.insert(any(ImRiskPunishmentPo.class))).thenReturn(1);

        boolean handled = service.handleCase(new RiskAdminRequest.HandleCase(
                10L, "RESOLVED", "VIOLATION", "确认恶意骚扰", "TEMP_BAN", 72));

        assertThat(handled).isTrue();
        ArgumentCaptor<ImRiskPunishmentPo> captor = ArgumentCaptor.forClass(ImRiskPunishmentPo.class);
        verify(punishmentMapper).insert(captor.capture());
        ImRiskPunishmentPo saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(777L);
        assertThat(saved.getPunishmentType()).isEqualTo("TEMP_BAN");
        assertThat(saved.getAction()).isEqualTo("BAN");
        assertThat(saved.getCaseId()).isEqualTo(10L);
        assertThat(saved.getExpireTime()).isNotNull();
    }

    @Test
    void timedDispositionRequiresDuration() {
        when(caseMapper.update(any(ImRiskCasePo.class), any(Wrapper.class))).thenReturn(1);
        ImRiskCasePo casePo = new ImRiskCasePo();
        casePo.setId(10L);
        casePo.setCaseNo("case-x");
        casePo.setTargetType("USER");
        casePo.setTargetId("5");
        when(caseMapper.selectById(10L)).thenReturn(casePo);

        assertThatThrownBy(() -> service.handleCase(new RiskAdminRequest.HandleCase(
                10L, "RESOLVED", "VIOLATION", "确认违规", "MUTE", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("持续");
    }

    @Test
    void dispositionRejectedForNonViolationVerdict() {
        assertThatThrownBy(() -> service.handleCase(new RiskAdminRequest.HandleCase(
                10L, "RESOLVED", "NO_VIOLATION", "举报不成立", "MUTE", 24)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("违规成立");
    }

    @Test
    void appealRequiresReviewCommentAndUpdatesPunishment() {
        assertThatThrownBy(() -> service.reviewAppeal(
                new RiskAdminRequest.ReviewAppeal(1L, "APPROVED", " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("复核意见");

        ImRiskAppealPo appeal = new ImRiskAppealPo();
        appeal.setId(1L);
        appeal.setPunishmentId(2L);
        appeal.setStatus("PENDING");
        ImRiskPunishmentPo punishment = new ImRiskPunishmentPo();
        punishment.setId(2L);
        when(appealMapper.selectById(1L)).thenReturn(appeal);
        when(punishmentMapper.selectById(2L)).thenReturn(punishment);
        when(appealMapper.update(any(ImRiskAppealPo.class), any(Wrapper.class))).thenReturn(1);
        when(punishmentMapper.updateById(any(ImRiskPunishmentPo.class))).thenReturn(1);

        assertThat(service.reviewAppeal(new RiskAdminRequest.ReviewAppeal(1L, "APPROVED", "证据不足")))
                .isTrue();
        assertThat(punishment.getStatus()).isZero();
    }
}
