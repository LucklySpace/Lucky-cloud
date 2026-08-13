-- ============================================================
-- 迁移:im-quartz 任务定义新增「路由策略」列(向主流调度引擎看齐)
--   ⚠ 请连接到**管理库 im-system**执行(scheduler_task_info 所在库):psql -d im-system -f 本文件
--   已折进基表 deploy/sql/40-system-scheduler.sql;本文件供**已初始化**的库增量执行。
--   route_strategy:0=轮询 1=随机 2=最少活跃 3=一致性哈希(→ Dubbo loadbalance)
--   幂等:IF NOT EXISTS;NOT NULL DEFAULT 0 使存量行回填为轮询。
-- ============================================================

ALTER TABLE scheduler_task_info
    ADD COLUMN IF NOT EXISTS route_strategy INT NOT NULL DEFAULT 0;

COMMENT ON COLUMN scheduler_task_info.route_strategy IS '路由策略:0=轮询/1=随机/2=最少活跃/3=一致性哈希(REMOTE 生效,映射 Dubbo loadbalance)';
