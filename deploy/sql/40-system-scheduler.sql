-- ============================================================
-- Lucky Cloud · 调度 · 分布式任务中心(im-quartz)
-- 目标库：im-system（管理库，文件内 \connect 切库）
--
-- ⚠ 本文件建在**管理库 `im-system`**(库本身由 30-system-rbac.sql 创建,本文件序号在其后):
--   Quartz JDBC JobStore 集群表(QRTZ_,多实例经行锁抢触发)+ 任务定义/执行日志。
--   im-quartz 服务的 spring.datasource 指向本库。`\c` 只在本文件的 psql 会话内生效。
-- ============================================================

\connect "im-system"

-- ----------------------------
-- 任务定义(权威源;Quartz JobDetail/Trigger 以此重建。枚举列存 rpc-api code)
-- ----------------------------
CREATE TABLE IF NOT EXISTS scheduler_task_info (
    id                   BIGSERIAL PRIMARY KEY,
    job_name             VARCHAR(128) NOT NULL,
    job_group            VARCHAR(64)  NOT NULL,
    description          VARCHAR(512),
    job_class            VARCHAR(256),
    cron_expression      VARCHAR(128),
    repeat_interval      BIGINT,
    schedule_type        INT NOT NULL,
    concurrency_strategy INT NOT NULL,
    route_strategy       INT NOT NULL DEFAULT 0,
    misfire_strategy     INT NOT NULL DEFAULT 1,
    child_task_ids       VARCHAR(256),
    trigger_type         INT NOT NULL,
    app_name             VARCHAR(64),
    job_handler          VARCHAR(128),
    retry_count          INT NOT NULL DEFAULT 0,
    retry_interval       INT NOT NULL DEFAULT 10,
    timeout              INT NOT NULL DEFAULT 0,
    alarm_email          VARCHAR(256),
    job_data             TEXT,
    status               INT NOT NULL DEFAULT 0,
    created_time         TIMESTAMP(6),
    updated_time         TIMESTAMP(6),
    CONSTRAINT uk_task_job_key UNIQUE (job_name, job_group)
);
COMMENT ON TABLE scheduler_task_info IS '任务定义:调度类型0=CRON/1=FIXED_RATE/2=FIXED_DELAY;阻塞0=串行/1=并行/2=丢弃后续/3=覆盖之前;路由0=轮询/1=随机/2=最少活跃/3=一致性哈希/4=分片广播;过期0=忽略/1=立即执行一次;触发0=LOCAL/1=REMOTE;状态0=停止/1=运行/2=暂停;child_task_ids=成功后触发的子任务ID逗号串';

-- ----------------------------
-- 执行日志(每次触发一行,含重试轮次与执行节点)
-- ----------------------------
CREATE TABLE IF NOT EXISTS scheduler_task_log (
    id             BIGSERIAL PRIMARY KEY,
    task_id        BIGINT       NOT NULL,
    job_name       VARCHAR(128) NOT NULL,
    job_group      VARCHAR(64)  NOT NULL,
    start_time     TIMESTAMP(6) NOT NULL,
    end_time       TIMESTAMP(6),
    execution_time BIGINT,
    success        BOOLEAN      NOT NULL DEFAULT FALSE,
    exception_info TEXT,
    result_msg     VARCHAR(1024),
    retry_count    INT          NOT NULL DEFAULT 0,
    execution_node VARCHAR(128),
    trigger_source INT          NOT NULL DEFAULT 0,
    shard_index    INT,
    shard_total    INT,
    parent_log_id  BIGINT
);
COMMENT ON TABLE scheduler_task_log IS '执行日志:每次触发/每个分片一行;trigger_source 0=调度/1=手动/2=重试/3=父任务/4=过期补跑;shard_* 仅分片广播;parent_log_id 由父任务触发时回指父日志';
CREATE INDEX IF NOT EXISTS idx_task_log_task_time ON scheduler_task_log (task_id, start_time);
CREATE INDEX IF NOT EXISTS idx_task_log_start_time ON scheduler_task_log (start_time);

