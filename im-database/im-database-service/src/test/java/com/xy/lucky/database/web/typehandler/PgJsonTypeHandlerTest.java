package com.xy.lucky.database.web.typehandler;

import com.xy.lucky.domain.typehandler.PgJsonTypeHandler;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;

import java.sql.PreparedStatement;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PgJsonTypeHandlerTest {

    @Test
    void shouldBindStringPayloadAsPostgresJson() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        PgJsonTypeHandler handler = new PgJsonTypeHandler();

        handler.setNonNullParameter(ps, 1, "{\"messageId\":1001}", null);

        verify(ps).setObject(eq(1), any(PGobject.class));
        PGobject pgObject = captureJsonObject(ps);
        assertThat(pgObject.getType()).isEqualTo("json");
        assertThat(pgObject.getValue()).isEqualTo("{\"messageId\":1001}");
    }

    @Test
    void shouldSerializeObjectPayloadAsPostgresJson() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        PgJsonTypeHandler handler = new PgJsonTypeHandler();

        handler.setNonNullParameter(ps, 1, Map.of("messageId", 1001L), null);

        PGobject pgObject = captureJsonObject(ps);
        assertThat(pgObject.getType()).isEqualTo("json");
        assertThat(pgObject.getValue()).isEqualTo("{\"messageId\":1001}");
    }

    private PGobject captureJsonObject(PreparedStatement ps) throws Exception {
        org.mockito.ArgumentCaptor<PGobject> captor = org.mockito.ArgumentCaptor.forClass(PGobject.class);
        verify(ps).setObject(eq(1), captor.capture());
        return captor.getValue();
    }
}
