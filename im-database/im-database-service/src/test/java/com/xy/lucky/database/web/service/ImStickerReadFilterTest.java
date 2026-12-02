package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.database.web.mapper.ImStickerMapper;
import com.xy.lucky.database.web.mapper.ImStickerPackMapper;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 使用端读路径统一只见 enabled=true 的包：包列表/包批量/包内条目/条目批量四条路径。
 */
class ImStickerReadFilterTest {

    private ImStickerPackMapper packMapper;
    private ImStickerMapper stickerMapper;
    private ImStickerPackService packService;
    private ImStickerService stickerService;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(StickerPackPo.class, StickerPo.class);
    }

    @BeforeEach
    void setUp() {
        packMapper = mock(ImStickerPackMapper.class);
        stickerMapper = mock(ImStickerMapper.class);
        packService = new ImStickerPackService(packMapper);
        ReflectionTestUtils.setField(packService, "baseMapper", packMapper);
        stickerService = new ImStickerService(stickerMapper, packMapper);
        ReflectionTestUtils.setField(stickerService, "baseMapper", stickerMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void packListShouldFilterEnabledAndOrderByHeat() {
        when(packMapper.selectList(any())).thenReturn(List.of());
        packService.findAllOrderByHeatDesc();

        ArgumentCaptor<LambdaQueryWrapper<StickerPackPo>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(packMapper).selectList(captor.capture());
        assertThat(MybatisPlusTestSupport.renderedSql(captor.getValue()))
                .contains("enabled = true").contains("ORDER BY heat DESC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void packFindByIdsShouldFilterEnabled() {
        when(packMapper.selectList(any())).thenReturn(List.of());
        packService.findByIds(List.of("p1", "p2"));

        ArgumentCaptor<LambdaQueryWrapper<StickerPackPo>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(packMapper).selectList(captor.capture());
        assertThat(MybatisPlusTestSupport.renderedSql(captor.getValue())).contains("id IN").contains("enabled = true");
        assertThat(packService.findByIds(List.of())).isEmpty();
    }

    @Test
    void stickersOfDisabledPackShouldBeInvisible() {
        when(packMapper.selectList(any())).thenReturn(List.of()); // 该包未启用（enabled 过滤后为空）

        assertThat(stickerService.findByPackIdOrderBySort("p1")).isEmpty();
        verify(stickerMapper, never()).selectList(any());
    }

    @Test
    void stickersOfEnabledPackShouldBeReturnedInSortOrder() {
        when(packMapper.selectList(any())).thenReturn(List.of(StickerPackPo.builder().id("p1").build()));
        when(stickerMapper.selectList(any())).thenReturn(List.of(StickerPo.builder().id("s1").packId("p1").build()));

        assertThat(stickerService.findByPackIdOrderBySort("p1")).extracting(StickerPo::getId).containsExactly("s1");
    }

    @Test
    void findByIdsShouldDropItemsWhosePackDisabled() {
        when(stickerMapper.selectByIds(anyCollection())).thenReturn(List.of(
                StickerPo.builder().id("s1").packId("p-on").build(),
                StickerPo.builder().id("s2").packId("p-off").build()));
        when(packMapper.selectList(any())).thenReturn(List.of(StickerPackPo.builder().id("p-on").build()));

        assertThat(stickerService.findByIds(List.of("s1", "s2"))).extracting(StickerPo::getId).containsExactly("s1");
    }
}