-- ============================================================
-- Quartz 2.x 集群表(标准 tables_postgres.sql,勿改列——Quartz 内部契约)
-- ============================================================
CREATE TABLE IF NOT EXISTS qrtz_job_details (
    sched_name        VARCHAR(120) NOT NULL,
    job_name          VARCHAR(200) NOT NULL,
    job_group         VARCHAR(200) NOT NULL,
    description       VARCHAR(250),
    job_class_name    VARCHAR(250) NOT NULL,
    is_durable        BOOL         NOT NULL,
    is_nonconcurrent  BOOL         NOT NULL,
    is_update_data    BOOL         NOT NULL,
    requests_recovery BOOL         NOT NULL,
    job_data          BYTEA,
    PRIMARY KEY (sched_name, job_name, job_group)
);

CREATE TABLE IF NOT EXISTS qrtz_triggers (
    sched_name     VARCHAR(120) NOT NULL,
    trigger_name   VARCHAR(200) NOT NULL,
    trigger_group  VARCHAR(200) NOT NULL,
    job_name       VARCHAR(200) NOT NULL,
    job_group      VARCHAR(200) NOT NULL,
    description    VARCHAR(250),
    next_fire_time BIGINT,
    prev_fire_time BIGINT,
    priority       INTEGER,
    trigger_state  VARCHAR(16)  NOT NULL,
    trigger_type   VARCHAR(8)   NOT NULL,
    start_time     BIGINT       NOT NULL,
    end_time       BIGINT,
    calendar_name  VARCHAR(200),
    misfire_instr  SMALLINT,
    job_data       BYTEA,
    PRIMARY KEY (sched_name, trigger_name, trigger_group),
    FOREIGN KEY (sched_name, job_name, job_group)
        REFERENCES qrtz_job_details (sched_name, job_name, job_group)
);

CREATE TABLE IF NOT EXISTS qrtz_simple_triggers (
    sched_name      VARCHAR(120) NOT NULL,
    trigger_name    VARCHAR(200) NOT NULL,
    trigger_group   VARCHAR(200) NOT NULL,
    repeat_count    BIGINT       NOT NULL,
    repeat_interval BIGINT       NOT NULL,
    times_triggered BIGINT       NOT NULL,
    PRIMARY KEY (sched_name, trigger_name, trigger_group),
    FOREIGN KEY (sched_name, trigger_name, trigger_group)
        REFERENCES qrtz_triggers (sched_name, trigger_name, trigger_group)
);

CREATE TABLE IF NOT EXISTS qrtz_cron_triggers (
    sched_name      VARCHAR(120) NOT NULL,
    trigger_name    VARCHAR(200) NOT NULL,
    trigger_group   VARCHAR(200) NOT NULL,
    cron_expression VARCHAR(120) NOT NULL,
    time_zone_id    VARCHAR(80),
    PRIMARY KEY (sched_name, trigger_name, trigger_group),
    FOREIGN KEY (sched_name, trigger_name, trigger_group)
        REFERENCES qrtz_triggers (sched_name, trigger_name, trigger_group)
);

CREATE TABLE IF NOT EXISTS qrtz_simprop_triggers (
    sched_name    VARCHAR(120) NOT NULL,
    trigger_name  VARCHAR(200) NOT NULL,
    trigger_group VARCHAR(200) NOT NULL,
    str_prop_1    VARCHAR(512),
    str_prop_2    VARCHAR(512),
    str_prop_3    VARCHAR(512),
    int_prop_1    INT,
    int_prop_2    INT,
    long_prop_1   BIGINT,
    long_prop_2   BIGINT,
    dec_prop_1    NUMERIC(13, 4),
    dec_prop_2    NUMERIC(13, 4),
    bool_prop_1   BOOL,
    bool_prop_2   BOOL,
    PRIMARY KEY (sched_name, trigger_name, trigger_group),
    FOREIGN KEY (sched_name, trigger_name, trigger_group)
        REFERENCES qrtz_triggers (sched_name, trigger_name, trigger_group)
);

CREATE TABLE IF NOT EXISTS qrtz_blob_triggers (
    sched_name    VARCHAR(120) NOT NULL,
    trigger_name  VARCHAR(200) NOT NULL,
    trigger_group VARCHAR(200) NOT NULL,
    blob_data     BYTEA,
    PRIMARY KEY (sched_name, trigger_name, trigger_group),
    FOREIGN KEY (sched_name, trigger_name, trigger_group)
        REFERENCES qrtz_triggers (sched_name, trigger_name, trigger_group)
);

