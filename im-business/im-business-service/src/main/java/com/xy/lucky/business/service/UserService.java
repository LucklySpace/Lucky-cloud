package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.user.UserCreateDto;
import com.xy.lucky.business.api.dto.user.UserListDto;
import com.xy.lucky.business.api.dto.user.UserUpdateDto;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;

public interface UserService {

    UserProfileListVo list(UserListDto request);

    UserProfileVo one(Long userId);

    UserProfileVo create(UserCreateDto request);

    Boolean update(UserUpdateDto request);

    Boolean delete(Long userId);
}
