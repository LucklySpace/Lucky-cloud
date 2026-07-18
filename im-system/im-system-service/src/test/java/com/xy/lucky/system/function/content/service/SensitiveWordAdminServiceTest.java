package com.xy.lucky.system.function.content.service;

import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordTypePo;
import com.xy.lucky.system.function.content.dto.SensitiveWordImportRequest;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordAdminMapper;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordTypeAdminMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SensitiveWordAdminServiceTest {

    private ImSensitiveWordAdminMapper wordMapper;
    private ImSensitiveWordTypeAdminMapper typeMapper;
    private SensitiveWordPublisher publisher;
    private SensitiveWordHitStats hitStats;
    private SensitiveWordAdminService service;

    @BeforeEach
    void setUp() {
        wordMapper = mock(ImSensitiveWordAdminMapper.class);
        typeMapper = mock(ImSensitiveWordTypeAdminMapper.class);
        publisher = mock(SensitiveWordPublisher.class);
        hitStats = mock(SensitiveWordHitStats.class);
        service = new SensitiveWordAdminService(wordMapper, typeMapper, publisher, hitStats);
    }

    @Test
    void importNormalizesAndLoadsExistingWordsInOneBatch() {
        when(typeMapper.selectById(9L)).thenReturn(new ImSensitiveWordTypePo().setId(9L));
        when(wordMapper.selectList(any())).thenReturn(List.of(new ImSensitiveWordPo().setWord("已有词")));
        when(wordMapper.insert(any(ImSensitiveWordPo.class))).thenReturn(1);

        int inserted = service.importWords(new SensitiveWordImportRequest(
                9L, List.of(" 新词 ", "已有词", "新词", "  "), (short) 2, (short) 1));

        assertThat(inserted).isOne();
        ArgumentCaptor<ImSensitiveWordPo> captor = ArgumentCaptor.forClass(ImSensitiveWordPo.class);
        verify(wordMapper).insert(captor.capture());
        assertThat(captor.getValue().getWord()).isEqualTo("新词");
        assertThat(captor.getValue().getMatchType()).isEqualTo((short) 2);
        verify(wordMapper, never()).selectCount(any());
        verify(publisher).publishAfterCommit();
    }

    @Test
    void rejectsUnknownTypeAndInvalidPolicyValues() {
        assertThatThrownBy(() -> service.saveWord(new ImSensitiveWordPo()
                .setWord("测试词").setTypeId(404L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("分类不存在");

        assertThatThrownBy(() -> service.saveType(new ImSensitiveWordTypePo()
                .setTypeName("错误分类").setActionType((short) 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("处置动作");
    }

    @Test
    void refusesDeletingTypeThatStillContainsWords() {
        when(wordMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.deleteType(8L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("仍有敏感词");
        verify(typeMapper, never()).deleteById(any());
    }

    @Test
    void updatesWordStatusWithoutRequiringFullRecord() {
        when(wordMapper.updateById(any(ImSensitiveWordPo.class))).thenReturn(1);

        boolean updated = service.saveWord(new ImSensitiveWordPo().setId(11L).setStatus((short) 0));

        assertThat(updated).isTrue();
        ArgumentCaptor<ImSensitiveWordPo> captor = ArgumentCaptor.forClass(ImSensitiveWordPo.class);
        verify(wordMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(11L);
        assertThat(captor.getValue().getStatus()).isZero();
        assertThat(captor.getValue().getWord()).isNull();
        verify(publisher).publishAfterCommit();
    }

    @Test
    void updatesTypeStatusWithoutRequiringFullRecord() {
        when(typeMapper.updateById(any(ImSensitiveWordTypePo.class))).thenReturn(1);

        boolean updated = service.saveType(new ImSensitiveWordTypePo().setId(12L).setStatus((short) 1));

        assertThat(updated).isTrue();
        ArgumentCaptor<ImSensitiveWordTypePo> captor = ArgumentCaptor.forClass(ImSensitiveWordTypePo.class);
        verify(typeMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(12L);
        assertThat(captor.getValue().getStatus()).isOne();
        assertThat(captor.getValue().getTypeName()).isNull();
        verify(publisher).publishAfterCommit();
    }
}
