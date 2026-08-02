package com.xy.lucky.system.function.logging.repository;

import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.system.function.logging.dto.LogAdminQuery;
import com.xy.lucky.system.function.logging.dto.LogAdminVo;
import com.xy.lucky.system.function.rbac.convert.SystemAdminMasking;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * system 后台日志查询直接读取日志表，避免后台页面依赖 im-logging 的 RPC 注册状态。
 */
@Repository
public class LogAdminRepository {

    private static final RowMapper<LogAdminVo.Log> LOG_ROW_MAPPER = new LogRowMapper();
    private static final RowMapper<LogAdminVo.LogDetail> DETAIL_ROW_MAPPER = new LogDetailRowMapper();

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final String tableName;

    public LogAdminRepository(
            @Qualifier("imDataSource") DataSource imDataSource,
            @Value("${lucky.im.system.logging.table-name:im_logs}") String tableName
    ) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(imDataSource);
        this.tableName = normalizeTableName(tableName);
    }

    public LogAdminVo.PageResult page(LogAdminQuery query) {
        int pageNum = query.safePageNum();
        int pageSize = query.safePageSize();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("offset", (long) (pageNum - 1) * pageSize)
                .addValue("pageSize", pageSize);
        String where = buildWhere(query, params, query.getLevel(), true);
        String rowsSql = """
                SELECT CAST(id AS text) AS id, ts, level, module, service, address, env, trace_id, span_id,
                       request_id, user_id, logger, thread, message, exception
                FROM %s
                WHERE %s
                ORDER BY ts DESC
                LIMIT :pageSize OFFSET :offset
                """.formatted(tableName, where);
        String countSql = "SELECT COUNT(*) FROM %s WHERE %s".formatted(tableName, where);
        List<LogAdminVo.Log> rows = jdbcTemplate.query(rowsSql, params, LOG_ROW_MAPPER);
        Long total = jdbcTemplate.queryForObject(countSql, params, Long.class);
        return new LogAdminVo.PageResult(rows, total == null ? 0 : total, pageNum, pageSize);
    }

    public LogAdminVo.LogDetail detail(String id) {
        String sql = """
                SELECT CAST(id AS text) AS id, ts, level, module, service, address, env, trace_id, span_id,
                       request_id, user_id, logger, thread, message, exception, tags, context
                FROM %s
                WHERE CAST(id AS text) = :id
                LIMIT 1
                """.formatted(tableName);
        List<LogAdminVo.LogDetail> rows = jdbcTemplate.query(
                sql,
                new MapSqlParameterSource("id", id),
                DETAIL_ROW_MAPPER
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public LogAdminVo.TraceView trace(LogAdminQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        params.addValue("traceId", query.getTraceId().trim());
        params.addValue("start", query.getStart());
        params.addValue("end", query.getEnd());
        String sql = """
                SELECT CAST(id AS text) AS id, ts, level, module, service, address, env, trace_id, span_id,
                       request_id, user_id, logger, thread, message, exception, tags, context
                FROM %s
                WHERE trace_id = :traceId
                  AND ts >= :start
                  AND ts < :end
                ORDER BY ts ASC
                LIMIT 1000
                """.formatted(tableName);
        List<LogAdminVo.LogDetail> logs = jdbcTemplate.query(sql, params, DETAIL_ROW_MAPPER);
        if (logs.isEmpty()) {
            return new LogAdminVo.TraceView(query.getTraceId().trim(), 0, 0, null, null, 0, List.of(), List.of());
        }
        LocalDateTime startTime = logs.getFirst().timestamp();
        LocalDateTime endTime = logs.getLast().timestamp();
        long errors = logs.stream().filter(item -> item.level() == LogLevel.ERROR).count();
        return new LogAdminVo.TraceView(
                query.getTraceId().trim(),
                logs.size(),
                errors,
                startTime,
                endTime,
                durationMs(startTime, endTime),
                buildTraceSpans(logs),
                logs.stream().map(this::toTraceLog).toList()
        );
    }

    public long count(LogAdminQuery query, LogLevel level) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(query, params, level, false);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM %s WHERE %s".formatted(tableName, where),
                params,
                Long.class
        );
        return total == null ? 0 : total;
    }

    public Map<String, Long> levelCounts(LogAdminQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(query, params, null, false);
        String sql = """
                SELECT upper(level) AS level_name, COUNT(*) AS cnt
                FROM %s
                WHERE %s
                GROUP BY upper(level)
                """.formatted(tableName, where);
        Map<String, Long> result = new LinkedHashMap<>();
        for (LogLevel level : LogLevel.values()) {
            result.put(level.name(), 0L);
        }
        jdbcTemplate.query(sql, params, rs -> {
            String level = rs.getString("level_name");
            if (StringUtils.hasText(level) && result.containsKey(level)) {
                result.put(level, rs.getLong("cnt"));
            }
        });
        return result;
    }

    public List<LogAdminVo.Bucket> histogram(LogAdminQuery query, String interval) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(query, params, query.getLevel(), true);
        String format = switch (interval == null ? "" : interval.toLowerCase(Locale.ROOT)) {
            case "minute" -> "YYYY-MM-DD HH24:MI";
            case "day" -> "YYYY-MM-DD";
            default -> "YYYY-MM-DD HH24";
        };
        params.addValue("format", format);
        String sql = """
                SELECT to_char(ts, :format) AS bucket, COUNT(*) AS cnt
                FROM %s
                WHERE %s
                GROUP BY bucket
                ORDER BY bucket
                """.formatted(tableName, where);
        return jdbcTemplate.query(sql, params, (rs, rowNum) ->
                new LogAdminVo.Bucket(rs.getString("bucket"), rs.getLong("cnt")));
    }

    public List<String> services(String env) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> where = new ArrayList<>();
        where.add("service IS NOT NULL");
        where.add("service <> ''");
        if (StringUtils.hasText(env)) {
            where.add("lower(env) = lower(:env)");
            params.addValue("env", env.trim());
        }
        String sql = """
                SELECT DISTINCT service
                FROM %s
                WHERE %s
                ORDER BY service
                """.formatted(tableName, String.join(" AND ", where));
        return jdbcTemplate.queryForList(sql, params, String.class);
    }

    public List<LogAdminVo.TopItem> topServices(LogAdminQuery query, int limit) {
        return topByColumn(query, "service", "service IS NOT NULL AND service <> ''", limit);
    }

    public List<LogAdminVo.TopItem> topAddresses(LogAdminQuery query, int limit) {
        return topByColumn(query, "address", "address IS NOT NULL AND address <> ''", limit);
    }

    public List<LogAdminVo.TopItem> topErrors(LogAdminQuery query, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("limit", limit);
        String where = buildWhere(query, params, LogLevel.ERROR, false)
                + " AND exception IS NOT NULL AND exception <> ''";
        String sql = """
                SELECT split_part(exception, ':', 1) AS name, COUNT(*) AS cnt
                FROM %s
                WHERE %s
                GROUP BY name
                ORDER BY cnt DESC
                LIMIT :limit
                """.formatted(tableName, where);
        return queryTopItems(sql, params);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public long deleteByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        List<String> normalized = ids.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            return 0;
        }
        String sql = "DELETE FROM %s WHERE CAST(id AS text) IN (:ids)".formatted(tableName);
        return jdbcTemplate.update(sql, new MapSqlParameterSource("ids", normalized));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public long cleanupBefore(LocalDateTime cutoff) {
        String sql = "DELETE FROM %s WHERE ts < :cutoff".formatted(tableName);
        return jdbcTemplate.update(sql, new MapSqlParameterSource("cutoff", cutoff));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public long cleanupModuleBefore(String module, LocalDateTime cutoff) {
        String sql = "DELETE FROM %s WHERE lower(module) = lower(:module) AND ts < :cutoff".formatted(tableName);
        return jdbcTemplate.update(sql, new MapSqlParameterSource()
                .addValue("module", module.trim())
                .addValue("cutoff", cutoff));
    }

    private List<LogAdminVo.TopItem> topByColumn(LogAdminQuery query, String column, String extraWhere, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("limit", limit);
        String where = buildWhere(query, params, null, false) + " AND " + extraWhere;
        String sql = """
                SELECT %s AS name, COUNT(*) AS cnt
                FROM %s
                WHERE %s
                GROUP BY %s
                ORDER BY cnt DESC
                LIMIT :limit
                """.formatted(column, tableName, where, column);
        return queryTopItems(sql, params);
    }

    private List<LogAdminVo.TopItem> queryTopItems(String sql, MapSqlParameterSource params) {
        return jdbcTemplate.query(sql, params, (rs, rowNum) ->
                new LogAdminVo.TopItem(nvl(rs.getString("name")), rs.getLong("cnt")));
    }

    private List<LogAdminVo.TraceSpan> buildTraceSpans(List<LogAdminVo.LogDetail> logs) {
        Map<String, SpanAccumulator> spanMap = new LinkedHashMap<>();
        for (LogAdminVo.LogDetail log : logs) {
            String key = traceSpanKey(log);
            SpanAccumulator span = spanMap.computeIfAbsent(key, ignored -> new SpanAccumulator(log));
            span.accept(log);
        }
        return spanMap.values().stream()
                .sorted(Comparator.comparing(item -> item.startTime))
                .map(SpanAccumulator::toVo)
                .toList();
    }

    private LogAdminVo.TraceLog toTraceLog(LogAdminVo.LogDetail log) {
        return new LogAdminVo.TraceLog(
                log.id(),
                log.timestamp(),
                log.level(),
                log.service(),
                log.module(),
                log.spanId(),
                log.message(),
                SystemAdminMasking.longText(log.exception())
        );
    }

    private String buildWhere(
            LogAdminQuery query,
            MapSqlParameterSource params,
            LogLevel level,
            boolean useQueryLevel
    ) {
        List<String> where = new ArrayList<>();
        where.add("ts >= :start");
        where.add("ts < :end");
        params.addValue("start", query.getStart());
        params.addValue("end", query.getEnd());

        addEquals(where, params, "module", query.getModule());
        addEquals(where, params, "service", query.getService());
        addEquals(where, params, "env", query.getEnv());

        LogLevel effectiveLevel = level != null ? level : (useQueryLevel ? query.getLevel() : null);
        if (effectiveLevel != null) {
            where.add("lower(level) = lower(:level)");
            params.addValue("level", effectiveLevel.name());
        }
        if (StringUtils.hasText(query.getTraceId())) {
            where.add("trace_id = :traceId");
            params.addValue("traceId", query.getTraceId().trim());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.add("""
                    (message ILIKE :keyword
                     OR exception ILIKE :keyword
                     OR logger ILIKE :keyword
                     OR tags ILIKE :keyword
                     OR context ILIKE :keyword)
                    """);
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        return String.join(" AND ", where);
    }

    private static void addEquals(List<String> where, MapSqlParameterSource params, String column, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        where.add("lower(%s) = lower(:%s)".formatted(column, column));
        params.addValue(column, value.trim());
    }

    private static String normalizeTableName(String source) {
        String value = StringUtils.hasText(source) ? source.trim() : "im_logs";
        if (!value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
            throw new IllegalArgumentException("日志表名不合法: " + source);
        }
        return value;
    }

    private static String traceSpanKey(LogAdminVo.LogDetail log) {
        if (StringUtils.hasText(log.spanId())) {
            return log.spanId();
        }
        return String.join("|", nvl(log.service()), nvl(log.module()), nvl(log.logger()));
    }

    private static long durationMs(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || end.isBefore(start)) {
            return 0;
        }
        return Duration.between(start, end).toMillis();
    }

    private static String nvl(String value) {
        return StringUtils.hasText(value) ? value : "-";
    }

    private static LogLevel parseLevel(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LogLevel.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static final class LogRowMapper implements RowMapper<LogAdminVo.Log> {

        @Override
        public LogAdminVo.Log mapRow(ResultSet rs, int rowNum) throws SQLException {
            Timestamp ts = rs.getTimestamp("ts");
            return new LogAdminVo.Log(
                    rs.getString("id"),
                    ts == null ? null : ts.toLocalDateTime(),
                    parseLevel(rs.getString("level")),
                    rs.getString("module"),
                    rs.getString("service"),
                    SystemAdminMasking.ip(rs.getString("address")),
                    rs.getString("env"),
                    rs.getString("trace_id"),
                    rs.getString("span_id"),
                    rs.getString("request_id"),
                    rs.getString("user_id"),
                    rs.getString("logger"),
                    rs.getString("thread"),
                    SystemAdminMasking.longText(rs.getString("message")),
                    SystemAdminMasking.longText(rs.getString("exception"))
            );
        }
    }

    private static final class LogDetailRowMapper implements RowMapper<LogAdminVo.LogDetail> {

        @Override
        public LogAdminVo.LogDetail mapRow(ResultSet rs, int rowNum) throws SQLException {
            Timestamp ts = rs.getTimestamp("ts");
            return new LogAdminVo.LogDetail(
                    rs.getString("id"),
                    ts == null ? null : ts.toLocalDateTime(),
                    parseLevel(rs.getString("level")),
                    rs.getString("module"),
                    rs.getString("service"),
                    rs.getString("address"),
                    rs.getString("env"),
                    rs.getString("trace_id"),
                    rs.getString("span_id"),
                    rs.getString("request_id"),
                    rs.getString("user_id"),
                    rs.getString("logger"),
                    rs.getString("thread"),
                    rs.getString("message"),
                    rs.getString("exception"),
                    rs.getString("tags"),
                    rs.getString("context")
            );
        }
    }

    private static final class SpanAccumulator {

        private final String spanId;
        private final String service;
        private final String module;
        private final String logger;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private long logs;
        private boolean error;

        private SpanAccumulator(LogAdminVo.LogDetail first) {
            this.spanId = first.spanId();
            this.service = first.service();
            this.module = first.module();
            this.logger = first.logger();
            this.startTime = first.timestamp();
            this.endTime = first.timestamp();
        }

        private void accept(LogAdminVo.LogDetail log) {
            logs++;
            if (log.timestamp() != null) {
                if (startTime == null || log.timestamp().isBefore(startTime)) {
                    startTime = log.timestamp();
                }
                if (endTime == null || log.timestamp().isAfter(endTime)) {
                    endTime = log.timestamp();
                }
            }
            if (log.level() == LogLevel.ERROR) {
                error = true;
            }
        }

        private LogAdminVo.TraceSpan toVo() {
            return new LogAdminVo.TraceSpan(
                    spanId,
                    service,
                    module,
                    logger,
                    startTime,
                    endTime,
                    durationMs(startTime, endTime),
                    logs,
                    error
            );
        }
    }
}