CREATE TABLE IF NOT EXISTS qrtz_calendars (
    sched_name    VARCHAR(120) NOT NULL,
    calendar_name VARCHAR(200) NOT NULL,
    calendar      BYTEA        NOT NULL,
    PRIMARY KEY (sched_name, calendar_name)
);

CREATE TABLE IF NOT EXISTS qrtz_paused_trigger_grps (
    sched_name    VARCHAR(120) NOT NULL,
    trigger_group VARCHAR(200) NOT NULL,
    PRIMARY KEY (sched_name, trigger_group)
);

CREATE TABLE IF NOT EXISTS qrtz_fired_triggers (
    sched_name        VARCHAR(120) NOT NULL,
    entry_id          VARCHAR(95)  NOT NULL,
    trigger_name      VARCHAR(200) NOT NULL,
    trigger_group     VARCHAR(200) NOT NULL,
    instance_name     VARCHAR(200) NOT NULL,
    fired_time        BIGINT       NOT NULL,
    sched_time        BIGINT       NOT NULL,
    priority          INTEGER      NOT NULL,
    state             VARCHAR(16)  NOT NULL,
    job_name          VARCHAR(200),
    job_group         VARCHAR(200),
    is_nonconcurrent  BOOL,
    requests_recovery BOOL,
    PRIMARY KEY (sched_name, entry_id)
);

CREATE TABLE IF NOT EXISTS qrtz_scheduler_state (
    sched_name        VARCHAR(120) NOT NULL,
    instance_name     VARCHAR(200) NOT NULL,
    last_checkin_time BIGINT       NOT NULL,
    checkin_interval  BIGINT       NOT NULL,
    PRIMARY KEY (sched_name, instance_name)
);

CREATE TABLE IF NOT EXISTS qrtz_locks (
    sched_name VARCHAR(120) NOT NULL,
    lock_name  VARCHAR(40)  NOT NULL,
    PRIMARY KEY (sched_name, lock_name)
);

CREATE INDEX IF NOT EXISTS idx_qrtz_j_req_recovery ON qrtz_job_details (sched_name, requests_recovery);
CREATE INDEX IF NOT EXISTS idx_qrtz_t_next_fire_time ON qrtz_triggers (sched_name, next_fire_time);
CREATE INDEX IF NOT EXISTS idx_qrtz_t_state ON qrtz_triggers (sched_name, trigger_state);
CREATE INDEX IF NOT EXISTS idx_qrtz_t_nft_st ON qrtz_triggers (sched_name, trigger_state, next_fire_time);
CREATE INDEX IF NOT EXISTS idx_qrtz_ft_trig_inst_name ON qrtz_fired_triggers (sched_name, instance_name);

-- ----------------------------
-- Seed: 首批维护任务(新建为停止态,管理端确认参数后显式启动)
-- ----------------------------
INSERT INTO scheduler_task_info
    (job_name, job_group, description, job_class, cron_expression, schedule_type, concurrency_strategy,
     trigger_type, app_name, job_handler, retry_count, retry_interval, timeout, job_data, status, created_time, updated_time)
SELECT 'task-log-cleanup', 'MAINTENANCE', '调度日志自清理(保留30天)', 'taskLogCleanupJob', '0 30 3 * * ?', 0, 0,
       0, NULL, NULL, 1, 60, 300, '{"retainDays":30}', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM scheduler_task_info WHERE job_name = 'task-log-cleanup' AND job_group = 'MAINTENANCE');

INSERT INTO scheduler_task_info
    (job_name, job_group, description, job_class, cron_expression, schedule_type, concurrency_strategy,
     trigger_type, app_name, job_handler, retry_count, retry_interval, timeout, job_data, status, created_time, updated_time)
SELECT 'offline-message-cleanup', 'MAINTENANCE', '过期离线消息清理(已过expire_time或超30天;执行器在 im-database)', NULL, '0 0 4 * * ?', 0, 0,
       1, 'im-database', 'cleanExpiredOfflineMessages', 1, 60, 600, '{"retainDays":30}', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM scheduler_task_info WHERE job_name = 'offline-message-cleanup' AND job_group = 'MAINTENANCE');
