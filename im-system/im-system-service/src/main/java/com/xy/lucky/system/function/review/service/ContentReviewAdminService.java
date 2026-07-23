package com.xy.lucky.system.function.review.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.review.domain.ImContentReviewTaskPo;
import com.xy.lucky.system.function.review.dto.ContentReviewQuery;
import com.xy.lucky.system.function.review.mapper.ImContentReviewTaskMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContentReviewAdminService {
    private static final Set<Short> REVIEW_TYPES = Set.of((short) 1, (short) 2, (short) 3, (short) 4);
    private static final Set<Short> CONTENT_TYPES = Set.of((short) 1, (short) 2, (short) 3, (short) 4, (short) 5);
    private static final Set<Short> RISK_LEVELS = Set.of((short) 0, (short) 1, (short) 2, (short) 3, (short) 4);
    private static final Set<Short> REVIEW_STATUSES = Set.of((short) 0, (short) 1, (short) 2, (short) 3);
    private static final Set<Short> ACTION_TYPES = Set.of((short) 0, (short) 1, (short) 2, (short) 3, (short) 4, (short) 5);

    private final ImContentReviewTaskMapper taskMapper;

    public Page<ImContentReviewTaskPo> pageTasks(ContentReviewQuery query) {
        QueryWrapper<ImContentReviewTaskPo> wrapper = new QueryWrapper<ImContentReviewTaskPo>()
                .eq("deleted", false)
                .eq(query.reviewType() != null, "review_type", query.reviewType())
                .eq(query.contentType() != null, "content_type", query.contentType())
                .eq(query.reviewStatus() != null, "review_status", query.reviewStatus())
                .eq(query.riskLevel() != null, "risk_level", query.riskLevel())
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "biz_type", "content_summary", "remark");
        return AdminPageSupport.page(taskMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveTask(ImContentReviewTaskPo request) {
        validateTask(request);
        LocalDateTime now = LocalDateTime.now();
        request.setUpdateTime(now);
        if (request.getId() == null) {
            request.setCreateTime(now);
            request.setDeleted(false);
            return taskMapper.insert(request) > 0;
        }
        if (request.getReviewStatus() != null && request.getReviewStatus() > 0 && request.getReviewedAt() == null) {
            request.setReviewedAt(now);
        }
        return taskMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTask(Long id) {
        ImContentReviewTaskPo po = taskMapper.selectById(id);
        if (po == null) return false;
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return taskMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteTasks(List<Long> ids) {
        List<ImContentReviewTaskPo> records = taskMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            taskMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    private void validateTask(ImContentReviewTaskPo task) {
        if (task == null) {
            throw new IllegalArgumentException("审核任务不能为空");
        }
        validateCode(task.getReviewType(), REVIEW_TYPES, "审核类型");
        validateCode(task.getContentType(), CONTENT_TYPES, "内容类型");
        validateCode(task.getRiskLevel(), RISK_LEVELS, "风险等级");
        validateCode(task.getReviewStatus(), REVIEW_STATUSES, "审核状态");
        validateCode(task.getActionType(), ACTION_TYPES, "处置动作");
    }

    private void validateCode(Short value, Set<Short> supported, String fieldName) {
        if (value != null && !supported.contains(value)) {
            throw new IllegalArgumentException(fieldName + "不支持");
        }
    }
}
