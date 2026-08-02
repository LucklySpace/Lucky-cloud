-- ============================================================
-- im-logging · ClickHouse 表(仅 lucky.im.logging.store=clickhouse 时使用)
--   列式存储:高写吞吐 + 高压缩(低消耗),平替 ELK 的「Elasticsearch 位」。
--   连接:把 lucky.im.logging.clickhouse.url 指向本表所在库(如 jdbc:ch://host:8123/logs)。
--   PostgreSQL 侧由 Hibernate(ddl-auto=update)自动建表/加列,无需本脚本。
-- ============================================================

CREATE TABLE IF NOT EXISTS im_logs
(
    id          String,
    ts          DateTime64(3),
    level       LowCardinality(String),
    module      LowCardinality(String),
    service     LowCardinality(String),
    address     String,
    env         LowCardinality(String),
    trace_id    String,
    span_id     String,
    request_id  String,
    user_id     String,
    logger      String,
    thread      String,
    message     String,
    exception   String,

    -- 按 trace_id / user_id 钻取的布隆跳数索引(链路追踪快)
    INDEX idx_trace_id trace_id TYPE bloom_filter GRANULARITY 4,
    INDEX idx_user_id  user_id  TYPE bloom_filter GRANULARITY 4
)
ENGINE = MergeTree
PARTITION BY toYYYYMMDD(ts)         -- 按天分区:分区级 TTL 清理/裁剪极快
ORDER BY (ts, service, level)        -- 主排序键:时间 + 常用过滤维
TTL toDateTime(ts) + INTERVAL 30 DAY -- 保留期(与 lucky.im.logging.retention 对齐,按需改)
SETTINGS index_granularity = 8192;
