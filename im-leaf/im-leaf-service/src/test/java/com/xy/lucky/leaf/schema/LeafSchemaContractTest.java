package com.xy.lucky.leaf.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeafSchemaContractTest {

    private static final List<Path> SQL_FILES = List.of(
            Path.of("..", "..", "deploy", "sql", "39-core-admin-meta.sql").normalize(),
            Path.of("..", "..", "im-database", "im-database-service", "src", "main", "resources", "sql", "schema.sql").normalize()
    );

    @Test
    void initializationSchemasShouldCreateLeafIdMetaTable() throws IOException {
        for (Path sqlFile : SQL_FILES) {
            String sql = Files.readString(sqlFile);
            assertAll(sqlFile + " should create Leaf segment metadata table",
                    () -> assertTrue(sql.contains("id_meta_info"), "missing id_meta_info table"),
                    () -> assertTrue(sql.contains("max_id"), "missing max_id column"),
                    () -> assertTrue(sql.contains("\"step\""), "missing step column"),
                    () -> assertTrue(sql.contains("update_time"), "missing update_time column"),
                    () -> assertTrue(sql.contains("\"version\""), "missing version column"),
                    () -> assertTrue(sql.contains("pk_id_meta_info"), "missing primary key"),
                    () -> assertTrue(sql.contains("idx_id_meta_info_update_time"), "missing update_time index")
            );
        }
    }
}
