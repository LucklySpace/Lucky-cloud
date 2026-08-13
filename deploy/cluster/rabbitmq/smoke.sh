#!/bin/bash
# RabbitMQ 集群冒烟：三节点互认成簇 + 跨节点元数据可见。用法：./smoke.sh
set -euo pipefail
cd "$(dirname "$0")"

echo "== 1/3 等待三节点 healthy =="
for c in lucky-rmq1 lucky-rmq2 lucky-rmq3; do
    until [ "$(docker inspect -f '{{.State.Health.Status}}' "$c" 2>/dev/null)" = "healthy" ]; do
        echo "  等待 $c ..."; sleep 3
    done
done

echo "== 2/3 集群成员（应含 rabbit@rmq1/2/3 共 3 个 running） =="
STATUS=$(docker exec lucky-rmq1 rabbitmqctl cluster_status --formatter json)
RUNNING=$(echo "$STATUS" | python3 -c "import sys,json; print(len(json.load(sys.stdin)['running_nodes']))" 2>/dev/null \
    || docker exec lucky-rmq1 rabbitmqctl cluster_status | grep -c "rabbit@rmq")
echo "  running_nodes=$RUNNING"
[ "$RUNNING" -ge 3 ] || { echo "FAIL: 集群未成形（running=$RUNNING）"; exit 1; }

echo "== 3/3 跨节点元数据：rmq1 建队列，rmq3 应可见 =="
docker exec lucky-rmq1 rabbitmqadmin -u "${RABBITMQ_DEFAULT_USER:-lucky}" -p "${RABBITMQ_DEFAULT_PASS:-lucky}" declare queue name=_smoke durable=true >/dev/null 2>&1 \
    || docker exec lucky-rmq1 rabbitmqctl eval 'rabbit_amqqueue:declare({resource,<<"/">>,queue,<<"_smoke">>},true,false,[],none,<<"smoke">>).' >/dev/null
SEEN=$(docker exec lucky-rmq3 rabbitmqctl list_queues name | grep -c "^_smoke$" || true)
[ "$SEEN" = "1" ] || { echo "FAIL: rmq3 看不到 rmq1 声明的队列"; exit 1; }
docker exec lucky-rmq1 rabbitmqctl delete_queue _smoke >/dev/null
echo "SMOKE-PASS: RabbitMQ 三节点集群正常（连接 HA；队列内容 HA 需 quorum 队列，见 compose 头注）"
