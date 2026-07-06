package com.xy.lucky.database.web.shard;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 分片表自动创建器 — 完全数据驱动
 * <p>
 * 启动时解析 ShardingSphere YAML 配置，自动完成：
 * <ol>
 *   <li>自动创建数据库（连 postgres 默认库执行 CREATE DATABASE）</li>
 *   <li>自动初始化基表（执行可配置的 schema 脚本，仅首次）</li>
 *   <li>自动创建分片表（从 actualDataNodes 解析表名和分片数，CREATE TABLE IF NOT EXISTS ... LIKE ... INCLUDING ALL）</li>
 * </ol>
 * 所有分片表定义从 ShardingSphere YAML 的 {@code rules[SHARDING].tables} 自动解析，
 * 不再硬编码表名和分片数。
 */
@Slf4j
@Component
public class ShardTableAutoCreator {

    private static final Pattern SHARD_RANGE = Pattern.compile("\\$->\\{(\\d+)\\.\\.(\\d+)}");
    private static final Pattern JDBC_URL = Pattern.compile("://([^/]+)/([^?]+)");

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${lucky.im.database.schema-script:}")
    private String schemaScript;

    @PostConstruct
    public void init() {
        String configPath = resolveConfigPath();
        if (configPath == null) {
            log.warn("[ShardInit] ShardingSphere config not found, skipping");
            return;
        }

        try {
            Map<String, Object> config = loadShardingYaml(configPath);
            List<WriteDataSource> writeSources = resolveWriteDataSources(config);
            List<ShardedTable> shardedTables = resolveShardedTables(config);

            if (writeSources.isEmpty()) {
                log.warn("[ShardInit] no write datasources resolved");
                return;
            }

            for (WriteDataSource ds : writeSources) {
                initializeDataSource(ds, shardedTables);
            }

            int totalShards = shardedTables.stream().mapToInt(ShardedTable::shardCount).sum();
            log.info("[ShardInit] completed: {} datasource(s), {} table(s), {} shard(s) per datasource",
                    writeSources.size(), shardedTables.size(), totalShards);
        } catch (Exception e) {
            log.error("[ShardInit] initialization failed", e);
        }
    }

    private void initializeDataSource(WriteDataSource ds, List<ShardedTable> tables) {
        try {
            ensureDatabase(ds);
            try (Connection conn = DriverManager.getConnection(ds.url, ds.username, ds.password)) {
                conn.setAutoCommit(true);
                ensureBaseSchema(conn);
                createShardTables(conn, tables);
            }
            log.info("[ShardInit] datasource '{}' ready", ds.name);
        } catch (Exception e) {
            log.error("[ShardInit] datasource '{}' failed: {}", ds.name, e.getMessage());
        }
    }

    // ==================== 自动建库 ====================

