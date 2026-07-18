package com.xy.lucky.system.function.review.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.review.domain.ImContentReviewTaskPo;
import com.xy.lucky.system.function.review.dto.ContentReviewQuery;
import com.xy.lucky.system.function.review.mapper.ImContentReviewTaskMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContentReviewAdminService {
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
}
