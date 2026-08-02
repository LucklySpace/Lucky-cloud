package com.xy.lucky.logging.store;

import com.xy.lucky.logging.config.LoggingServiceProperties;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ClickHouse 存储后端(列式、高写吞吐、高压缩=低消耗),由 {@code lucky.im.logging.store=clickhouse} 激活。
 *
 * <p>自管一个 Hikari 连接池(<b>不</b>暴露成 Spring {@code DataSource} Bean——否则会顶掉 JPA 自动配置的
 * 主 PG DataSource),用 {@link JdbcTemplate} 走原生 SQL:批量 INSERT 落库、检索/直方图/TopN 查询、
 * mutation 清理。表结构见 {@code deploy/sql/clickhouse/im_logs.sql}(MergeTree + 按天分区 + TTL)。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "lucky.im.logging.store", havingValue = "clickhouse")
public class ClickHouseLogStore implements LogStore {

    private static final String COLUMNS =
            "id, ts, level, module, service, address, env, trace_id, span_id, request_id, user_id, logger, thread, message, exception";

    private final LoggingServiceProperties properties;
    private final String table;
    private HikariDataSource dataSource;
    private JdbcTemplate jdbc;

    public ClickHouseLogStore(LoggingServiceProperties properties) {
        this.properties = properties;
        this.table = sanitizeIdentifier(properties.getClickhouse().getTable());
    }

    @PostConstruct
    void init() {
        LoggingServiceProperties.ClickHouse ch = properties.getClickhouse();
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(ch.getUrl());
        cfg.setUsername(ch.getUsername());
        cfg.setPassword(ch.getPassword());
        cfg.setDriverClassName("com.clickhouse.jdbc.ClickHouseDriver");
        cfg.setMaximumPoolSize(Math.max(1, ch.getPoolSize()));
        cfg.setPoolName("clickhouse-logs");
        this.dataSource = new HikariDataSource(cfg);
        this.jdbc = new JdbcTemplate(dataSource);
        log.info("ClickHouse 日志存储已启用: event=logging.store action=init status=ready store=clickhouse table={}", table);
    }

    @PreDestroy
    void close() {
        if (dataSource != null) {
            dataSource.close();
        }
    }

    @Override
    public String name() {
        return "clickhouse";
    }

    @Override
    public void saveBatch(List<LogRecordVo> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO " + table + " (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        jdbc.batchUpdate(sql, records, records.size(), (ps, r) -> {
            ps.setString(1, r.getId());
            ps.setTimestamp(2, Timestamp.valueOf(r.getTimestamp() != null ? r.getTimestamp() : LocalDateTime.now()));
            ps.setString(3, r.getLevel() != null ? r.getLevel().name() : "INFO");
            ps.setString(4, nz(r.getModule()));
            ps.setString(5, nz(r.getService()));
            ps.setString(6, nz(r.getAddress()));
            ps.setString(7, nz(r.getEnv()));
            ps.setString(8, nz(r.getTraceId()));
            ps.setString(9, nz(r.getSpanId()));
            ps.setString(10, nz(r.getRequestId()));
            ps.setString(11, nz(r.getUserId()));
            ps.setString(12, nz(r.getLogger()));
            ps.setString(13, nz(r.getThread()));
            ps.setString(14, nz(r.getMessage()));
            ps.setString(15, nz(r.getException()));
        });
    }

    @Override
    public Page<LogRecordVo> query(LogQuery q) {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(q, params);
        int page = q.pageOrDefault() - 1;
        int size = q.sizeOrDefault();

        Long total = jdbc.queryForObject("SELECT count() FROM " + table + where, Long.class, params.toArray());

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add((long) page * size);
        List<LogRecordVo> list = jdbc.query(
                "SELECT " + COLUMNS + " FROM " + table + where + " ORDER BY ts DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapRow(rs), pageParams.toArray());

        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "ts"));
        return new PageImpl<>(list, pageable, total == null ? 0 : total);
    }