    private void ensureDatabase(WriteDataSource ds) {
        Matcher m = JDBC_URL.matcher(ds.url);
        if (!m.find()) return;

        String hostPort = m.group(1);
        String dbName = m.group(2);
        String adminUrl = "jdbc:postgresql://" + hostPort + "/postgres";

        try (Connection conn = DriverManager.getConnection(adminUrl, ds.username, ds.password);
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE DATABASE \"" + dbName + "\"");
            log.info("[ShardInit] created database '{}'", dbName);
        } catch (SQLException e) {
            if (!e.getMessage().contains("already exists")) {
                log.warn("[ShardInit] create database '{}' failed: {}", dbName, e.getMessage());
            }
        }
    }

    // ==================== 基表初始化 ====================

    private void ensureBaseSchema(Connection conn) throws SQLException {
        if (baseSchemaExists(conn)) return;

        String sql = loadSchemaScript();
        if (sql == null) {
            log.warn("[ShardInit] base tables missing, configure 'lucky.im.database.schema-script' for auto-creation");
            return;
        }

        executeSqlScript(conn, sql);
        log.info("[ShardInit] base schema initialized from script");
    }

    private boolean baseSchemaExists(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT EXISTS (SELECT 1 FROM pg_tables WHERE schemaname = 'public' AND tablename = ?)")) {
            ps.setString(1, "im_user");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private String loadSchemaScript() {
        if (schemaScript == null || schemaScript.isBlank()) return null;
        try {
            Resource resource = schemaScript.startsWith("classpath:")
                    ? new ClassPathResource(schemaScript.substring("classpath:".length()))
                    : new FileSystemResource(schemaScript);
            try (InputStream is = resource.getInputStream()) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            log.warn("[ShardInit] failed to load schema script '{}': {}", schemaScript, e.getMessage());
            return null;
        }
    }

    private void executeSqlScript(Connection conn, String script) {
        int executed = 0, failed = 0;
        for (String raw : script.split(";")) {
            String stmt = raw.trim();
            if (stmt.isEmpty() || stmt.startsWith("--")) continue;
            try (Statement s = conn.createStatement()) {
                s.execute(stmt);
                executed++;
            } catch (SQLException e) {
                failed++;
                log.trace("[ShardInit] script statement skipped: {}", e.getMessage());
            }
        }
        log.debug("[ShardInit] script executed: {} succeeded, {} skipped", executed, failed);
    }

    // ==================== 分片表创建 ====================

    private void createShardTables(Connection conn, List<ShardedTable> tables) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            for (ShardedTable table : tables) {
                int created = 0;
                for (int i = 0; i < table.shardCount; i++) {
                    try {
                        stmt.executeUpdate("CREATE TABLE IF NOT EXISTS " + table.name + "_" + i
                                + " (LIKE " + table.name + " INCLUDING ALL)");
                        created++;
                    } catch (SQLException ignored) {
                    }
                }
                log.debug("[ShardInit] {}: {} shard(s) ensured", table.name, created);
            }
        }
    }

    // ==================== YAML 解析 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> loadShardingYaml(String configPath) throws IOException {
        try (InputStream is = new ClassPathResource(configPath).getInputStream()) {
            String text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            text = text.replaceAll("!\\w+", "");
            return new Yaml().load(text);
        }
    }

    @SuppressWarnings("unchecked")
    private List<WriteDataSource> resolveWriteDataSources(Map<String, Object> config) {
        Map<String, Map<String, Object>> dataSources = (Map<String, Map<String, Object>>) config.get("dataSources");
        if (dataSources == null) return List.of();

        Set<String> writeNames = resolveWriteDataSourceNames(config);
        if (writeNames.isEmpty()) writeNames.addAll(dataSources.keySet());

        return writeNames.stream()
                .filter(dataSources::containsKey)
                .map(name -> toWriteDataSource(name, dataSources.get(name)))
                .filter(Objects::nonNull)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private Set<String> resolveWriteDataSourceNames(Map<String, Object> config) {
        List<Map<String, Object>> rules = (List<Map<String, Object>>) config.get("rules");
        if (rules == null) return Set.of();

        Set<String> names = new LinkedHashSet<>();
        for (Map<String, Object> rule : rules) {
            Map<String, Map<String, Object>> groups =
                    (Map<String, Map<String, Object>>) rule.get("dataSourceGroups");
            if (groups == null) continue;
            for (Map<String, Object> group : groups.values()) {
                String writeName = (String) group.get("writeDataSourceName");
                if (writeName != null) names.add(writeName);
            }
        }
        return names;
    }

    private WriteDataSource toWriteDataSource(String name, Map<String, Object> props) {
        String url = (String) props.get("jdbcUrl");
        if (url == null || url.isBlank()) return null;
        return new WriteDataSource(
                name, url,
                (String) props.getOrDefault("username", "postgres"),
                String.valueOf(props.getOrDefault("password", ""))
        );
    }

    @SuppressWarnings("unchecked")
    private List<ShardedTable> resolveShardedTables(Map<String, Object> config) {
        List<Map<String, Object>> rules = (List<Map<String, Object>>) config.get("rules");
        if (rules == null) return List.of();

        List<ShardedTable> result = new ArrayList<>();
        for (Map<String, Object> rule : rules) {
            Map<String, Map<String, Object>> tables =
                    (Map<String, Map<String, Object>>) rule.get("tables");
            if (tables == null) continue;
            for (Map.Entry<String, Map<String, Object>> entry : tables.entrySet()) {
                String nodes = (String) entry.getValue().get("actualDataNodes");
                int shardCount = parseMaxShardCount(nodes);
                if (shardCount > 0) {
                    result.add(new ShardedTable(entry.getKey(), shardCount));
                }
            }
        }
        return result;
    }

    private int parseMaxShardCount(String actualDataNodes) {
        if (actualDataNodes == null) return 0;
        Matcher matcher = SHARD_RANGE.matcher(actualDataNodes);
        int max = 0;
        while (matcher.find()) {
            int end = Integer.parseInt(matcher.group(2));
            max = Math.max(max, end + 1);
        }
        return max;
    }

    // ==================== 工具方法 ====================

    private String resolveConfigPath() {
        if (datasourceUrl == null || !datasourceUrl.contains("classpath:")) return null;
        return datasourceUrl.substring(datasourceUrl.indexOf("classpath:") + "classpath:".length());
    }

    private record WriteDataSource(String name, String url, String username, String password) {}

    private record ShardedTable(String name, int shardCount) {}
}
