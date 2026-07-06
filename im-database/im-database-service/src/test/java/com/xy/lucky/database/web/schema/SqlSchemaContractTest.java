package com.xy.lucky.database.web.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class SqlSchemaContractTest {

    private static final Path PO_DIR = Path.of("..", "im-database-domain", "src", "main", "java",
            "com", "xy", "lucky", "domain", "po").normalize();
    private static final List<Path> SQL_FILES = List.of(
            Path.of("src", "main", "resources", "sql", "schema.sql"),
            Path.of("src", "main", "resources", "sql", "init.sql"),
            Path.of("..", "..", "deploy", "sql", "init.sql").normalize()
    );

    private static final Pattern TABLE_NAME = Pattern.compile("@TableName\\s*\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern TABLE_FIELD = Pattern.compile("@(?:TableId|TableField)\\s*\\(([^)]*)\\)");
    private static final Pattern QUOTED_VALUE = Pattern.compile("(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern CREATE_TABLE = Pattern.compile("^CREATE TABLE \"public\"\\.\"([^\"]+)\"");
    private static final Pattern SQL_COLUMN = Pattern.compile("^\\s*\"([^\"]+)\"\\s+");

    @Test
    void sqlSchemasShouldContainAllDomainPoColumns() throws IOException {
        Map<String, Set<String>> expected = parsePoColumns();

        for (Path sqlFile : SQL_FILES) {
            Map<String, Set<String>> actual = parseSqlColumns(sqlFile);
            Map<String, List<String>> missing = new LinkedHashMap<>();
            for (Map.Entry<String, Set<String>> entry : expected.entrySet()) {
                Set<String> sqlColumns = actual.get(entry.getKey());
                if (sqlColumns == null) {
                    missing.put(entry.getKey(), List.of("<table missing>"));
                    continue;
                }
                List<String> missingColumns = entry.getValue().stream()
                        .filter(column -> !sqlColumns.contains(column))
                        .toList();
                if (!missingColumns.isEmpty()) {
                    missing.put(entry.getKey(), missingColumns);
                }
            }
            assertThat(missing)
                    .as("SQL file %s should include all @TableField/@TableId columns", sqlFile)
                    .isEmpty();
        }
    }

    private Map<String, Set<String>> parsePoColumns() throws IOException {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.walk(PO_DIR)) {
            List<Path> javaFiles = paths
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .toList();
            for (Path javaFile : javaFiles) {
                String source = Files.readString(javaFile);
                Matcher tableMatcher = TABLE_NAME.matcher(source);
                if (!tableMatcher.find()) {
                    continue;
                }
                Set<String> columns = new LinkedHashSet<>();
                Matcher fieldMatcher = TABLE_FIELD.matcher(source);
                while (fieldMatcher.find()) {
                    Matcher valueMatcher = QUOTED_VALUE.matcher(fieldMatcher.group(1));
                    if (valueMatcher.find()) {
                        columns.add(valueMatcher.group(1));
                    }
                }
                result.put(tableMatcher.group(1), columns);
            }
        }
        return result;
    }

    private Map<String, Set<String>> parseSqlColumns(Path sqlFile) throws IOException {
        Map<String, Set<String>> result = new HashMap<>();
        String currentTable = null;
        List<String> lines = Files.readAllLines(sqlFile);
        for (String line : lines) {
            Matcher tableMatcher = CREATE_TABLE.matcher(line);
            if (tableMatcher.find()) {
                currentTable = tableMatcher.group(1);
                result.put(currentTable, new LinkedHashSet<>());
                continue;
            }
            if (currentTable == null) {
                continue;
            }
            Matcher columnMatcher = SQL_COLUMN.matcher(line);
            if (columnMatcher.find()) {
                result.get(currentTable).add(columnMatcher.group(1));
            }
            if (line.matches("^\\)\\s*;?\\s*$")) {
                currentTable = null;
            }
        }
        return result;
    }
}
