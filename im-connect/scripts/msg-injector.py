#!/usr/bin/env python3
# 下行消息注入器（A 机运行）：向 Kafka im.connect.downlink.{broker} topic 注入下行消息
# （ids 随机选在线用户 lt-0..lt-{MAX}）→ 服务端 downlink 消费扇出 → goload RECV 验证
# 实现：复用 A 机 Kafka 容器 kafka-console-producer 管道喂 JSON（无额外依赖）
import json, os, random, subprocess, sys, time

BOOTSTRAP = "localhost:9092"
TOPIC = sys.argv[1] if len(sys.argv) > 1 else "im.connect.downlink.broker-local"
RATE = float(sys.argv[2]) if len(sys.argv) > 2 else 1.0  # 条/秒
MAX_UID = int(sys.argv[3]) if len(sys.argv) > 3 else 399999  # goload 在线用户上限
INTERVAL = 5  # 每批间隔秒

def main():
    print(f"[msg-injector] 下行注入启动: topic={TOPIC} rate={RATE}/s ids=lt-0..lt-{MAX_UID}", flush=True)
    start = time.time()
    injected = 0
    while True:
        batch = max(1, int(RATE * INTERVAL))
        msgs = []
        for _ in range(batch):
            uid = f"lt-{random.randint(0, MAX_UID)}"
            now = int(time.time() * 1000)
            msgs.append(json.dumps({
                "code": 1000,
                "ids": [uid],
                "requestId": f"down-{now}-{random.randint(0, 99999)}",
                "data": {"type": "SINGLE_MESSAGE", "content": f"downlink-msg-{uid}"},
                "timestamp": now
            }, separators=(",", ":")))
        try:
            proc = subprocess.Popen(
                ["docker", "exec", "-i", "lucky-cloud-kafka",
                 "/opt/kafka/bin/kafka-console-producer.sh",
                 "--bootstrap-server", BOOTSTRAP, "--topic", TOPIC],
                stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            proc.communicate(("\n".join(msgs) + "\n").encode(), timeout=15)
            injected += len(msgs)
        except Exception as e:
            print(f"[msg-injector] 注入失败: {e}", flush=True)
        elapsed = int(time.time() - start)
        print(f"[msg-injector t+{elapsed}s] 注入={injected} 速率={injected/elapsed:.1f}/s", flush=True)
        time.sleep(INTERVAL)

if __name__ == "__main__":
    main()
