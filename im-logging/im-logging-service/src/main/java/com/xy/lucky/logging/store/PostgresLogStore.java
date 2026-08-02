package com.xy.lucky.logging.store;

import com.xy.lucky.logging.domain.po.LogPo;
import com.xy.lucky.logging.mapper.LogMapper;
import com.xy.lucky.logging.repository.LogRepository;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 默认存储后端:PostgreSQL(JPA)。多数据源的兜底实现,零新增基建即可用。
 * 由 {@code lucky.im.logging.store=postgres}(缺省)激活。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "lucky.im.logging.store", havingValue = "postgres", matchIfMissing = true)
public class PostgresLogStore implements LogStore {

    private static final String INSERT_SQL =
            "INSERT INTO im_logs (id, ts, level, module, service, address, env, trace_id, span_id, "
                    + "request_id, user_id, logger, thread, message, exception) "
                    + "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final LogRepository repository;
    private final LogMapper mapper;
    private final JdbcTemplate jdbc;

    @Override
    public String name() {
        return "postgres";
    }

    @Override
    public void saveBatch(List<LogRecordVo> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        // 直接 JDBC 批量 INSERT——绕开 JPA saveAll(逐实体 + 脏检查 + 默认不批量,是批量写的性能陷阱)。
        // PG 侧建议 URL 加 reWriteBatchedInserts=true:驱动把 addBatch 合并成单条多值 INSERT,吞吐再上一档。
        jdbc.batchUpdate(INSERT_SQL, records, records.size(), (ps, r) -> {
            ps.setString(1, r.getId() != null ? r.getId() : UUID.randomUUID().toString());
            ps.setTimestamp(2, Timestamp.valueOf(r.getTimestamp() != null ? r.getTimestamp() : LocalDateTime.now()));
            ps.setString(3, r.getLevel() != null ? r.getLevel().name() : "INFO");
            ps.setString(4, nz(r.getModule()));   // NOT NULL 列
            ps.setString(5, nz(r.getService()));   // NOT NULL 列
            ps.setString(6, r.getAddress());
            ps.setString(7, r.getEnv());
            ps.setString(8, r.getTraceId());
            ps.setString(9, r.getSpanId());
            ps.setString(10, r.getRequestId());
            ps.setString(11, r.getUserId());
            ps.setString(12, r.getLogger());
            ps.setString(13, r.getThread());
            ps.setString(14, nz(r.getMessage()));  // NOT NULL 列
            ps.setString(15, r.getException());
        });
    }

    @Override
    public Page<LogRecordVo> query(LogQuery q) {
        // 分页 0 基:对外 page 从 1 起,内部减 1(修正原 REST 路径 PageRequest.of(page,...) 的错位)
        PageRequest pageable = PageRequest.of(q.pageOrDefault() - 1, q.sizeOrDefault(), Sort.by(Sort.Direction.DESC, "ts"));
        Page<LogPo> page = repository.findAll(buildSpec(q), pageable);
        List<LogRecordVo> list = page.getContent().stream().map(mapper::toVo).toList();
        return new PageImpl<>(list, page.getPageable(), page.getTotalElements());
    }

    private Specification<LogPo> buildSpec(LogQuery q) {
        final LocalDateTime start = q.startOrEpoch();
        final LocalDateTime end = q.endOrNow();
        return (root, cq, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.greaterThanOrEqualTo(root.get("ts"), start));
            ps.add(cb.lessThan(root.get("ts"), end));
            if (StringUtils.hasText(q.module())) {
                ps.add(cb.equal(cb.lower(root.get("module")), q.module().toLowerCase()));
            }
            if (StringUtils.hasText(q.service())) {
                ps.add(cb.equal(cb.lower(root.get("service")), q.service().toLowerCase()));
            }
            if (StringUtils.hasText(q.env())) {
                ps.add(cb.equal(cb.lower(root.get("env")), q.env().toLowerCase()));
            }
            if (q.level() != null) {
                ps.add(cb.equal(cb.lower(root.get("level")), q.level().name().toLowerCase()));
            }
            if (StringUtils.hasText(q.traceId())) {
                ps.add(cb.equal(root.get("traceId"), q.traceId().trim()));
            }
            if (StringUtils.hasText(q.keyword())) {
                ps.add(cb.like(cb.lower(root.get("message")), "%" + q.keyword().toLowerCase() + "%"));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    @Override
    public Map<String, Long> histogram(LogQuery q, String interval) {
        String format = "minute".equalsIgnoreCase(interval) ? "YYYY-MM-DD HH24:MI" : "YYYY-MM-DD HH24";
        List<Object[]> rows = repository.queryHistogram(
                trimToNull(q.module()), q.startOrEpoch(), q.endOrNow(),
                q.level() != null ? q.level().name() : null,
                trimToNull(q.service()), trimToNull(q.env()), trimToNull(q.keyword()), format);
        Map<String, Long> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> top(String dimension, LocalDateTime start, LocalDateTime end, int limit) {
        LocalDateTime s = start != null ? start : LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime e = end != null ? end : LocalDateTime.now();
        List<Object[]> rows = switch (dimension == null ? "" : dimension) {
            case "addresses" -> repository.topAddresses(s, e, limit);
            case "errors" -> repository.topErrorTypes(s, e, limit);
            default -> repository.topServices(s, e, limit);
        };
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Object[] r : rows) {
            Map<String, Object> item = new LinkedHashMap<>(2);
            item.put("name", String.valueOf(r[0]));
            item.put("count", ((Number) r[1]).longValue());
            result.add(item);
        }
        return result;
    }

    @Override
    @Transactional
    public long deleteBefore(LocalDateTime cutoff) {
        return repository.deleteByTsBefore(cutoff);
    }

    @Override
    @Transactional
    public long deleteModuleBefore(String module, LocalDateTime cutoff) {
        return repository.deleteByModuleAndTsBefore(module, cutoff);
    }

    @Override
    @Transactional
    public long deleteByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        List<String> normalized = ids.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
        return normalized.isEmpty() ? 0 : repository.deleteByIdIn(normalized);
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
