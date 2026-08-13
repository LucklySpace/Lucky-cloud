#!/bin/bash
# 主库复制初始化：随 initdb 在所有 deploy/sql 编号脚本之后执行（zz 前缀保证字母序最后）。
# 幂等：复制账号/复制槽均带存在性判断；pg_hba 追加前先查重。
set -euo pipefail

echo "[pg-cluster] 创建复制账号与复制槽..."

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    DO \$\$
    BEGIN
        IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '${REPLICATION_USER}') THEN
            CREATE ROLE "${REPLICATION_USER}" WITH REPLICATION LOGIN PASSWORD '${REPLICATION_PASSWORD}';
        END IF;
    END
    \$\$;

    SELECT pg_create_physical_replication_slot('replica_1')
    WHERE NOT EXISTS (SELECT FROM pg_replication_slots WHERE slot_name = 'replica_1');
EOSQL

HBA_FILE="$(psql -tA --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -c 'SHOW hba_file')"
HBA_LINE="host replication ${REPLICATION_USER} all scram-sha-256"
if ! grep -qF "$HBA_LINE" "$HBA_FILE"; then
    echo "$HBA_LINE" >> "$HBA_FILE"
    psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -c 'SELECT pg_reload_conf()'
fi

echo "[pg-cluster] 复制初始化完成: user=${REPLICATION_USER} slot=replica_1"
