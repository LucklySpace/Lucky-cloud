package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.sticker.StickerRespVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.domain.mapper.StickerVoMapper;
import com.xy.lucky.business.exception.StickerException;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImStickerPackDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImUserStickerPackDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 使用端可见性门：管理端禁用的表情包不可查详情、不可收藏（与「不存在」同码）。
 */
class StickerServiceVisibilityTest {

    private ImStickerPackDubboService packDubbo;
    private ImStickerDubboService stickerDubbo;
    private ImUserStickerPackDubboService userPackDubbo;
    private StickerRedisCache cache;
    private StickerVoMapper mapper;
    private LockExecutor lockExecutor;
    private StickerService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        packDubbo = mock(ImStickerPackDubboService.class);
        stickerDubbo = mock(ImStickerDubboService.class);
        userPackDubbo = mock(ImUserStickerPackDubboService.class);
        cache = mock(StickerRedisCache.class);
        mapper = mock(StickerVoMapper.class);
        lockExecutor = mock(LockExecutor.class);
        service = new StickerService(mapper, cache, lockExecutor);
        ReflectionTestUtils.setField(service, "stickerPackDubboService", packDubbo);
        ReflectionTestUtils.setField(service, "stickerDubboService", stickerDubbo);
        ReflectionTestUtils.setField(service, "userStickerPackDubboService", userPackDubbo);
        doAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get()).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    @Test
    void getPackIdShouldRejectDisabledPack() {
        when(packDubbo.findById("p1")).thenReturn(StickerPackPo.builder().id("p1").enabled(false).build());

        assertThatThrownBy(() -> service.getPackId("p1")).isInstanceOf(StickerException.class);
        verify(stickerDubbo, never()).findByPackIdOrderBySort(anyString());
    }

    @Test
    void getPackIdShouldReturnEnabledPack() {
        when(packDubbo.findById("p1")).thenReturn(StickerPackPo.builder().id("p1").enabled(true).build());
        when(mapper.toRespVo(any())).thenReturn(new StickerRespVo());
        when(cache.getPackItems("p1")).thenReturn(List.of());

        assertThat(service.getPackId("p1")).isNotNull();
    }

    @Test
    void collectPackShouldRejectDisabledOrMissingPack() {
        when(packDubbo.findById("off")).thenReturn(StickerPackPo.builder().id("off").enabled(false).build());
        when(packDubbo.findById("gone")).thenReturn(null);

        assertThatThrownBy(() -> service.collectPack(1L, "off")).isInstanceOf(StickerException.class);
        assertThatThrownBy(() -> service.collectPack(1L, "gone")).isInstanceOf(StickerException.class);
        verify(userPackDubbo, never()).collect(any(), anyString());
    }

    @Test
    void collectPackShouldCollectEnabledPack() {
        when(packDubbo.findById("p1")).thenReturn(StickerPackPo.builder().id("p1").enabled(true).build());
        when(userPackDubbo.countByUser(1L)).thenReturn(0L);
        when(userPackDubbo.collect(1L, "p1")).thenReturn(true);

        assertThat(service.collectPack(1L, "p1")).isTrue();
    }
}
