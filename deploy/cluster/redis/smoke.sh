#!/bin/bash
# Redis 哨兵冒烟：主写从读 + 哨兵视图；--failover 时演练主故障切换（会 pause 主 8 秒）。
set -euo pipefail
cd "$(dirname "$0")"
PASS="${REDIS_PASSWORD:-$(grep '^REDIS_PASSWORD=' .env 2>/dev/null | cut -d= -f2 || echo lucky)}"
RC() { docker exec "$1" redis-cli -a "$PASS" --no-auth-warning "${@:2}"; }
SC() { docker exec "$1" redis-cli -p 26379 "${@:2}"; }

echo "== 1/4 等待全部容器 healthy =="
for c in lucky-redis-master lucky-redis-replica-1 lucky-redis-replica-2 lucky-redis-sentinel-1 lucky-redis-sentinel-2 lucky-redis-sentinel-3; do
    until [ "$(docker inspect -f '{{.State.Health.Status}}' "$c" 2>/dev/null)" = "healthy" ]; do
        echo "  等待 $c ..."; sleep 3
    done
done

echo "== 2/4 主写从读 =="
RC lucky-redis-master set _smoke "$(date +%s)" >/dev/null
sleep 1
V1=$(RC lucky-redis-master get _smoke)
V2=$(RC lucky-redis-replica-1 get _smoke)
V3=$(RC lucky-redis-replica-2 get _smoke)
{ [ "$V1" = "$V2" ] && [ "$V1" = "$V3" ]; } || { echo "FAIL: 复制不一致 $V1/$V2/$V3"; exit 1; }
echo "  三节点值一致 ✓"

echo "== 3/4 哨兵视图（应看到 1 主 2 从 3 哨兵） =="
SC lucky-redis-sentinel-1 sentinel master mymaster | grep -A1 -E "^(name|num-slaves|num-other-sentinels|flags)$"

if [ "${1:-}" = "--failover" ]; then
    echo "== 4/4 故障切换演练：pause 主 8s，哨兵应自动提升从库 =="
    OLD_MASTER=$(SC lucky-redis-sentinel-1 sentinel get-master-addr-by-name mymaster | head -1)
    docker pause lucky-redis-master
    sleep 12
    NEW_MASTER=$(SC lucky-redis-sentinel-1 sentinel get-master-addr-by-name mymaster | head -1)
    docker unpause lucky-redis-master
    echo "  旧主=$OLD_MASTER 新主=$NEW_MASTER"
    [ "$OLD_MASTER" != "$NEW_MASTER" ] || { echo "FAIL: 未发生切换"; exit 1; }
    echo "  切换成功 ✓（旧主恢复后自动降从）"
else
    echo "== 4/4 跳过故障切换演练（./smoke.sh --failover 可执行） =="
fi
RC lucky-redis-master del _smoke >/dev/null 2>&1 || true
echo "SMOKE-PASS: Redis 哨兵集群正常"
