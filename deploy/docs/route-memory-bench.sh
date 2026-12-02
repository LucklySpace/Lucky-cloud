#!/usr/bin/env bash
#
# 在线路由表内存实测：把 N 条相同的 slim 路由值分别灌成
#   (A) 旧 String 键   im:user:{i}          （每键带 120s TTL）
#   (B) 新 Hash 分桶   im:route:{i%BUCKETS} field={i}（每字段带 120s HEXPIRE 字段级 TTL）
# 分别采样 used_memory，打印 before/after 对比。用于校准「顶层 keyspace 开销消除」的真实收益。
#
# ⚠️ 会 FLUSHDB 指定的 DB（默认 15）。务必指向**专用/测试** Redis 或空闲 DB，切勿对生产库运行。
# ⚠️ 依赖 Redis ≥ 7.4（HEXPIRE/HPEXPIRE）。
#
# 用法:
#   REDIS_HOST=127.0.0.1 REDIS_PORT=6379 REDIS_PASS=xxx N=1000000 BUCKETS=16384 DB=15 \
#     bash deploy/docs/route-memory-bench.sh
set -euo pipefail

REDIS_HOST="${REDIS_HOST:-127.0.0.1}"
REDIS_PORT="${REDIS_PORT:-6379}"
REDIS_PASS="${REDIS_PASS:-}"
N="${N:-1000000}"
BUCKETS="${BUCKETS:-16384}"      # 须与 RouteKeys.BUCKET_COUNT 一致才有可比性
DB="${DB:-15}"
TTL_MS="${TTL_MS:-120000}"

CLI=(redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" -n "$DB")
[[ -n "$REDIS_PASS" ]] && CLI+=(-a "$REDIS_PASS")

# 代表性 slim 路由值（单端 DESKTOP driver + 用户级 broker），近似 connect 类型化写出的体量
VALUE='["com.xy.lucky.core.model.IMRouteValue",{"brokerId":"broker-01","drivers":["java.util.HashMap",{"DESKTOP":["com.xy.lucky.core.model.IMRouteValue$Driver",{"deviceType":"mac","brokerId":"broker-01","loginTime":"1752000000000"}]}]}]'

used_memory() { "${CLI[@]}" INFO memory | awk -F: '/^used_memory:/{gsub(/\r/,"",$2); print $2}'; }
human()       { "${CLI[@]}" INFO memory | awk -F: '/^used_memory_human:/{gsub(/\r/,"",$2); print $2}'; }

echo ">>> target: $REDIS_HOST:$REDIS_PORT db=$DB  N=$N  BUCKETS=$BUCKETS  ttl=${TTL_MS}ms"
"${CLI[@]}" COMMAND DOCS HEXPIRE >/dev/null 2>&1 || { echo "!! 该 Redis 不支持 HEXPIRE（需 ≥7.4），中止"; exit 1; }

echo ">>> FLUSHDB $DB (baseline)"; "${CLI[@]}" FLUSHDB >/dev/null
BASE=$(used_memory); echo "    baseline used_memory=$BASE ($(human))"

# ---------- (A) String 键 ----------
echo ">>> loading (A) String keys im:user:{i} ..."
{
  for ((i=0; i<N; i++)); do
    printf 'SET im:user:%d %s PX %d\n' "$i" "$VALUE" "$TTL_MS"
  done
} | "${CLI[@]}" --pipe >/dev/null
A=$(used_memory); ACOUNT=$("${CLI[@]}" DBSIZE)
echo "    (A) String: used_memory=$A ($(human))  dbsize=$ACOUNT  delta=$((A-BASE)) bytes"

echo ">>> FLUSHDB $DB"; "${CLI[@]}" FLUSHDB >/dev/null

# ---------- (B) Hash 分桶 + 字段级 TTL ----------
echo ">>> loading (B) Hash buckets im:route:{i%%BUCKETS} field={i} (+HPEXPIRE) ..."
{
  for ((i=0; i<N; i++)); do
    b=$((i % BUCKETS))
    printf 'HSET im:route:%d %d %s\n' "$b" "$i" "$VALUE"
    printf 'HPEXPIRE im:route:%d %d FIELDS 1 %d\n' "$b" "$TTL_MS" "$i"
  done
} | "${CLI[@]}" --pipe >/dev/null
B=$(used_memory); BCOUNT=$("${CLI[@]}" DBSIZE)
echo "    (B) Hash:   used_memory=$B ($(human))  top-level-keys=$BCOUNT  delta=$((B-BASE)) bytes"

# ---------- 对比 ----------
echo ""
echo "================ 对比（相同 $N 条路由 + 120s TTL） ================"
printf "  %-22s %s\n" "String 键净增(bytes):" "$((A-BASE))"
printf "  %-22s %s\n" "Hash 分桶净增(bytes):" "$((B-BASE))"
if [[ $((A-BASE)) -gt 0 ]]; then
  printf "  %-22s %s%%\n" "节省比例:" "$(awk "BEGIN{printf \"%.1f\", (($A-$BASE)-($B-$BASE))/($A-$BASE)*100}")"
  printf "  %-22s %s\n"  "每条节省(bytes):" "$(awk "BEGIN{printf \"%.1f\", (($A-$BASE)-($B-$BASE))/$N}")"
fi
echo "  提示：value>64B 且 6k 字段/桶 → 桶为 hashtable 编码，listpack 压缩不生效；收益来自顶层 keyspace+expires 开销消除。"
echo ">>> 采样完成。（如需保留数据请自行检查，否则可 FLUSHDB $DB 清理）"
