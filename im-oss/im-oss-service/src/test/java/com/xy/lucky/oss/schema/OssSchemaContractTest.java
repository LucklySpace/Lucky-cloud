package com.xy.lucky.oss.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OssSchemaContractTest {

    private static final List<Path> SQL_FILES = List.of(
            Path.of("..", "..", "deploy", "sql", "init.sql").normalize(),
            Path.of("..", "..", "docs", "sql", "im.sql").normalize(),
            Path.of("..", "..", "im-database", "im-database-service", "src", "main", "resources", "sql", "schema.sql").normalize()
    );

    @Test
    void initializationSchemasShouldCreateOssTables() throws IOException {
        for (Path sqlFile : SQL_FILES) {
            String sql = Files.readString(sqlFile);
            assertThat(sql)
                    .as("%s should create OSS file metadata table", sqlFile)
                    .contains("im_oss_file")
                    .contains("identifier")
                    .contains("object_key")
                    .contains("part_num")
                    .contains("uk_im_oss_file_identifier");
            assertThat(sql)
                    .as("%s should create OSS image metadata table", sqlFile)
                    .contains("im_oss_file_image")
                    .contains("has_thumbnail")
                    .contains("uk_im_oss_file_image_identifier");
        }
    }
}
