package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.user.UserUpdateDto;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.repository.user.UserProfileRepository;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private UserProfileRepository userProfileRepository;
    @Mock
    private UserMapper userMapper;

    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(lockExecutor, userProfileRepository, userMapper);
    }

    @Test
    void updateShouldRejectBrowserLocalAvatarUrl() {
        UserUpdateDto request = new UserUpdateDto();
        request.setUserId(10001L);
        request.setAvatar("blob:http://localhost:1420/374fe828-d170-4e7a-972d-46d5dfacc50e");

        assertThrows(MessageException.class, () -> userService.update(request));
        verify(lockExecutor, never()).execute(anyString(), any(Supplier.class));
        verify(userProfileRepository, never()).modify(any());
    }

    @Test
    void updateShouldAcceptPersistedAvatarUrl() {
        UserUpdateDto request = new UserUpdateDto();
        request.setUserId(10001L);
        request.setAvatar("https://oss.example.com/avatar.png");

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
        when(userMapper.toImUserDataPo(request)).thenReturn(new ImUserDataPo().setUserId(10001L));
        when(userProfileRepository.modify(any(ImUserDataPo.class))).thenReturn(true);

        assertDoesNotThrow(() -> userService.update(request));
        verify(userProfileRepository).modify(any(ImUserDataPo.class));
    }
}
