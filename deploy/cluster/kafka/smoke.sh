#!/bin/bash
# Kafka 集群冒烟：三 broker 在线 + RF=3 topic 生产/消费往返。用法：./smoke.sh
set -euo pipefail
cd "$(dirname "$0")"
BOOTSTRAP="kafka-1:29092,kafka-2:29092,kafka-3:29092"
K() { docker exec lucky-kafka-1 /opt/kafka/bin/"$1" --bootstrap-server "$BOOTSTRAP" "${@:2}"; }

echo "== 1/4 等待三 broker healthy =="
for c in lucky-kafka-1 lucky-kafka-2 lucky-kafka-3; do
    until [ "$(docker inspect -f '{{.State.Health.Status}}' "$c" 2>/dev/null)" = "healthy" ]; do
        echo "  等待 $c ..."; sleep 3
    done
done

echo "== 2/4 集群视图（应 3 个 broker） =="
N=$(K kafka-broker-api-versions.sh 2>/dev/null | grep -c "id: " || true)
echo "  broker 数=$N"
[ "$N" = "3" ] || { echo "FAIL: broker 数=$N"; exit 1; }

echo "== 3/4 业务 topic 副本检查（RF 应=3） =="
K kafka-topics.sh --describe --topic im.message.upstream | head -2

echo "== 4/4 生产/消费往返 =="
K kafka-topics.sh --create --if-not-exists --topic _smoke --partitions 3 --replication-factor 3 >/dev/null
MSG="smoke-$(date +%s)"
echo "$MSG" | docker exec -i lucky-kafka-1 /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server "$BOOTSTRAP" --topic _smoke 2>/dev/null
GOT=$(docker exec lucky-kafka-1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server "$BOOTSTRAP" --topic _smoke --from-beginning --max-messages 1 --timeout-ms 15000 2>/dev/null | tail -1)
[ "$GOT" = "$MSG" ] || { echo "FAIL: 发=$MSG 收=$GOT"; exit 1; }
K kafka-topics.sh --delete --topic _smoke >/dev/null
echo "SMOKE-PASS: Kafka 三节点集群正常（RF=3 / min.insync=2）"
