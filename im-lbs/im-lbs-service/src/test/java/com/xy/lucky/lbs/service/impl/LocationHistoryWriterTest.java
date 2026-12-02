package com.xy.lucky.lbs.service.impl;

import com.xy.lucky.lbs.converter.LocationConverter;
import com.xy.lucky.lbs.domain.dto.LocationUpdateDto;
import com.xy.lucky.lbs.domain.po.LocationHistoryPo;
import com.xy.lucky.lbs.mapper.LocationHistoryMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 位置历史落库：user_id 是 bigint，写入必须以 Long 落库（此前误用 String 导致 insert 长期报错被吞）。
 */
class LocationHistoryWriterTest {

    @Test
    void writePersistsUserIdAsLong() {
        LocationConverter converter = mock(LocationConverter.class);
        LocationHistoryMapper mapper = mock(LocationHistoryMapper.class);
        when(converter.toPo(any())).thenReturn(new LocationHistoryPo());

        LocationHistoryWriter writer = new LocationHistoryWriter(converter, mapper);
        writer.write("10001", new LocationUpdateDto(), "wtw3");

        ArgumentCaptor<LocationHistoryPo> captor = ArgumentCaptor.forClass(LocationHistoryPo.class);
        verify(mapper).insert(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(10001L);
        assertThat(captor.getValue().getGeohash()).isEqualTo("wtw3");
    }

    @Test
    void writeSkipsNonNumericOrBlankUserId() {
        LocationConverter converter = mock(LocationConverter.class);
        LocationHistoryMapper mapper = mock(LocationHistoryMapper.class);
        LocationHistoryWriter writer = new LocationHistoryWriter(converter, mapper);

        writer.write("not-a-number", new LocationUpdateDto(), "wtw3");
        writer.write("  ", new LocationUpdateDto(), "wtw3");

        verify(mapper, never()).insert(any(LocationHistoryPo.class));
    }
}
