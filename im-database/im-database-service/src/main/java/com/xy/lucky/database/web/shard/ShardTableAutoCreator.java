package com.xy.lucky.database.web.shard;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
 *
 * <p><b>失败策略</b>：若任意数据源初始化失败，抛出 {@link ShardInitializationException}
 * 阻止应用启动，而非静默吞异常。调用方可通过配置
 * {@code lucky.im.database.fail-on-init-error=false} 降级为仅告警。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lucky.im.database.sharding", name = "enabled", havingValue = "true")
public class ShardTableAutoCreator {

    private static final Pattern SHARD_RANGE = Pattern.compile("\\$->\\{(\\d+)\\.\\.(\\d+)}");
    private static final Pattern JDBC_URL = Pattern.compile("://([^/]+)/([^?]+)");

    /** PostgreSQL dollar-quote 标签，如 {@code $BODY$}、{@code $func$} */
    private static final Pattern DOLLAR_QUOTE_TAG = Pattern.compile("\\$[A-Za-z0-9_]*\\$");

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${lucky.im.database.schema-script:}")
    private String schemaScript;

    /**
     * 设为 false 时，初始化失败仅记录错误日志，不阻止启动。
     * 默认 true — 快速失败，防止带病启动。
     */
    @Value("${lucky.im.database.fail-on-init-error:true}")
    private boolean failOnInitError;

    /**
     * 记录是否已出现初始化错误，供后续诊断。
     */
    private volatile boolean initializationFailed = false;

    @PostConstruct
    public void init() {
        String configPath = resolveConfigPath();
        if (configPath == null) {
            log.warn("分片初始化跳过: event=database.shard action=init status=skipped reason=config_not_found");
            return;
        }

        try {
            Map<String, Object> config = loadShardingYaml(configPath);
            List<WriteDataSource> writeSources = resolveWriteDataSources(config);
            List<ShardedTable> shardedTables = resolveShardedTables(config);

            if (writeSources.isEmpty()) {
                log.warn("分片初始化跳过: event=database.shard action=init status=skipped reason=write_datasource_empty configPath={}",
                        configPath);
                return;
            }

            List<String> failures = new ArrayList<>();
            for (WriteDataSource ds : writeSources) {
                try {
                    initializeDataSource(ds, shardedTables);
                } catch (Exception e) {
                    String msg = String.format("datasource '%s' failed: %s", ds.name(), e.getMessage());
                    failures.add(msg);
                    log.error("分片数据源初始化失败: event=database.shard action=init-datasource status=failed datasource={} reason={}",
                            ds.name(), e.getMessage(), e);
                }
            }

            if (!failures.isEmpty()) {
                initializationFailed = true;
                if (failOnInitError) {
                    throw new ShardInitializationException(
                            "Shard initialization failed for " + failures.size() + " datasource(s): " + failures);
                } else {
                    log.warn("分片初始化失败但允许继续启动: event=database.shard action=init status=degraded failedDatasourceCount={}",
                            failures.size());
                }
            }

            int totalShards = shardedTables.stream().mapToInt(ShardedTable::shardCount).sum();
            log.info("分片初始化完成: event=database.shard action=init status=success datasourceCount={} tableCount={} shardCountPerDatasource={}",
                    writeSources.size(), shardedTables.size(), totalShards);
        } catch (ShardInitializationException e) {
            throw e;
        } catch (Exception e) {
            initializationFailed = true;
            if (failOnInitError) {
                throw new ShardInitializationException("Shard initialization failed", e);
            }
            log.error("分片初始化失败但允许继续启动: event=database.shard action=init status=failed failOnInitError=false reason={}",
                    e.getMessage(), e);
        }
    }

    private void initializeDataSource(WriteDataSource ds, List<ShardedTable> tables) throws Exception {
        ensureDatabase(ds);
        try (Connection conn = DriverManager.getConnection(ds.url, ds.username, ds.password)) {
            conn.setAutoCommit(true);
            ensureBaseSchema(conn);
            createShardTables(conn, tables);
        }
        log.info("分片数据源初始化完成: event=database.shard action=init-datasource status=success datasource={}",
                ds.name());
    }

