package com.xy.lucky.message.common;

import com.xy.lucky.message.config.IdGeneratorConstant;
import com.xy.lucky.rpc.api.leaf.ImIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeafIdGeneratorTest {

    @Mock
    private ImIdDubboService idDubboService;

    private LeafIdGenerator leafIdGenerator;

    @BeforeEach
    void setUp() {
        leafIdGenerator = new LeafIdGenerator();
        ReflectionTestUtils.setField(leafIdGenerator, "idDubboService", idDubboService);
    }

    @Test
    void nextLongShouldDelegateToLeafDubboService() {
        when(idDubboService.getId(IdGeneratorConstant.snowflake, IdGeneratorConstant.private_message_id, Long.class))
                .thenReturn(123L);

        Long result = leafIdGenerator.nextLong(IdGeneratorConstant.private_message_id);

        assertEquals(123L, result);
    }

    @Test
    void nextStringShouldConvertLongIdToString() {
        when(idDubboService.getId(IdGeneratorConstant.snowflake, IdGeneratorConstant.group_message_id, Long.class))
                .thenReturn(456L);

        String result = leafIdGenerator.nextString(IdGeneratorConstant.group_message_id);

        assertEquals("456", result);
    }

    @Test
    void nextLongShouldWrapLeafException() {
        when(idDubboService.getId(IdGeneratorConstant.snowflake, IdGeneratorConstant.session_id, Long.class))
                .thenThrow(new RuntimeException("dubbo down"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> leafIdGenerator.nextLong(IdGeneratorConstant.session_id));

        assertEquals("leaf 获取 Long ID 失败: " + IdGeneratorConstant.session_id, ex.getMessage());
        assertInstanceOf(RuntimeException.class, ex.getCause());
    }
}
