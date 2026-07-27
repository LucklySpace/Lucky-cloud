package com.xy.lucky.oss.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OssSchemaContractTest {

    private static final List<Path> SQL_FILES = List.of(
            Path.of("..", "..", "deploy", "sql", "17-business-file.sql").normalize(),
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
                    .contains("scan_status")
                    .contains("owner_id")
                    .contains("uk_im_oss_file_owner_identifier");
            assertThat(sql)
                    .as("%s should create OSS scan task ledger table", sqlFile)
                    .contains("im_oss_scan_task")
                    .contains("event_id")
                    .contains("retry_count")
                    .contains("scanner_node")
                    .contains("uk_im_oss_scan_task_event_id")
                    .contains("idx_im_oss_scan_task_status_time");
            assertThat(sql)
                    .as("%s should create OSS image metadata table", sqlFile)
                    .contains("im_oss_file_image")
                    .contains("has_thumbnail")
                    .contains("uk_im_oss_file_image_identifier")
                    .contains("review_status")
                    .contains("review_provider")
                    .contains("review_label")
                    .contains("review_score")
                    .contains("review_detail")
                    .contains("review_time")
                    .contains("idx_im_oss_file_image_review_status");
        }
    }
}
