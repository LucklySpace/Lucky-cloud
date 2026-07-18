package com.xy.lucky.system.function.user.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImAuthTokenPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.system.framework.common.dto.AdminActionRequest;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.user.dto.ImUserPageQuery;
import com.xy.lucky.system.function.user.dto.ImUserStatusRequest;
import com.xy.lucky.system.function.user.dto.UserSecurityQuery;
import com.xy.lucky.system.function.user.mapper.ImAuthTokenAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserDataAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ImAdminService {

    private final ImUserAdminMapper imUserAdminMapper;
    private final ImUserDataAdminMapper imUserDataAdminMapper;
    private final ImAuthTokenAdminMapper imAuthTokenAdminMapper;
    private final UserStatusPublisher userStatusPublisher;

    public Page<ImUserPo> pageUsers(ImUserPageQuery query) {
        return imUserAdminMapper.selectPage(new Page<>(query.current(), query.size()), imUserQuery(query));
    }

    private LambdaQueryWrapper<ImUserPo> imUserQuery(ImUserPageQuery query) {
        return new LambdaQueryWrapper<ImUserPo>()
                .eq(query.status() != null, ImUserPo::getUserStatus, query.status())
                .and(StringUtils.hasText(query.keyword()), q -> q
                        .like(ImUserPo::getUserName, query.keyword())
                        .or()
                        .like(ImUserPo::getMobile, query.keyword())
                        .or()
                        .like(ImUserPo::getEmail, query.keyword()))
                .orderByDesc(ImUserPo::getCreateTime);
    }

    public ImUserPo getUser(Long userId) {
        return imUserAdminMapper.selectById(userId);
    }

    public List<LookupOption> lookupUsers(String keyword) {
        LambdaQueryWrapper<ImUserPo> wrapper = new LambdaQueryWrapper<ImUserPo>()
                .select(ImUserPo::getUserId, ImUserPo::getUserName, ImUserPo::getMobile)
                .orderByDesc(ImUserPo::getCreateTime)
                .last("LIMIT 20");
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> {
                if (keyword.matches("\\d+")) {
                    q.eq(ImUserPo::getUserId, Long.valueOf(keyword)).or();
                }
                q.like(ImUserPo::getUserName, keyword)
                        .or()
                        .like(ImUserPo::getMobile, keyword)
                        .or()
                        .like(ImUserPo::getEmail, keyword);
            });
        }
        return imUserAdminMapper.selectList(wrapper).stream()
                .map(user -> new LookupOption(user.getUserId(), formatUserOption(user)))
                .toList();
    }

    /** 按 ID 批量取用户名（去重、限量），供表格 id→用户名 映射；不存在的 id 不返回。 */
    public List<LookupOption> namesByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> distinct = ids.stream().filter(java.util.Objects::nonNull).distinct().limit(500).toList();
        if (distinct.isEmpty()) {
            return List.of();
        }
        return imUserAdminMapper.selectList(new LambdaQueryWrapper<ImUserPo>()
                        .select(ImUserPo::getUserId, ImUserPo::getUserName)
                        .in(ImUserPo::getUserId, distinct))
                .stream()
                .map(user -> new LookupOption(user.getUserId(),
                        StringUtils.hasText(user.getUserName()) ? user.getUserName() : "未命名用户"))
                .toList();
    }

    private String formatUserOption(ImUserPo user) {
        String name = StringUtils.hasText(user.getUserName()) ? user.getUserName() : "未命名用户";
        String mobile = StringUtils.hasText(user.getMobile()) ? " / " + maskMobile(user.getMobile()) : "";
        return name + mobile + " (" + user.getUserId() + ")";
    }

    private String maskMobile(String value) {
        if (value == null || value.length() < 7) {
            return value;
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    public ImUserDataPo getUserData(Long userId) {
        return imUserDataAdminMapper.selectById(userId);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUser(ImUserPo request) {
        boolean ok = request.getUserId() == null || imUserAdminMapper.selectById(request.getUserId()) == null
                ? imUserAdminMapper.insert(request) > 0
                : imUserAdminMapper.updateById(request) > 0;
        userStatusPublisher.republishAfterCommit(request.getUserId());
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateUserStatus(ImUserStatusRequest request) {
        ImUserPo po = imUserAdminMapper.selectById(request.userId());
        if (po == null) {
            throw new IllegalArgumentException("IM 用户不存在");
        }
        po.setUserStatus(request.status());
        boolean ok = imUserAdminMapper.updateById(po) > 0;
        userStatusPublisher.republishAfterCommit(request.userId());
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUser(Long userId) {
        boolean ok = imUserAdminMapper.deleteById(userId) > 0;
        userStatusPublisher.republishAfterCommit(userId);
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUserData(ImUserDataPo request) {
        if (request.getUserId() == null) {
            throw new IllegalArgumentException("用户 ID 不能为空");
        }
        return imUserDataAdminMapper.selectById(request.getUserId()) == null
                ? imUserDataAdminMapper.insert(request) > 0
                : imUserDataAdminMapper.updateById(request) > 0;
    }

    public Page<ImAuthTokenPo> pageTokens(UserSecurityQuery query) {
        QueryWrapper<ImAuthTokenPo> wrapper = new QueryWrapper<ImAuthTokenPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.deviceId() != null, "device_id", query.deviceId())
                .eq(StringUtils.hasText(query.clientIp()), "client_ip", query.clientIp())
                .isNull(Boolean.FALSE.equals(query.revoked()), "revoked_at")
                .isNotNull(Boolean.TRUE.equals(query.revoked()), "revoked_at")
                .orderByDesc("issued_at");
        return AdminPageSupport.page(imAuthTokenAdminMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean revokeToken(AdminActionRequest request) {
        ImAuthTokenPo po = imAuthTokenAdminMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("令牌不存在");
        }
        po.setRevokedAt(LocalDateTime.now());
        po.setRevokeReason(request.remark());
        return imAuthTokenAdminMapper.updateById(po) > 0;
    }
}
