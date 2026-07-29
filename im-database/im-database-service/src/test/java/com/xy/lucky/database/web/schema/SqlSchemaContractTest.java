package com.xy.lucky.database.web.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

/**
 * SQL 与领域 PO 的契约测试。
 * <p>
 * 保证 {@code im-database-domain} 中每个 {@code @TableName} PO 的
 * {@code @TableId} / {@code @TableField} 列，都同时存在于两处建表脚本：
 * <ol>
 *   <li><b>自带引导脚本</b> {@code schema.sql} —— {@link
 *       com.xy.lucky.database.web.shard.ShardTableAutoCreator} 在分片模式下对空库引导基表用；</li>
 *   <li><b>权威部署脚本</b> {@code deploy/sql/*.sql} —— PostgreSQL initdb 用，按业务域拆分为多个文件，
 *       此处取其顶层文件列定义的<i>并集</i>校验（不递归 {@code manual/}、{@code migration/} 子目录，
 *       与 initdb 只执行顶层脚本的行为一致）。</li>
 * </ol>
 * 任一处漏表或漏列即失败，防止「PO 改了、建表脚本没跟上」的 schema 漂移。
 */
class SqlSchemaContractTest {

    private static final Path PO_DIR = Path.of("..", "im-database-domain", "src", "main", "java",
            "com", "xy", "lucky", "domain", "po").normalize();

    /** 服务自带、随分片引导执行的单一 schema 脚本。 */
    private static final Path BUNDLED_SCHEMA = Path.of("src", "main", "resources", "sql", "schema.sql");

    /** 权威部署脚本目录（按域拆分为多个 *.sql，校验时取顶层文件列的并集）。 */
    private static final Path DEPLOY_SQL_DIR = Path.of("..", "..", "deploy", "sql").normalize();

    private static final Pattern TABLE_NAME = Pattern.compile("@TableName\\s*\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern TABLE_FIELD = Pattern.compile("@(?:TableId|TableField)\\s*\\(([^)]*)\\)");
    private static final Pattern QUOTED_VALUE = Pattern.compile("(?:value\\s*=\\s*)?\"([^\"]+)\"");
    private static final Pattern CREATE_TABLE = Pattern.compile("^CREATE TABLE \"public\"\\.\"([^\"]+)\"");
    private static final Pattern SQL_COLUMN = Pattern.compile("^\\s*\"([^\"]+)\"\\s+");

    @Test
    void bundledSchemaShouldContainAllDomainPoColumns() throws IOException {
        Map<String, Set<String>> expected = parsePoColumns();
        Map<String, Set<String>> actual = parseSqlColumns(BUNDLED_SCHEMA);
        assertCovers(BUNDLED_SCHEMA.toString(), expected, actual);
    }

    @Test
    void deploySqlShouldContainAllDomainPoColumns() throws IOException {
        Map<String, Set<String>> expected = parsePoColumns();
        Map<String, Set<String>> actual = parseDeploySqlColumns();
        assertCovers(DEPLOY_SQL_DIR + "/*.sql", expected, actual);
    }

    /** 断言 {@code actual} 覆盖 {@code expected} 的每张表、每一列，否则汇总缺失项失败。 */
    private void assertCovers(String label, Map<String, Set<String>> expected, Map<String, Set<String>> actual) {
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
                .as("%s should include all @TableField/@TableId columns", label)
                .isEmpty();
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

    /** 合并 deploy/sql 顶层所有 *.sql 的列定义（不递归子目录，与 initdb 行为一致）。 */
    private Map<String, Set<String>> parseDeploySqlColumns() throws IOException {
        Map<String, Set<String>> merged = new HashMap<>();
        try (Stream<Path> paths = Files.list(DEPLOY_SQL_DIR)) {
            List<Path> sqlFiles = paths
                    .filter(path -> path.toString().endsWith(".sql"))
                    .sorted()
                    .toList();
            for (Path sqlFile : sqlFiles) {
                parseSqlColumns(sqlFile).forEach((table, columns) ->
                        merged.computeIfAbsent(table, key -> new LinkedHashSet<>()).addAll(columns));
            }
        }
        return merged;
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
