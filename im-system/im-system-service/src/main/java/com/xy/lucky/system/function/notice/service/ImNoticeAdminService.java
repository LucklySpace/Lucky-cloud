package com.xy.lucky.system.function.notice.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImSystemMessagePo;
import com.xy.lucky.domain.po.ImSystemNoticePo;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import com.xy.lucky.system.framework.common.dto.AdminStatusRequest;
import com.xy.lucky.system.function.notice.dto.NoticeQuery;
import com.xy.lucky.system.function.notice.mapper.ImSystemMessageAdminMapper;
import com.xy.lucky.system.function.notice.mapper.ImSystemNoticeAdminMapper;
import com.xy.lucky.system.function.notice.mapper.ImSystemNoticeUserAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ImNoticeAdminService {

    private final ImSystemNoticeAdminMapper noticeMapper;
    private final ImSystemNoticeUserAdminMapper noticeUserMapper;
    private final ImSystemMessageAdminMapper systemMessageMapper;

    public Page<ImSystemNoticePo> pageNotices(NoticeQuery query) {
        QueryWrapper<ImSystemNoticePo> wrapper = new QueryWrapper<ImSystemNoticePo>()
                .eq(query.type() != null, "notice_type", query.type())
                .eq(query.status() != null, "notice_status", query.status())
                .orderByDesc("publish_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "title", "content");
        return AdminPageSupport.page(noticeMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveNotice(ImSystemNoticePo request) {
        return request.getNoticeId() == null ? noticeMapper.insert(request) > 0 : noticeMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateNoticeStatus(AdminStatusRequest request) {
        ImSystemNoticePo po = noticeMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("系统通知不存在");
        }
        po.setNoticeStatus(request.status());
        return noticeMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteNotice(Long noticeId) {
        return noticeMapper.deleteById(noticeId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteNotices(List<Long> noticeIds) {
        return noticeMapper.deleteBatchIds(noticeIds) > 0;
    }

    public Page<ImSystemNoticeUserPo> pageNoticeReceipts(NoticeQuery query) {
        QueryWrapper<ImSystemNoticeUserPo> wrapper = new QueryWrapper<ImSystemNoticeUserPo>()
                .eq(query.noticeId() != null, "notice_id", query.noticeId())
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByDesc("create_time");
        return AdminPageSupport.page(noticeUserMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteNoticeReceipts(List<Long> ids) {
        return noticeUserMapper.deleteBatchIds(ids) > 0;
    }

    public Page<ImSystemMessagePo> pageSystemMessages(NoticeQuery query) {
        QueryWrapper<ImSystemMessagePo> wrapper = new QueryWrapper<ImSystemMessagePo>().orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "message", "extra");
        return AdminPageSupport.page(systemMessageMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveSystemMessage(ImSystemMessagePo request) {
        if (request.getToId() == null || request.getMessage() == null) {
            throw new IllegalArgumentException("接收人和消息内容不能为空");
        }
        if (request.getMessageContentType() == null) {
            request.setMessageContentType(1);
        }
        return request.getMessageId() == null ? systemMessageMapper.insert(request) > 0 : systemMessageMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSystemMessage(Long messageId) {
        return systemMessageMapper.deleteById(messageId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSystemMessages(List<Long> messageIds) {
        return systemMessageMapper.deleteBatchIds(messageIds) > 0;
    }
}
