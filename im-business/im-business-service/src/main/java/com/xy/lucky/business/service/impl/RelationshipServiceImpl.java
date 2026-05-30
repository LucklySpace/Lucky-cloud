package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.FriendDto;
import com.xy.lucky.business.domain.dto.FriendRequestDto;
import com.xy.lucky.business.domain.mapper.UserDataBeanMapper;
import com.xy.lucky.business.domain.vo.FriendVo;
import com.xy.lucky.business.domain.vo.FriendshipRequestVo;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.RelationshipService;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 关系服务实现，负责好友列表、群列表与好友申请等查询写入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RelationshipServiceImpl implements RelationshipService {

    private static final String LOCK_PREFIX = "lock:relationship:";

    private final LockExecutor lockExecutor;
    private final UserDataBeanMapper userDataBeanMapper;
    private final GroupViewAssembler groupViewAssembler;
    private final LeafIdGenerator leafIdGenerator;
    private final FriendshipRelationRepository friendshipRelationRepository;

    @Override
    public List<?> contacts(Long userId, Long sequence) {
        return lockExecutor.execute(LOCK_PREFIX + "contacts:" + userId, () -> {
            List<ImFriendshipPo> relations = friendshipRelationRepository.listFriendships(userId, sequence);
            if (CollectionUtils.isEmpty(relations)) {
                return Collections.emptyList();
            }
            List<Long> friendIds = relations.stream()
                    .map(ImFriendshipPo::getFriendId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (CollectionUtils.isEmpty(friendIds)) {
                return Collections.emptyList();
            }
            Map<Long, ImUserDataPo> userMap = Optional.ofNullable(friendshipRelationRepository.listUserDataByIds(friendIds))
                    .orElseGet(Collections::emptyList)
                    .stream()
                    .filter(Objects::nonNull)
                    .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));

            return relations.stream()
                    .map(rel -> {
                        ImUserDataPo user = userMap.get(rel.getFriendId());
                        if (user == null) return null;
                        FriendVo vo = userDataBeanMapper.toFriendVo(user);
                        vo.setUserId(userId).setFriendId(rel.getFriendId());
                        vo.setFlag(1);
                        return vo;
                    })
                    .filter(Objects::nonNull)
                    .toList();
        });
    }

    @Override
    public List<?> groups(Long userId) {
        return lockExecutor.execute(LOCK_PREFIX + "groups:" + userId, () -> {
            List<ImGroupPo> groups = friendshipRelationRepository.listGroupsByUser(userId);
            if (CollectionUtils.isEmpty(groups)) {
                return Collections.emptyList();
            }
            return groups.stream()
                    .filter(Objects::nonNull)
                    .map(groupViewAssembler::toGroupVo)
                    .toList();
        });
    }

    @Override
    public List<?> newFriends(Long userId) {
        return lockExecutor.execute(LOCK_PREFIX + "newFriends:" + userId, () -> {
            List<ImFriendshipRequestPo> requests = friendshipRelationRepository.listFriendshipRequests(userId, null);
            if (CollectionUtils.isEmpty(requests)) {
                return Collections.emptyList();
            }
            List<Long> fromIds = requests.stream()
                    .map(ImFriendshipRequestPo::getUserId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            Map<Long, ImUserDataPo> userMap = Optional.ofNullable(friendshipRelationRepository.listUserDataByIds(fromIds))
                    .orElseGet(Collections::emptyList)
                    .stream()
                    .filter(Objects::nonNull)
                    .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));

            return requests.stream()
                    .map(req -> {
                        FriendshipRequestVo vo = new FriendshipRequestVo();
                        vo.setId(req.getApplyId());
                        vo.setFromId(req.getUserId());
                        vo.setToId(req.getTargetId());
                        vo.setMessage(req.getApplyReason());
                        vo.setApproveStatus(req.getStatus() != null ? req.getStatus().intValue() : null);
                        ImUserDataPo user = userMap.get(req.getUserId());
                        if (user != null) {
                            vo.setName(user.getNickname());
                            vo.setAvatar(user.getAvatar());
                        }
                        return vo;
                    })
                    .toList();
        });
    }

    @Override
    public FriendVo getFriendInfo(FriendDto dto) {
        Long ownerId = dto.getFromId();
        Long toId = dto.getToId();
        ImUserDataPo userData = friendshipRelationRepository.findUserData(toId);
        if (userData == null) {
            throw new MessageException("用户不存在");
        }
        FriendVo vo = userDataBeanMapper.toFriendVo(userData);
        vo.setUserId(ownerId).setFriendId(toId);
        vo.setFlag(friendshipRelationRepository.findFriendship(ownerId, toId) != null ? 1 : 0);
        return vo;
    }

    @Override
    public List<?> getFriendInfoList(FriendDto dto) {
        String keyword = Optional.ofNullable(dto.getKeyword()).orElse("").trim();
        if (keyword.isEmpty()) {
            return Collections.emptyList();
        }
        return Optional.ofNullable(friendshipRelationRepository.searchUserDataByKeyword(keyword))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .map(userDataBeanMapper::toFriendVo)
                .toList();
    }

    @Override
    public String addFriend(FriendRequestDto dto) {
        String lockKey = LOCK_PREFIX + "add:" + dto.getFromId() + ":" + dto.getToId();
        return lockExecutor.execute(lockKey, () -> {
            Long applyId = leafIdGenerator.nextLong(IdGeneratorConstant.friend_apply_id);
            ImFriendshipRequestPo request = new ImFriendshipRequestPo()
                    .setId(leafIdGenerator.nextLong(IdGeneratorConstant.friendship_request_id))
                    .setApplyId(applyId)
                    .setUserId(dto.getFromId())
                    .setTargetId(dto.getToId())
                    .setApplyReason(dto.getMessage())
                    .setStatus((short) 0)
                    .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(7));
            if (!friendshipRelationRepository.createFriendshipRequest(request)) {
                throw new MessageException("添加好友请求失败");
            }
            return String.valueOf(applyId);
        });
    }

    @Override
    public void approveFriend(FriendRequestDto dto) {
        String lockKey = LOCK_PREFIX + "approve:" + dto.getId();
        lockExecutor.execute(lockKey, () -> {
            ImFriendshipRequestPo request = Optional.ofNullable(friendshipRelationRepository.findFriendshipRequestByPrimaryKey(dto.getId()))
                    .orElseThrow(() -> new MessageException("好友请求不存在"));
            Short status = dto.getApproveStatus() == null ? null : dto.getApproveStatus().shortValue();
            if (status != null && status == 1) {
                createBidirectionalFriendship(request.getUserId(), request.getTargetId());
            }
            friendshipRelationRepository.modifyFriendshipRequestStatus(dto.getId(), status);
        });
    }

    @Override
    public void delFriend(FriendDto dto) {
        String lockKey = LOCK_PREFIX + "delete:" + dto.getFromId() + ":" + dto.getToId();
        lockExecutor.execute(lockKey, () -> {
            friendshipRelationRepository.removeFriendship(dto.getFromId(), dto.getToId());
            friendshipRelationRepository.removeFriendship(dto.getToId(), dto.getFromId());
        });
    }

    @Override
    public Boolean updateFriendRemark(FriendDto friendDto) {
        throw new MessageException("不支持修改好友备注");
    }

    private void createBidirectionalFriendship(Long userId, Long friendId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImFriendshipPo a = new ImFriendshipPo()
                .setId(leafIdGenerator.nextLong(IdGeneratorConstant.friendship_id))
                .setUserId(userId)
                .setFriendId(friendId)
                .setRelationStatus((short) 1)
                .setFriendSinceTime(now);
        ImFriendshipPo b = new ImFriendshipPo()
                .setId(leafIdGenerator.nextLong(IdGeneratorConstant.friendship_id))
                .setUserId(friendId)
                .setFriendId(userId)
                .setRelationStatus((short) 1)
                .setFriendSinceTime(now);
        friendshipRelationRepository.createFriendship(a);
        friendshipRelationRepository.createFriendship(b);
    }
}
