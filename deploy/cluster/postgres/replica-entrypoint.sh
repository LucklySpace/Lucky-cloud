#!/bin/bash
# 从库入口：数据目录为空时先 pg_basebackup 全量拉主库（-R 自动写 standby.signal + 连接串），
# 之后交还官方入口启动 postgres（数据目录非空即跳过 initdb）。
set -euo pipefail

PGDATA="${PGDATA:-/var/lib/postgresql/data}"
PG_PRIMARY_HOST="${PG_PRIMARY_HOST:-pg-primary}"
REPLICATION_USER="${REPLICATION_USER:-repl}"
REPLICATION_SLOT="${REPLICATION_SLOT:-replica_1}"

if [ ! -s "$PGDATA/PG_VERSION" ]; then
    echo "[pg-cluster] 备库数据目录为空，从主库 ${PG_PRIMARY_HOST} 全量基备份..."
    mkdir -p "$PGDATA"
    chown -R postgres:postgres "$PGDATA"
    chmod 700 "$PGDATA"

    until pg_isready -h "$PG_PRIMARY_HOST" -p 5432 >/dev/null 2>&1; do
        echo "[pg-cluster] 等待主库就绪..."
        sleep 2
    done

    PGPASSWORD="$REPLICATION_PASSWORD" gosu postgres pg_basebackup \
        -h "$PG_PRIMARY_HOST" -p 5432 \
        -U "$REPLICATION_USER" \
        -D "$PGDATA" \
        -Fp -Xs -P -R \
        -S "$REPLICATION_SLOT"

    echo "[pg-cluster] 基备份完成，以 standby 模式启动"
fi

exec docker-entrypoint.sh postgres