    @Override
    public Map<String, Long> histogram(LogQuery q, String interval) {
        // format 为固定字面量(hour/minute),非用户输入,直接内联(ClickHouse formatDateTime 的 format 需常量)
        String format = "minute".equalsIgnoreCase(interval) ? "%Y-%m-%d %H:%M" : "%Y-%m-%d %H";
        List<Object> params = new ArrayList<>();
        String where = buildWhere(q, params);
        String sql = "SELECT formatDateTime(ts, '" + format + "') AS bucket, count() AS cnt FROM " + table
                + where + " GROUP BY bucket ORDER BY bucket";
        Map<String, Long> result = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            result.put(rs.getString(1), rs.getLong(2));
        }, params.toArray());
        return result;
    }

    @Override
    public List<Map<String, Object>> top(String dimension, LocalDateTime start, LocalDateTime end, int limit) {
        LocalDateTime s = start != null ? start : LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime e = end != null ? end : LocalDateTime.now();
        String expr;
        String extra = "";
        switch (dimension == null ? "" : dimension) {
            case "addresses" -> expr = "address";
            case "errors" -> {
                expr = "splitByChar(':', exception)[1]";
                extra = " AND exception != ''";
            }
            default -> expr = "service";
        }
        String sql = "SELECT " + expr + " AS name, count() AS cnt FROM " + table
                + " WHERE ts >= ? AND ts < ?" + extra + " GROUP BY name ORDER BY cnt DESC LIMIT ?";
        List<Map<String, Object>> result = new ArrayList<>();
        jdbc.query(sql, rs -> {
            Map<String, Object> item = new LinkedHashMap<>(2);
            item.put("name", rs.getString(1));
            item.put("count", rs.getLong(2));
            result.add(item);
        }, Timestamp.valueOf(s), Timestamp.valueOf(e), limit);
        return result;
    }

    @Override
    public long deleteBefore(LocalDateTime cutoff) {
        // ClickHouse 轻量删除为异步 mutation,不返回同步删除数
        jdbc.update("ALTER TABLE " + table + " DELETE WHERE ts < ?", Timestamp.valueOf(cutoff));
        return 0;
    }

    @Override
    public long deleteModuleBefore(String module, LocalDateTime cutoff) {
        jdbc.update("ALTER TABLE " + table + " DELETE WHERE module = ? AND ts < ?", module, Timestamp.valueOf(cutoff));
        return 0;
    }

    @Override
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
        String placeholders = String.join(",", java.util.Collections.nCopies(normalized.size(), "?"));
        jdbc.update("ALTER TABLE " + table + " DELETE WHERE id IN (" + placeholders + ")", normalized.toArray());
        return 0;
    }

    /** 拼接 WHERE(时间范围必带 + 可选过滤),参数按序进 params。 */
    private String buildWhere(LogQuery q, List<Object> params) {
        StringBuilder sb = new StringBuilder(" WHERE ts >= ? AND ts < ?");
        params.add(Timestamp.valueOf(q.startOrEpoch()));
        params.add(Timestamp.valueOf(q.endOrNow()));
        if (StringUtils.hasText(q.module())) {
            sb.append(" AND lower(module) = ?");
            params.add(q.module().trim().toLowerCase());
        }
        if (StringUtils.hasText(q.service())) {
            sb.append(" AND lower(service) = ?");
            params.add(q.service().trim().toLowerCase());
        }
        if (StringUtils.hasText(q.env())) {
            sb.append(" AND lower(env) = ?");
            params.add(q.env().trim().toLowerCase());
        }
        if (q.level() != null) {
            sb.append(" AND level = ?");
            params.add(q.level().name());
        }
        if (StringUtils.hasText(q.traceId())) {
            sb.append(" AND trace_id = ?");
            params.add(q.traceId().trim());
        }
        if (StringUtils.hasText(q.keyword())) {
            sb.append(" AND message ILIKE ?");
            params.add("%" + q.keyword().trim() + "%");
        }
        return sb.toString();
    }

    private LogRecordVo mapRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp ts = rs.getTimestamp("ts");
        String level = rs.getString("level");
        return LogRecordVo.builder()
                .id(rs.getString("id"))
                .timestamp(ts != null ? ts.toLocalDateTime() : null)
                .level(parseLevel(level))
                .module(rs.getString("module"))
                .service(rs.getString("service"))
                .address(rs.getString("address"))
                .env(rs.getString("env"))
                .traceId(rs.getString("trace_id"))
                .spanId(rs.getString("span_id"))
                .requestId(rs.getString("request_id"))
                .userId(rs.getString("user_id"))
                .logger(rs.getString("logger"))
                .thread(rs.getString("thread"))
                .message(rs.getString("message"))
                .exception(rs.getString("exception"))
                .build();
    }

    private static LogLevel parseLevel(String level) {
        if (!StringUtils.hasText(level)) {
            return null;
        }
        try {
            return LogLevel.valueOf(level.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** 表名只允许字母/数字/下划线(配置项,防拼接注入)。 */
    private static String sanitizeIdentifier(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]+")) {
            return "im_logs";
        }
        return name;
    }
}
