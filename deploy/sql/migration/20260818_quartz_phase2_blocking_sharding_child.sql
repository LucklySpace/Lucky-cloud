-- ============================================================
-- 迁移:im-quartz Phase2(对标 xxl-job)——阻塞策略/分片广播/子任务链/过期策略/触发来源
--   ⚠ 请连接到**管理库 im-system**执行(scheduler_* 所在库):psql -d im-system -f 本文件
--   已折进基表 deploy/sql/40-system-scheduler.sql;本文件供**已初始化**的库增量执行。幂等。
--   scheduler_task_info: misfire_strategy(0=忽略/1=立即执行一次,默认 1 与旧行为一致) child_task_ids(逗号串)
--   scheduler_task_log : trigger_source(0=调度/1=手动/2=重试/3=父任务/4=过期补跑) shard_index/shard_total parent_log_id
--   枚举新增值只追加不重排:concurrency_strategy 2=丢弃后续/3=覆盖之前;route_strategy 4=分片广播
-- ============================================================

ALTER TABLE scheduler_task_info
    ADD COLUMN IF NOT EXISTS misfire_strategy INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS child_task_ids   VARCHAR(256);
COMMENT ON COLUMN scheduler_task_info.misfire_strategy IS '调度过期策略:0=忽略/1=立即执行一次';
COMMENT ON COLUMN scheduler_task_info.child_task_ids IS '子任务ID(逗号分隔):本任务成功后依次触发';
COMMENT ON COLUMN scheduler_task_info.concurrency_strategy IS '阻塞处理策略:0=串行/1=并行/2=丢弃后续/3=覆盖之前';
COMMENT ON COLUMN scheduler_task_info.route_strategy IS '路由策略:0=轮询/1=随机/2=最少活跃/3=一致性哈希/4=分片广播(REMOTE 生效)';

ALTER TABLE scheduler_task_log
    ADD COLUMN IF NOT EXISTS trigger_source INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS shard_index    INT,
    ADD COLUMN IF NOT EXISTS shard_total    INT,
    ADD COLUMN IF NOT EXISTS parent_log_id  BIGINT;
COMMENT ON COLUMN scheduler_task_log.trigger_source IS '触发来源:0=调度/1=手动/2=重试/3=父任务/4=过期补跑';
