package com.xy.lucky.message.common;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.rpc.api.leaf.IdMetaIds;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdMetaIdsTest {

    @Test
    void convertShouldReadLongIdWhenMetaIdIsNull() {
        IMetaId metaId = IMetaId.builder().longId(987654321L).build();

        Long id = IdMetaIds.convert(metaId, Long.class);

        assertEquals(987654321L, id);
    }
}
