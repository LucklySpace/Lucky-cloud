#!/bin/bash
# PG 主从冒烟：主库写 → 从库读到 + 复制槽/延迟检查。用法：./smoke.sh
set -euo pipefail
cd "$(dirname "$0")"

PGUSER="${POSTGRES_USER:-lucky}"
PGDB="${POSTGRES_DB:-im-core}"

echo "== 1/4 等待主从 healthy =="
for c in lucky-pg-primary lucky-pg-replica; do
    until [ "$(docker inspect -f '{{.State.Health.Status}}' "$c" 2>/dev/null)" = "healthy" ]; do
        echo "  等待 $c ..."; sleep 3
    done
done

echo "== 2/4 主库写入探针表 =="
docker exec lucky-pg-primary psql -U "$PGUSER" -d "$PGDB" -qc \
    "CREATE TABLE IF NOT EXISTS _repl_smoke(id serial primary key, ts timestamptz default now()); INSERT INTO _repl_smoke DEFAULT VALUES;"

echo "== 3/4 从库应读到（只读 + 数据一致） =="
sleep 2
IN_RECOVERY=$(docker exec lucky-pg-replica psql -U "$PGUSER" -d "$PGDB" -tAc "SELECT pg_is_in_recovery()")
[ "$IN_RECOVERY" = "t" ] || { echo "FAIL: 从库不在 recovery 模式"; exit 1; }
P=$(docker exec lucky-pg-primary psql -U "$PGUSER" -d "$PGDB" -tAc "SELECT count(*) FROM _repl_smoke")
R=$(docker exec lucky-pg-replica psql -U "$PGUSER" -d "$PGDB" -tAc "SELECT count(*) FROM _repl_smoke")
[ "$P" = "$R" ] || { echo "FAIL: 主=$P 从=$R 不一致"; exit 1; }
echo "  主=$P 从=$R 一致 ✓"

echo "== 4/4 复制槽与延迟 =="
docker exec lucky-pg-primary psql -U "$PGUSER" -d "$PGDB" -c \
    "SELECT slot_name, active, pg_size_pretty(pg_wal_lsn_diff(pg_current_wal_lsn(), restart_lsn)) AS lag FROM pg_replication_slots"
docker exec lucky-pg-primary psql -U "$PGUSER" -d "$PGDB" -qc "DROP TABLE _repl_smoke"
echo "SMOKE-PASS: PostgreSQL 主从复制正常"
