package com.xy.lucky.business.api.mapper;

import com.xy.lucky.business.api.dto.user.UserCreateDto;
import com.xy.lucky.business.api.dto.user.UserListDto;
import com.xy.lucky.business.api.dto.user.UserUpdateDto;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.business.domain.dto.UserDto;
import com.xy.lucky.business.domain.vo.UserVo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 用户 API 层与领域层 DTO/VO 的装配器。
 */
@Component
public class UserApiMapper {

    /**
     * 将列表查询请求转换为领域 {@link UserDto}。
     *
     * @param request HTTP 请求体
     * @return 领域查询对象
     */
    public UserDto toUserDto(UserListDto request) {
        return new UserDto().setUserId(request.getUserId());
    }

    /**
     * 将创建请求转换为领域 {@link UserDto}。
     */
    public UserDto toUserDto(UserCreateDto request) {
        return new UserDto()
                .setUserId(request.getUserId())
                .setName(request.getName())
                .setAvatar(request.getAvatar())
                .setGender(request.getGender())
                .setBirthday(request.getBirthday())
                .setLocation(request.getLocation())
                .setSelfSignature(request.getSelfSignature());
    }

    /**
     * 将更新请求转换为领域 {@link UserDto}。
     */
    public UserDto toUserDto(UserUpdateDto request) {
        return new UserDto()
                .setUserId(request.getUserId())
                .setName(request.getName())
                .setAvatar(request.getAvatar())
                .setGender(request.getGender())
                .setBirthday(request.getBirthday())
                .setLocation(request.getLocation())
                .setSelfSignature(request.getSelfSignature());
    }

    public UserProfileVo toResponse(UserVo vo) {
        if (vo == null) {
            return new UserProfileVo();
        }
        return new UserProfileVo()
                .setUserId(vo.getUserId())
                .setName(vo.getName())
                .setAvatar(vo.getAvatar())
                .setGender(vo.getGender())
                .setBirthday(vo.getBirthday())
                .setLocation(vo.getLocation())
                .setSelfSignature(vo.getSelfSignature());
    }

    public UserProfileListVo toListResponse(List<UserVo> list) {
        List<UserProfileVo> items = list == null ? List.of() : list.stream().map(this::toResponse).toList();
        return new UserProfileListVo(items);
    }
}
