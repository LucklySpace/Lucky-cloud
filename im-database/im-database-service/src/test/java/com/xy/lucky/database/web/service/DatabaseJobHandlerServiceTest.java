package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.xy.lucky.database.web.mapper.ImOfflineMessagePoMapper;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collection;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 过期离线消息清理执行器:PostgreSQL 无 {@code DELETE ... LIMIT},必须走「查 id 批 → 按 id 批删」;
 * 满批继续、欠批即止;参数校验拒绝 retainDays<1。
 */
class DatabaseJobHandlerServiceTest {

    private ImOfflineMessagePoMapper mapper;
    private DatabaseJobHandlerService service;

    /** 纯单测无 Spring 容器,Lambda 条件构造器依赖的 TableInfo 缓存须手动注册。 */
    @BeforeAll
    static void initMybatisPlusLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ImOfflineMessagePo.class);
    }

    @BeforeEach
    void setUp() {
        mapper = mock(ImOfflineMessagePoMapper.class);
        service = new DatabaseJobHandlerService(mapper);
    }

    private static List<ImOfflineMessagePo> rows(long from, int count) {
        return LongStream.range(from, from + count)
                .mapToObj(id -> new ImOfflineMessagePo().setId(id))
                .toList();
    }

    @Test
    void deletesByIdBatchesUntilShortBatch() {
        when(mapper.selectList(any(Wrapper.class)))
                .thenReturn(rows(1, DatabaseJobHandlerService.DELETE_BATCH))
                .thenReturn(rows(10_001, 3));
        when(mapper.deleteBatchIds(anyCollection())).thenAnswer(inv -> ((Collection<?>) inv.getArgument(0)).size());

        String summary = service.execute("cleanExpiredOfflineMessages", "{\"retainDays\":7}");

        assertThat(summary).contains(String.valueOf(DatabaseJobHandlerService.DELETE_BATCH + 3)).contains("retainDays=7");
        verify(mapper, times(2)).selectList(any(Wrapper.class));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(mapper, times(2)).deleteBatchIds(ids.capture());
        assertThat(ids.getAllValues().get(0)).hasSize(DatabaseJobHandlerService.DELETE_BATCH);
        assertThat(ids.getAllValues().get(1)).containsExactly(10_001L, 10_002L, 10_003L);
        verify(mapper, never()).delete(any(Wrapper.class)); // 不再走 DELETE ... LIMIT
    }

    /** 查询走 select(id) + limit + 按 id 排序,谓词含 expire_time 与 created_time 两条件。 */
    @Test
    void queryOnlySelectsIdsWithLimit() {
        when(mapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        String summary = service.execute("cleanExpiredOfflineMessages", null);

        assertThat(summary).contains("0 条").contains("retainDays=30");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<ImOfflineMessagePo>> wrapper = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(mapper).selectList(wrapper.capture());
        LambdaQueryWrapper<ImOfflineMessagePo> w = wrapper.getValue();
        assertThat(w.getSqlSelect()).isEqualTo("id");
        assertThat(w.getSqlSegment()).contains("expire_time").contains("created_time").contains("ORDER BY id ASC");
        assertThat(w.getSqlSegment().toLowerCase()).contains("limit " + DatabaseJobHandlerService.DELETE_BATCH);
        verify(mapper, never()).deleteBatchIds(anyCollection());
    }

    @Test
    void rejectsNonPositiveRetainDaysAndUnknownHandler() {
        assertThatThrownBy(() -> service.execute("cleanExpiredOfflineMessages", "{\"retainDays\":0}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("retainDays");
        assertThatThrownBy(() -> service.execute("nope", null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(mapper, never()).selectList(any(Wrapper.class));
    }
}
