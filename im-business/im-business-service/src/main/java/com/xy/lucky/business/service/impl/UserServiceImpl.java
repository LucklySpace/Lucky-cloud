package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.user.UserCreateDto;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.business.api.dto.user.UserListDto;
import com.xy.lucky.business.api.dto.user.UserUpdateDto;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.repository.user.UserProfileRepository;
import com.xy.lucky.business.service.UserService;
import com.xy.lucky.domain.po.ImUserDataPo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String LOCK_PREFIX = "lock:user:";
    private static final List<String> EPHEMERAL_AVATAR_PREFIXES = List.of("blob:", "data:");
    private final LockExecutor lockExecutor;
    private final UserProfileRepository userProfileRepository;
    private final UserMapper userMapper;
    private final NotificationCenter notificationCenter;

    @Override
    public UserProfileListVo list(UserListDto request) {
        if (request == null || request.getUserId() == null) {
            return userMapper.toListVo(Collections.emptyList());
        }
        List<UserProfileVo> profiles = Optional.ofNullable(userProfileRepository.findByUserId(request.getUserId()))
                .map(po -> List.of(userMapper.toUserProfileVo(po)))
                .orElse(Collections.emptyList());
        return userMapper.toListVo(profiles);
    }

    @Override
    public UserProfileVo one(Long userId) {
        return Optional.ofNullable(userProfileRepository.findByUserId(userId))
                .map(userMapper::toUserProfileVo)
                .orElseThrow(() -> new MessageException(ResultCode.USER_NOT_FOUND, "用户不存在"));
    }

    @Override
    public UserProfileVo create(UserCreateDto request) {
        ImUserDataPo po = userMapper.toImUserDataPo(request);
        if (!userProfileRepository.create(po)) {
            throw new MessageException(ResultCode.USER_OPERATION_FAILED, "创建用户失败");
        }
        log.info("创建用户成功: userId={}", request.getUserId());
        return userMapper.toUserProfileVo(po);
    }

    @Override
    public Boolean update(UserUpdateDto request) {
        validatePersistableAvatar(request.getAvatar());
        Boolean result = lockExecutor.execute(LOCK_PREFIX + "update:" + request.getUserId(), () -> {
            ImUserDataPo po = userMapper.toImUserDataPo(request);
            if (!userProfileRepository.modify(po)) {
                throw new MessageException(ResultCode.USER_OPERATION_FAILED, "更新用户失败");
            }
            log.info("更新用户成功: userId={}", request.getUserId());
            return true;
        });
        // 落库成功后，广播给本人多端做同步（只推自己、不向好友扇出）。放锁外：通知失败不该回滚资料，
        // 最终一致由客户端下次登录/拉取兜底。
        if (Boolean.TRUE.equals(result)) {
            notifyProfileUpdated(request.getUserId());
        }
        return result;
    }

    /** 本人资料变更 → 只广播给本人其它端（与好友/群备注同属「多端同步族」）。失败只告警。 */
    private void notifyProfileUpdated(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            notificationCenter.notify(String.valueOf(userId),
                    NotificationEvent.of(NotificationEventType.USER_PROFILE_UPDATED)
                            .requestId(userId + ":profile:" + System.currentTimeMillis())
                            .entity("user", String.valueOf(userId))
                            .actor(userId)
                            .target(userId)
                            .build());
        } catch (Exception e) {
            log.warn("个人资料变更广播失败（不影响资料本身）: userId={}, err={}", userId, e.getMessage());
        }
    }

    private void validatePersistableAvatar(String avatar) {
        if (avatar == null || avatar.isBlank()) {
            return;
        }
        String normalized = avatar.trim().toLowerCase();
        boolean ephemeral = EPHEMERAL_AVATAR_PREFIXES.stream().anyMatch(normalized::startsWith);
        if (ephemeral) {
            throw new MessageException(ResultCode.PARAM_ERROR, "头像地址必须为OSS持久化地址");
        }
    }

    @Override
    public Boolean delete(Long userId) {
        return lockExecutor.execute(LOCK_PREFIX + "delete:" + userId, () -> {
            if (!userProfileRepository.removeByUserId(userId)) {
                throw new MessageException(ResultCode.USER_OPERATION_FAILED, "删除用户失败");
            }
            log.info("删除用户成功: userId={}", userId);
            return true;
        });
    }
}
