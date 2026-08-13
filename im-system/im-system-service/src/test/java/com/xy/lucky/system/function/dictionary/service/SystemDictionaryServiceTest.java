package com.xy.lucky.system.function.dictionary.service;

import com.xy.lucky.system.function.dictionary.convert.SystemDictionaryConvert;
import com.xy.lucky.system.function.dictionary.domain.SysDictItemPo;
import com.xy.lucky.system.function.dictionary.domain.SysDictTypePo;
import com.xy.lucky.system.function.dictionary.dto.DictionaryRequest;
import com.xy.lucky.system.function.dictionary.mapper.SysDictItemMapper;
import com.xy.lucky.system.function.dictionary.mapper.SysDictTypeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemDictionaryServiceTest {

    private SysDictTypeMapper typeMapper;
    private SysDictItemMapper itemMapper;
    private SystemDictionaryService service;

    @BeforeEach
    void setUp() {
        typeMapper = mock(SysDictTypeMapper.class);
        itemMapper = mock(SysDictItemMapper.class);
        service = new SystemDictionaryService(typeMapper, itemMapper, mock(SystemDictionaryConvert.class));
    }

    @Test
    void keepsOnlyOneDefaultItemPerDictionary() {
        when(typeMapper.selectById(1L)).thenReturn(type(1L, 0));
        when(itemMapper.selectCount(any())).thenReturn(0L);
        SysDictItemPo previousDefault = new SysDictItemPo();
        previousDefault.setId(9L);
        previousDefault.setDefaultItem(1);
        when(itemMapper.selectList(any())).thenReturn(List.of(previousDefault));

        service.saveItem(new DictionaryRequest.ItemSave(
                null, 1L, "启用", "enabled", null, "success", 1, 1, 1));

        ArgumentCaptor<SysDictItemPo> updateCaptor = ArgumentCaptor.forClass(SysDictItemPo.class);
        verify(itemMapper, atLeastOnce()).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getAllValues()).anyMatch(item -> item.getId().equals(9L)
                && Integer.valueOf(0).equals(item.getDefaultItem()));
        ArgumentCaptor<SysDictItemPo> insertCaptor = ArgumentCaptor.forClass(SysDictItemPo.class);
        verify(itemMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue().getDefaultItem()).isEqualTo(1);
    }

    @Test
    void refusesToDeleteBuiltInDictionary() {
        when(typeMapper.selectById(1L)).thenReturn(type(1L, 1));

        assertThatThrownBy(() -> service.deleteType(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("内置");
        verify(typeMapper, never()).updateById(any(SysDictTypePo.class));
    }

    private SysDictTypePo type(Long id, int builtIn) {
        SysDictTypePo type = new SysDictTypePo();
        type.setId(id);
        type.setStatus(1);
        type.setBuiltIn(builtIn);
        type.setDeleted(0);
        return type;
    }
}
