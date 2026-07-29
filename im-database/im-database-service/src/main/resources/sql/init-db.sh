#!/usr/bin/env bash
# =============================================================================
# Lucky Cloud · im-database 数据库初始化脚本
# -----------------------------------------------------------------------------
# 功能：
#   1) 创建应用角色（与 sharding-config 的 username/password 对齐）
#   2) 创建数据库（幂等：已存在则跳过）
#   3) 在每个库中执行 schema.sql 初始化表结构
#
# 依赖：postgresql-client（psql）。macOS: brew install libpq / Linux: apt install postgresql-client
#
# 用法：
#   ./init-db.sh                        # 默认 local 档：建 6 个分库并初始化
#   PROFILE=prod ./init-db.sh           # 单库 lucky_cloud
#   PGHOST=10.0.0.5 PG_SUPERUSER=postgres PGPASSWORD_SUPER=xxx ./init-db.sh
#   DB_NAMES="my_db" ./init-db.sh       # 自定义库列表（覆盖 PROFILE）
#   SQL_FILE=./custom.sql ./init-db.sh  # 换用其它 SQL 文件（默认 schema.sql）
#
# 注意：schema.sql 内含 DROP TABLE IF EXISTS，会重建同名表 —— 请勿对生产库误跑。
# =============================================================================

# 严格模式：命令出错即退出 / 使用未定义变量即报错 / 管道任一环节失败即失败
set -euo pipefail

# ---------- 连接配置（均可用环境变量覆盖）----------
PGHOST="${PGHOST:-localhost}"                    # 数据库主机
PGPORT="${PGPORT:-5432}"                          # 端口
PG_SUPERUSER="${PG_SUPERUSER:-postgres}"          # 有「建库/建角色」权限的管理员
PGPASSWORD_SUPER="${PGPASSWORD_SUPER:-postgres}"  # 管理员密码

# ---------- 应用角色（须与 sharding-config-*.yaml 的 username/password 一致）----------
APP_ROLE="${APP_ROLE:-lucky}"
APP_PASSWORD="${APP_PASSWORD:-lucky}"

# ---------- 目标数据库列表 ----------
# PROFILE=local：本地分库分表环境（sharding-config-local.yaml 用的 6 个库）
# PROFILE=prod ：单库（sharding-config.yaml 用的 lucky_cloud）
# 也可直接用 DB_NAMES 覆盖（空格分隔）
PROFILE="${PROFILE:-local}"
if [ -z "${DB_NAMES:-}" ]; then
  case "$PROFILE" in
    local) DB_NAMES="im_sh_write im_sh_read_local im_sh_read_remote im_bj_write im_bj_read_local im_bj_read_remote" ;;
    prod)  DB_NAMES="lucky_cloud" ;;
    *) echo "未知 PROFILE: $PROFILE（可选 local / prod）" >&2; exit 1 ;;
  esac
fi

# ---------- 初始化 SQL 文件（默认取脚本同目录的 schema.sql）----------
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SQL_FILE="${SQL_FILE:-$SCRIPT_DIR/schema.sql}"

# ---------- 前置检查 ----------
command -v psql >/dev/null 2>&1 || { echo "错误：未找到 psql，请先安装 postgresql-client" >&2; exit 1; }
[ -f "$SQL_FILE" ] || { echo "错误：找不到 SQL 文件 $SQL_FILE" >&2; exit 1; }

# 以管理员连到内置 postgres 库，执行建角色/建库等管理操作
# ON_ERROR_STOP=1：SQL 报错立即中断，避免「错了还继续」
super_psql() {
  PGPASSWORD="$PGPASSWORD_SUPER" psql -v ON_ERROR_STOP=1 -q \
    -h "$PGHOST" -p "$PGPORT" -U "$PG_SUPERUSER" -d postgres "$@"
}

echo ">> 目标 $PGHOST:$PGPORT | PROFILE=$PROFILE | 角色=$APP_ROLE"
echo ">> 待初始化库: $DB_NAMES"
echo ">> SQL 文件: $SQL_FILE"

# ---------- 1. 创建应用角色（幂等：不存在才建）----------
# 用 DO 块判断，避免角色已存在时报错中断
super_psql <<SQL
DO \$do\$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${APP_ROLE}') THEN
    CREATE ROLE "${APP_ROLE}" LOGIN PASSWORD '${APP_PASSWORD}';
    RAISE NOTICE '已创建角色 %', '${APP_ROLE}';
  ELSE
    RAISE NOTICE '角色 % 已存在，跳过', '${APP_ROLE}';
  END IF;
END
\$do\$;
SQL

# ---------- 2. 逐库：创建（幂等）+ 执行 schema.sql ----------
for db in $DB_NAMES; do
  echo ""
  echo ">> [${db}] 检查/创建数据库"
  # 查 pg_database 判断是否已存在（CREATE DATABASE 不支持 IF NOT EXISTS，故手动判断）
  exists="$(super_psql -tAc "SELECT 1 FROM pg_database WHERE datname = '${db}'")"
  if [ "$exists" = "1" ]; then
    echo "   已存在，跳过创建"
  else
    # 指定 OWNER 为应用角色，使其在库内拥有 public 模式建表权限（PG15+ 非属主默认不可写 public）
    super_psql -c "CREATE DATABASE \"${db}\" OWNER \"${APP_ROLE}\" ENCODING 'UTF8';"
    echo "   已创建（owner=${APP_ROLE}）"
  fi

  echo ">> [${db}] 执行 schema.sql 初始化表结构"
  # 用应用角色连到目标库执行；ON_ERROR_STOP=1 保证任一语句失败即整体失败
  PGPASSWORD="$APP_PASSWORD" psql -v ON_ERROR_STOP=1 -q \
    -h "$PGHOST" -p "$PGPORT" -U "$APP_ROLE" -d "${db}" -f "$SQL_FILE"
  echo "   [${db}] 初始化完成"
done

echo ""
echo ">> 全部完成。"
# 提示：schema.sql 只建「逻辑表」。若启用 ShardingSphere 分表，物理子表（如 im_user_0..N、
#       im_group_message_0..255、im_outbox_0..255）需按分片规则另行生成，本脚本不负责。
