package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.risk.domain.ImReportEvidencePo;
import com.xy.lucky.system.function.risk.domain.ImReportPo;
import com.xy.lucky.system.function.risk.domain.ImRiskAppealPo;
import com.xy.lucky.system.function.risk.domain.ImRiskCasePo;
import com.xy.lucky.system.function.risk.domain.ImRiskPunishmentPo;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.dto.RiskWorkflowQuery;
import com.xy.lucky.system.function.risk.mapper.ImReportEvidenceMapper;
import com.xy.lucky.system.function.risk.mapper.ImReportMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskAppealMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskCaseMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskPunishmentMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import com.xy.lucky.system.function.user.service.UserStatusPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RiskWorkflowAdminService {

    private static final Set<String> CASE_STATUSES = Set.of("PROCESSING", "RESOLVED", "CLOSED");
    private static final Set<String> CASE_VERDICTS = Set.of("VIOLATION", "NO_VIOLATION");
    private static final Set<String> APPEAL_STATUSES = Set.of("APPROVED", "REJECTED");
    /** 需要指定持续时长的限时处置；WARN 与 PERM_BAN 不看时长。 */
    private static final Set<String> TIMED_DISPOSITIONS = Set.of(
            "MUTE", "LIMIT_MESSAGE", "LIMIT_STRANGER", "LIMIT_FRIEND", "LIMIT_GROUP",
            "LIMIT_UPLOAD", "FORCE_VERIFY", "TEMP_BAN");
    private static final short USER_STATUS_DISABLED = 0;

    private final ImRiskCaseMapper caseMapper;
    private final ImReportMapper reportMapper;
    private final ImReportEvidenceMapper evidenceMapper;
    private final ImRiskAppealMapper appealMapper;
    private final ImRiskPunishmentMapper punishmentMapper;
    private final ImUserAdminMapper userMapper;
    private final UserStatusPublisher userStatusPublisher;
    private final ObjectMapper objectMapper;

    public Page<ImRiskCasePo> pageCases(RiskWorkflowQuery query) {
        QueryWrapper<ImRiskCasePo> wrapper = new QueryWrapper<ImRiskCasePo>()
                .eq(query.status() != null, "status", query.status())
                .eq(query.targetType() != null, "target_type", query.targetType())
                .orderByAsc("CASE WHEN status IN ('OPEN','PROCESSING') THEN 0 ELSE 1 END")
                .orderByDesc("priority").orderByAsc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "case_no", "target_id", "resolution");
        return AdminPageSupport.page(caseMapper, wrapper, query);
    }

    public Page<ImReportPo> pageReports(RiskWorkflowQuery query) {
        QueryWrapper<ImReportPo> wrapper = new QueryWrapper<ImReportPo>()
                .eq(query.status() != null, "status", query.status())
                .eq(query.targetType() != null, "target_type", query.targetType())
                .eq(query.caseId() != null, "case_id", query.caseId())
                .eq(query.userId() != null, "reporter_id", query.userId())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "target_id", "description", "reason_code");
        return AdminPageSupport.page(reportMapper, wrapper, query);
    }

    public ImReportEvidencePo evidence(Long reportId) {
        return evidenceMapper.selectOne(new QueryWrapper<ImReportEvidencePo>().eq("report_id", reportId));
    }

    public Page<ImRiskAppealPo> pageAppeals(RiskWorkflowQuery query) {
        QueryWrapper<ImRiskAppealPo> wrapper = new QueryWrapper<ImRiskAppealPo>()
                .eq(query.status() != null, "status", query.status())
                .eq(query.userId() != null, "appellant_id", query.userId())
                .orderByAsc("CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END")
                .orderByAsc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "reason", "review_comment");
        return AdminPageSupport.page(appealMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean handleCase(RiskAdminRequest.HandleCase request) {
        String status = normalize(request.status());
        if (!CASE_STATUSES.contains(status)) {
            throw new IllegalArgumentException("案件状态非法");
        }
        Long operatorId = requireOperator();
        return switch (status) {
            case "PROCESSING" -> claimCase(request.id(), operatorId);
            case "RESOLVED" -> resolveCase(request, operatorId);
            case "CLOSED" -> closeCase(request.id(), operatorId);
            default -> throw new IllegalArgumentException("案件状态非法");
        };
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean reviewAppeal(RiskAdminRequest.ReviewAppeal request) {
        String status = normalize(request.status());
        if (!APPEAL_STATUSES.contains(status)) {
            throw new IllegalArgumentException("申诉复核状态非法");
        }
        String reviewComment = request.reviewComment() == null ? null : request.reviewComment().trim();
        if (reviewComment == null || reviewComment.isBlank()) {
            throw new IllegalArgumentException("申诉复核意见不能为空");
        }
        ImRiskAppealPo appeal = appealMapper.selectById(request.id());
        if (appeal == null || !"PENDING".equals(appeal.getStatus())) {
            throw new IllegalArgumentException("申诉不存在或已复核");
        }
        LocalDateTime now = LocalDateTime.now();
        appeal.setStatus(status);
        appeal.setReviewerId(requireOperator());
        appeal.setReviewComment(reviewComment);
        appeal.setReviewedAt(now);
        appeal.setUpdateTime(now);
        ImRiskPunishmentPo punishment = punishmentMapper.selectById(appeal.getPunishmentId());
        if (punishment == null) {
            throw new IllegalStateException("申诉关联的处罚不存在");
        }
        punishment.setAppealStatus(status);
        punishment.setUpdateTime(now);
        if ("APPROVED".equals(status)) {
            punishment.setStatus((short) 0);
            punishment.setExpireTime(now);
        }
        if (appealMapper.update(appeal, new UpdateWrapper<ImRiskAppealPo>()
                .eq("id", appeal.getId()).eq("status", "PENDING")) != 1) {
            throw new IllegalStateException("申诉已被其他审核员处理");
        }
        if (punishmentMapper.updateById(punishment) != 1) {
            throw new IllegalStateException("处罚状态更新失败");
        }
        return true;
    }

    private boolean claimCase(Long caseId, Long operatorId) {
        LocalDateTime now = LocalDateTime.now();
        ImRiskCasePo update = new ImRiskCasePo();
        update.setStatus("PROCESSING");
        update.setAssigneeId(operatorId);
        update.setUpdateTime(now);
        int affected = caseMapper.update(update, new UpdateWrapper<ImRiskCasePo>()
                .eq("id", caseId).eq("status", "OPEN").isNull("assignee_id"));
        if (affected != 1) {
            throw new IllegalStateException("案件不存在或已被其他审核员认领");
        }
        reportMapper.update(null, new UpdateWrapper<ImReportPo>()
                .eq("case_id", caseId).eq("status", "PENDING")
                .set("status", "PROCESSING").set("update_time", now));
        return true;
    }

    private boolean resolveCase(RiskAdminRequest.HandleCase request, Long operatorId) {
        String verdict = normalize(request.verdict());
        String resolution = request.resolution() == null ? null : request.resolution().trim();
        if (!CASE_VERDICTS.contains(verdict) || resolution == null || resolution.isBlank()) {
            throw new IllegalArgumentException("结案必须填写有效审核结论和处置说明");
        }
        String disposition = normalize(request.disposition());
        boolean dispose = disposition != null && !"NONE".equals(disposition);
        if (dispose && !"VIOLATION".equals(verdict)) {
            throw new IllegalArgumentException("只有违规成立的案件才能附加处置");
        }
        LocalDateTime now = LocalDateTime.now();
        ImRiskCasePo update = new ImRiskCasePo();
        update.setStatus("RESOLVED");
        update.setVerdict(verdict);
        update.setResolution(resolution);
        update.setResolvedAt(now);
        update.setUpdateTime(now);
        // 原子结案闸门：只有当前认领人、且案件仍处于 PROCESSING 才能结案，天然防并发重复处置。
        int affected = caseMapper.update(update, new UpdateWrapper<ImRiskCasePo>()
                .eq("id", request.id()).eq("status", "PROCESSING").eq("assignee_id", operatorId));
        if (affected != 1) {
            throw new IllegalStateException("只能由当前认领人结案，或案件状态已发生变化");
        }
        String reportStatus = "VIOLATION".equals(verdict) ? "RESOLVED" : "REJECTED";
        reportMapper.update(null, new UpdateWrapper<ImReportPo>()
                .eq("case_id", request.id()).in("status", "PENDING", "PROCESSING")
                .set("status", reportStatus).set("update_time", now));
        if (dispose) {
            ImRiskCasePo casePo = caseMapper.selectById(request.id());
            if (casePo == null) {
                throw new IllegalStateException("案件不存在");
            }
            applyDisposition(casePo, disposition, request.durationHours(), resolution, operatorId, now);
        }
        return true;
    }

    /**
     * 结案即处置：为违规者创建一条与案件绑定的处罚，配合调用方触发运行时决策引擎重载后即时生效。
     * 违规者身份从举报固化证据推导（消息取发送者、用户举报取被举报者、群举报取群主）；证据在举报
     * 受理时已快照，撤回消息或改资料都篡改不了定罪依据。永久封禁额外停用账号，复用既有禁用快照链路。
     */
    private void applyDisposition(ImRiskCasePo casePo, String disposition, Integer durationHours,
                                  String resolution, Long operatorId, LocalDateTime now) {
        Long offenderId = resolveOffenderUserId(casePo);
        if (offenderId == null) {
            throw new IllegalArgumentException("无法从案件证据识别违规用户，无法执行处置");
        }
        String action = dispositionAction(disposition);
        LocalDateTime expireTime = dispositionExpireTime(disposition, durationHours, now);
        ImRiskPunishmentPo punishment = new ImRiskPunishmentPo();
        punishment.setUserId(offenderId);
        punishment.setPunishmentType(disposition);
        punishment.setAction(action);
        punishment.setStartTime(now);
        punishment.setExpireTime(expireTime);
        punishment.setReason(resolution);
        punishment.setCaseId(casePo.getId());
        punishment.setOperatorId(operatorId);
        punishment.setEvidence(caseEvidence(casePo));
        punishment.setAppealStatus("NONE");
        punishment.setStatus((short) 1);
        punishment.setCreateTime(now);
        punishment.setUpdateTime(now);
        if (punishmentMapper.insert(punishment) != 1) {
            throw new IllegalStateException("处置写入失败");
        }
        if ("PERM_BAN".equals(disposition)) {
            disableAccount(offenderId);
        }
    }

    private static String dispositionAction(String disposition) {
        return switch (disposition) {
            case "WARN" -> "RECORD";
            case "FORCE_VERIFY" -> "CHALLENGE";
            case "TEMP_BAN", "PERM_BAN" -> "BAN";
            default -> "REJECT"; // MUTE / LIMIT_*：命中场景直接拒绝
        };
    }

    private static LocalDateTime dispositionExpireTime(String disposition, Integer durationHours, LocalDateTime now) {
        if (!TIMED_DISPOSITIONS.contains(disposition)) {
            return null; // WARN 一次性告警、PERM_BAN 永久，均无到期
        }
        if (durationHours == null || durationHours <= 0) {
            throw new IllegalArgumentException("限时处置必须指定大于 0 的持续小时数");
        }
        return now.plusHours(durationHours);
    }

    private Long resolveOffenderUserId(ImRiskCasePo casePo) {
        return switch (casePo.getTargetType()) {
            case "USER" -> parseLong(casePo.getTargetId());
            case "PRIVATE_MESSAGE", "GROUP_MESSAGE" -> evidenceLong(casePo.getId(), "fromId");
            case "GROUP" -> evidenceLong(casePo.getId(), "ownerId");
            default -> null;
        };
    }

    private Long evidenceLong(Long caseId, String field) {
        ImReportPo report = reportMapper.selectOne(new QueryWrapper<ImReportPo>()
                .eq("case_id", caseId).orderByAsc("id").last("LIMIT 1"));
        if (report == null) {
            return null;
        }
        ImReportEvidencePo evidencePo = evidenceMapper.selectOne(
                new QueryWrapper<ImReportEvidencePo>().eq("report_id", report.getId()));
        if (evidencePo == null || evidencePo.getSnapshot() == null) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(evidencePo.getSnapshot()).path(field);
            if (node.isNumber()) {
                return node.asLong();
            }
            return node.isTextual() ? parseLong(node.asText()) : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private String caseEvidence(ImRiskCasePo casePo) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "caseId", casePo.getId(),
                    "caseNo", casePo.getCaseNo(),
                    "targetType", casePo.getTargetType(),
                    "targetId", casePo.getTargetId()));
        } catch (RuntimeException exception) {
            return "{}";
        }
    }

    /** 永久封禁同时停用账号：复用既有「用户禁用」快照链路，im-message / im-live 侧即时拦截。 */
    private void disableAccount(Long userId) {
        ImUserPo user = userMapper.selectById(userId);
        if (user == null || (user.getUserStatus() != null && user.getUserStatus() == USER_STATUS_DISABLED)) {
            return;
        }
        user.setUserStatus(USER_STATUS_DISABLED);
        userMapper.updateById(user);
        userStatusPublisher.republishAfterCommit(userId);
    }

    private static Long parseLong(String value) {
        try {
            return value == null ? null : Long.parseLong(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean closeCase(Long caseId, Long operatorId) {
        ImRiskCasePo update = new ImRiskCasePo();
        update.setStatus("CLOSED");
        update.setUpdateTime(LocalDateTime.now());
        if (caseMapper.update(update, new UpdateWrapper<ImRiskCasePo>()
                .eq("id", caseId).eq("status", "RESOLVED").eq("assignee_id", operatorId)) != 1) {
            throw new IllegalStateException("只能由当前处理人关闭已结案案件");
        }
        return true;
    }

    private static Long requireOperator() {
        Long operatorId = AdminSecurityContext.userId();
        if (operatorId == null) {
            throw new IllegalStateException("无法识别当前审核员");
        }
        return operatorId;
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }
}