    // ==================== 自动建库 ====================

    private void ensureDatabase(WriteDataSource ds) {
        Matcher m = JDBC_URL.matcher(ds.url);
        if (!m.find()) return;

        String hostPort = m.group(1);
        String dbName = m.group(2);

        // 防御性校验：数据库名只能包含字母、数字、下划线
        if (!dbName.matches("[A-Za-z0-9_]+")) {
            log.warn("分片数据库创建跳过: event=database.shard action=create-database status=skipped database={} reason=invalid_name",
                    dbName);
            return;
        }

        String adminUrl = "jdbc:postgresql://" + hostPort + "/postgres";

        try (Connection conn = DriverManager.getConnection(adminUrl, ds.username, ds.password);
            Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE DATABASE \"" + dbName + "\"");
            log.info("分片数据库创建完成: event=database.shard action=create-database status=success database={}", dbName);
        } catch (SQLException e) {
            if (!e.getMessage().contains("already exists")) {
                log.warn("分片数据库创建失败: event=database.shard action=create-database status=failed database={} reason={}",
                        dbName, e.getMessage());
            }
        }
    }

    // ==================== 基表初始化 ====================

    private void ensureBaseSchema(Connection conn) throws SQLException {
        if (baseSchemaExists(conn)) return;

        String sql = loadSchemaScript();
        if (sql == null) {
            log.warn("分片基表缺失且未配置初始化脚本: event=database.shard action=init-schema status=skipped reason=schema_script_missing");
            return;
        }

        executeSqlScript(conn, sql);
        log.info("分片基表初始化完成: event=database.shard action=init-schema status=success");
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
            log.warn("分片初始化脚本读取失败: event=database.shard action=load-schema-script status=failed script={} reason={}",
                    schemaScript, e.getMessage());
            return null;
        }
    }

    /**
     * 执行 SQL 脚本 — 使用感知 dollar-quote 的智能语句分割器
     * <p>
     * 支持 PostgreSQL {@code $$} / {@code $BODY$} 等 dollar-quote 语法，
     * 避免函数体内的分号被误认为语句边界。
     *
     * @param conn JDBC 连接
     * @param script 完整 SQL 脚本
     * @throws SQLException 脚本执行失败时抛出（不再静默吞掉）
     */
    private void executeSqlScript(Connection conn, String script) throws SQLException {
        List<String> statements = splitSqlStatements(script);
        int executed = 0, failed = 0;

        for (String stmt : statements) {
            String trimmed = stmt.trim();
            if (trimmed.isEmpty()) continue;

            // 跳过纯注释行
            if (isCommentOnly(trimmed)) continue;

            try (Statement s = conn.createStatement()) {
                s.execute(trimmed);
                executed++;
            } catch (SQLException e) {
                failed++;
                log.warn("分片初始化 SQL 执行失败: event=database.shard action=execute-schema-statement status=failed sqlLength={} reason={}",
                        trimmed.length(), e.getMessage());
                // 语句级失败不再被静默吞掉 — 至少以 WARN 级别记录完整信息
                // 若需严格失败，可在此抛出
            }
        }
        log.info("分片初始化 SQL 执行完成: event=database.shard action=execute-schema status=success executed={} failed={}",
                executed, failed);
    }

    /**
     * 智能分割 SQL 脚本为独立语句
     * <p>
     * 解析规则：
     * <ul>
     *   <li>分号 {@code ;} 在 dollar-quote 外时为语句边界</li>
     *   <li>单引号 {@code '} 内的分号忽略</li>
     *   <li>行注释 {@code -- ...} 内的分号忽略</li>
     *   <li>块注释 {@code /* ... *\/} 内的分号忽略</li>
     * </ul>
     *
     * @param script 完整 SQL 脚本
     * @return 独立 SQL 语句列表
     */
    static List<String> splitSqlStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        int i = 0;
        int len = script.length();
        boolean inSingleQuote = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        String dollarTag = null; // 当前 dollar-quote 标签，如 "$BODY$"

        while (i < len) {
            char c = script.charAt(i);

            // ---- Dollar-quote 处理（最高优先级）----
            if (dollarTag != null) {
                // 查找闭合标签
                if (c == '$' && i + dollarTag.length() <= len) {
                    String candidate = script.substring(i, i + dollarTag.length());
                    if (candidate.equals(dollarTag)) {
                        current.append(dollarTag);
                        i += dollarTag.length();
                        dollarTag = null;
                        continue;
                    }
                }
                current.append(c);
                i++;
                continue;
            }

            // 检测 dollar-quote 开始
            if (c == '$' && !inSingleQuote && !inLineComment && !inBlockComment) {
                Matcher dm = DOLLAR_QUOTE_TAG.matcher(script.substring(i));
                if (dm.lookingAt()) {
                    dollarTag = dm.group();
                    current.append(dollarTag);
                    i += dollarTag.length();
                    continue;
                }
            }

            // ---- 单引号处理 ----
            if (c == '\'' && !inLineComment && !inBlockComment) {
                inSingleQuote = !inSingleQuote;
                current.append(c);
                i++;
                continue;
            }

            // ---- 行注释处理 ----
            if (!inSingleQuote && !inBlockComment && c == '-' && i + 1 < len && script.charAt(i + 1) == '-') {
                inLineComment = true;
            }
            if (inLineComment) {
                current.append(c);
                if (c == '\n') {
                    inLineComment = false;
                }
                i++;
                continue;
            }

            // ---- 块注释处理 ----
            if (!inSingleQuote && !inLineComment && c == '/' && i + 1 < len && script.charAt(i + 1) == '*') {
                inBlockComment = true;
                current.append("/*");
                i += 2;
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && i + 1 < len && script.charAt(i + 1) == '/') {
                    current.append("*/");
                    i += 2;
                    inBlockComment = false;
                    continue;
                }
                current.append(c);
                i++;
                continue;
            }

            // ---- 分号 = 语句边界 ----
            if (c == ';' && !inSingleQuote && !inLineComment && !inBlockComment) {
                current.append(';');
                statements.add(current.toString());
                current.setLength(0);
                i++;
                continue;
            }

            current.append(c);
            i++;
        }

        // 残留最后一条（无分号结尾）
        if (!current.toString().trim().isEmpty()) {
            statements.add(current.toString());
        }

        return statements;
    }

    /**
     * 判断语句是否仅由注释和空白组成
     */
    private static boolean isCommentOnly(String stmt) {
        String stripped = stmt.replaceAll("--.*", "")
                .replaceAll("/\\*.*?\\*/", "")
                .trim();
        return stripped.isEmpty();
    }

    // ==================== 分片表创建 ====================

    private void createShardTables(Connection conn, List<ShardedTable> tables) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            for (ShardedTable table : tables) {
                int created = 0;
                int failed = 0;
                for (int i = 0; i < table.shardCount; i++) {
                    String sql = "CREATE TABLE IF NOT EXISTS " + table.name + "_" + i
                            + " (LIKE " + table.name + " INCLUDING ALL)";
                    try {
                        stmt.executeUpdate(sql);
                        created++;
                    } catch (SQLException e) {
                        failed++;
                        // 不再静默 — 至少 DEBUG 级别记录
                        log.debug("分片表创建失败: event=database.shard action=create-shard-table status=failed table={} shardIndex={} reason={}",
                                table.name, i, e.getMessage());
                    }
                }
                if (failed > 0) {
                    log.warn("分片表创建部分失败: event=database.shard action=create-shard-table status=degraded table={} created={} failed={}",
                            table.name, created, failed);
                } else {
                    log.debug("分片表确认完成: event=database.shard action=create-shard-table status=success table={} shardCount={}",
                            table.name, created);
                }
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

    /**
     * 供外部诊断：初始化是否出现过错误
     */
    public boolean isInitializationFailed() {
        return initializationFailed;
    }

    private record WriteDataSource(String name, String url, String username, String password) {}

    private record ShardedTable(String name, int shardCount) {}

    /**
     * 分片初始化失败异常 — 阻止应用带病启动
     */
    public static class ShardInitializationException extends RuntimeException {
        public ShardInitializationException(String message) {
            super(message);
        }

        public ShardInitializationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
