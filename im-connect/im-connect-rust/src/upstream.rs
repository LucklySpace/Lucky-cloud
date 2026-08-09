//! 上行消息转发——对标 springboot `ClientInboundMessageHandler` + `ClientUpstreamMessageProcessor`：
//!   客户端业务帧（SINGLE/GROUP/GROUP_OP/MSG_OP/ACK）→ enrich（fromId/brokerId/时间戳）
//!   → 计算会话保序分片键 → 发布到 `im.message.upstream`（VIDEO 走 `im.live.upstream`）
//!   → 依 Broker 确认回 ACK_RESP(301) / SEND_FAILED(304)。
//!
//! 会话保序与 springboot 严格一致：Kafka message key = `String.valueOf(shard)`，
//! shard 由会话键（groupId/单聊 a:b/userId）经 **Java 兼容分片**得出；分区由 **Kafka murmur2**
//! 默认分区器选定——两者都精确复刻，保证同一会话跨 springboot/rust 节点落到同一分区、顺序不乱。

use crate::config::Config;
use crate::proto;
use rskafka::client::partition::{Compression, PartitionClient, UnknownTopicHandling};
use rskafka::client::Client;
use rskafka::record::Record;
use std::collections::BTreeMap;
use std::sync::Arc;

/// 上行业务消息类型码（对标 core IMessageType）。
pub mod code {
    pub const ACK: i64 = 300;
    pub const ACK_RESP: i64 = 301;
    pub const SEND_FAILED: i64 = 304;
    pub const SINGLE_MESSAGE: i64 = 1000;
    pub const GROUP_MESSAGE: i64 = 1001;
    pub const VIDEO_MESSAGE: i64 = 1002;
    pub const GROUP_OPERATION: i64 = 1005;
    pub const MESSAGE_OPERATION: i64 = 1006;
}

/// 是否为需转发的上行业务类型（对标 UPSTREAM_TYPES）。
pub fn is_upstream(code: i64) -> bool {
    matches!(
        code,
        code::SINGLE_MESSAGE
            | code::GROUP_MESSAGE
            | code::VIDEO_MESSAGE
            | code::GROUP_OPERATION
            | code::MESSAGE_OPERATION
            | code::ACK
    )
}

/// 一条待转发的上行消息（客户端 proto 解码后的字段集合）。
pub struct UpstreamMsg<'a> {
    pub code: i64,
    pub request_id: &'a str,
    pub timestamp: i64,
    pub device_type: &'a str,
    pub data: serde_json::Value,
    pub user_id: &'a str,
    pub client_ip: Option<&'a str>,
}

/// 上行发布器：持 Kafka 客户端 + 两个上行 topic 的分区客户端（按分区索引），供按会话键定向 produce。
pub struct UpstreamPublisher {
    broker_id: String,
    message_topic: String,
    live_topic: String,
    partition_count: i32,
    message_partitions: Vec<Arc<PartitionClient>>,
    live_partitions: Vec<Arc<PartitionClient>>,
}

impl UpstreamPublisher {
    pub async fn new(client: &Client, cfg: &Config) -> anyhow::Result<Self> {
        let message_topic = cfg.message_upstream_topic.clone();
        let live_topic = cfg.live_upstream_topic.clone();
        let partition_count = cfg.upstream_partition_count.max(1);
        let message_partitions = open_partitions(client, &message_topic, partition_count).await;
        let live_partitions = open_partitions(client, &live_topic, partition_count).await;
        Ok(Self {
            broker_id: cfg.broker_id.clone(),
            message_topic,
            live_topic,
            partition_count,
            message_partitions,
            live_partitions,
        })
    }

    /// 转发一条上行消息，返回 Broker 是否确认接收（用于回执 ACK_RESP / SEND_FAILED）。
    ///
    /// `msg.data` 为客户端 proto 解出的消息体 JSON；enrich 后与信封一起序列化为 IMessageWrap JSON 发布。
    pub async fn forward(&self, msg: UpstreamMsg<'_>) -> bool {
        let video = msg.code == code::VIDEO_MESSAGE;
        let shard = if video {
            0
        } else {
            resolve_shard(&msg.data, msg.user_id, self.partition_count)
        };
        // Kafka message key = String.valueOf(shard)（video 优先 roomId）
        let key = if video {
            msg.data
                .get("roomId")
                .and_then(json_as_string)
                .unwrap_or_else(|| shard.to_string())
        } else {
            shard.to_string()
        };

        // enrich：metadata.fromId=userId（权威）、brokerId；补 requestId/timestamp/clientIp；token 不下发。
        let mut metadata = BTreeMap::new();
        metadata.insert("fromId".to_string(), msg.user_id.to_string());
        metadata.insert("brokerId".to_string(), self.broker_id.clone());
        let wrap = serde_json::json!({
            "code": msg.code,
            "requestId": msg.request_id,
            "timestamp": msg.timestamp,
            "deviceType": msg.device_type,
            "clientIp": msg.client_ip,
            "data": msg.data,
            "metadata": metadata,
        });
        let payload = serde_json::to_vec(&wrap).unwrap_or_default();

        // 分区 = Kafka 默认分区器：toPositive(murmur2(key_bytes)) % partitions（复刻，保证跨节点一致）
        let partitions = if video {
            &self.live_partitions
        } else {
            &self.message_partitions
        };
        let topic = if video {
            &self.live_topic
        } else {
            &self.message_topic
        };
        if partitions.is_empty() {
            log::warn!("上行发布跳过：topic={topic} 无可用分区客户端");
            return false;
        }
        let idx = kafka_partition(key.as_bytes(), partitions.len() as i32) as usize;
        let record = Record {
            key: Some(key.into_bytes()),
            value: Some(payload),
            headers: BTreeMap::new(),
            timestamp: chrono::DateTime::from_timestamp_millis(msg.timestamp).unwrap_or_default(),
        };
        match partitions[idx]
            .produce(vec![record], Compression::NoCompression)
            .await
        {
            Ok(_) => true,
            Err(e) => {
                log::warn!("上行发布失败: topic={topic} partition={idx} error={e}");
                false
            }
        }
    }
}

/// 打开 topic 每个分区的 PartitionClient；topic 不存在的分区跳过（Retry 建连由首次 produce 触发）。
async fn open_partitions(client: &Client, topic: &str, count: i32) -> Vec<Arc<PartitionClient>> {
    let mut v = Vec::with_capacity(count as usize);
    for p in 0..count {
        match client
            .partition_client(topic.to_string(), p, UnknownTopicHandling::Retry)
            .await
        {
            Ok(pc) => v.push(Arc::new(pc)),
            Err(e) => log::warn!("上行分区客户端创建失败: topic={topic} partition={p} error={e}"),
        }
    }
    v
}

/// 会话保序分片（对标 ClientUpstreamMessageProcessor.resolveShard + ConversationKeyResolver）。
fn resolve_shard(data: &serde_json::Value, user_id: &str, n: i32) -> i32 {
    if n <= 1 {
        return 0;
    }
    if let Some(obj) = data.as_object() {
        if let Some(gid) = obj.get("groupId").and_then(json_as_string) {
            if !gid.is_empty() {
                return partition_of(&gid, n);
            }
        }
        let from = obj
            .get("fromId")
            .and_then(json_as_string)
            .unwrap_or_else(|| user_id.to_string());
        if let Some(to) = obj.get("toId").and_then(json_as_string) {
            if !from.is_empty() && !to.is_empty() {
                return partition_of(&single_conversation_key(&from, &to), n);
            }
        }
    }
    partition_of(user_id, n)
}

/// 单聊会话键：较小者在前（对标 ConversationKeyResolver.singleConversationKey）。
fn single_conversation_key(a: &str, b: &str) -> String {
    if a <= b {
        format!("{a}:{b}")
    } else {
        format!("{b}:{a}")
    }
}

/// partitionOf（对标 SessionPartitionResolver）：可解析为 Long → floorMod(long)；否则 floorMod(JavaHash)。
fn partition_of(s: &str, n: i32) -> i32 {
    let t = s.trim();
    if t.is_empty() || n <= 1 {
        return 0;
    }
    if let Ok(v) = t.parse::<i64>() {
        return v.rem_euclid(n as i64) as i32;
    }
    java_string_hash(t).rem_euclid(n)
}

/// Java `String.hashCode()`：`h = 31*h + c`，c 为 UTF-16 码元（含代理对，故用 encode_utf16）。
fn java_string_hash(s: &str) -> i32 {
    let mut h: i32 = 0;
    for u in s.encode_utf16() {
        h = h.wrapping_mul(31).wrapping_add(u as i32);
    }
    h
}

/// Kafka 默认分区器：`toPositive(murmur2(key)) % numPartitions`（复刻 org.apache.kafka.common.utils.Utils）。
fn kafka_partition(key: &[u8], num_partitions: i32) -> i32 {
    (murmur2(key) & 0x7fff_ffff) % num_partitions
}

/// Kafka murmur2（org.apache.kafka.common.utils.Utils.murmur2 的精确复刻）。
fn murmur2(data: &[u8]) -> i32 {
    let length = data.len() as i32;
    let seed: u32 = 0x9747b28c;
    let m: u32 = 0x5bd1e995;
    let r: u32 = 24;
    let mut h: u32 = seed ^ (length as u32);
    let length4 = (length / 4) as usize;
    for i in 0..length4 {
        let i4 = i * 4;
        let mut k: u32 = (data[i4] as u32 & 0xff)
            + ((data[i4 + 1] as u32 & 0xff) << 8)
            + ((data[i4 + 2] as u32 & 0xff) << 16)
            + ((data[i4 + 3] as u32 & 0xff) << 24);
        k = k.wrapping_mul(m);
        k ^= k >> r;
        k = k.wrapping_mul(m);
        h = h.wrapping_mul(m);
        h ^= k;
    }
    let tail = (length & !3) as usize;
    match length % 4 {
        3 => {
            h ^= (data[tail + 2] as u32 & 0xff) << 16;
            h ^= (data[tail + 1] as u32 & 0xff) << 8;
            h ^= data[tail] as u32 & 0xff;
            h = h.wrapping_mul(m);
        }
        2 => {
            h ^= (data[tail + 1] as u32 & 0xff) << 8;
            h ^= data[tail] as u32 & 0xff;
            h = h.wrapping_mul(m);
        }
        1 => {
            h ^= data[tail] as u32 & 0xff;
            h = h.wrapping_mul(m);
        }
        _ => {}
    }
    h ^= h >> 13;
    h = h.wrapping_mul(m);
    h ^= h >> 15;
    h as i32
}

/// JSON 值取字符串（字符串原样；数字转字符串——ID 常以数字或字符串两种形态出现）。
fn json_as_string(v: &serde_json::Value) -> Option<String> {
    match v {
        serde_json::Value::String(s) => Some(s.clone()),
        serde_json::Value::Number(n) => Some(n.to_string()),
        _ => None,
    }
}

/// 构造回执帧（ACK_RESP / SEND_FAILED）的 proto 字节。
pub fn ack_resp(request_id: &str, origin_code: i64) -> Vec<u8> {
    let wrap = serde_json::json!({
        "code": code::ACK_RESP,
        "requestId": request_id,
        "data": {"status": "accepted", "originCode": origin_code, "requestId": request_id},
    });
    proto::encode_downlink(&wrap)
}

pub fn send_failed(request_id: &str, origin_code: i64, reason: &str) -> Vec<u8> {
    let wrap = serde_json::json!({
        "code": code::SEND_FAILED,
        "requestId": request_id,
        "data": {"requestId": request_id, "originCode": origin_code, "reason": reason},
    });
    proto::encode_downlink(&wrap)
}

#[cfg(test)]
mod tests {
    use super::*;

    // ============================================================================
    // 跨语言一致性 golden 值——由 **真实 Java `String.hashCode()` + 真实 Kafka
    // `org.apache.kafka.common.utils.Utils.murmur2` + 真实 `ConversationKeyResolver`/
    // `SessionPartitionResolver`** 生成（见 scratchpad/javaref/GenShardGolden.java）。
    // 逐值对齐即证明 rust 上行的会话保序分区与 springboot 完全一致（同会话同分区、不乱序）。
    // ============================================================================

    #[test]
    fn java_string_hash_matches_real_java() {
        // 值取自真实 Java `s.hashCode()`
        assert_eq!(java_string_hash(""), 0);
        assert_eq!(java_string_hash("a"), 97);
        assert_eq!(java_string_hash("ab"), 3105);
        assert_eq!(java_string_hash("kafka"), 101807910);
        assert_eq!(java_string_hash("10001:10002"), 443293163);
        assert_eq!(java_string_hash("0"), 48);
        assert_eq!(java_string_hash("63"), 1725);
        assert_eq!(java_string_hash("你好"), 652829); // UTF-16 码元，验非 ASCII 一致
    }

    #[test]
    fn murmur2_matches_real_kafka() {
        // 值取自真实 Kafka `Utils.murmur2(s.getBytes(UTF-8))`
        assert_eq!(murmur2(b""), 275646681);
        assert_eq!(murmur2(b"a"), -1563381124);
        assert_eq!(murmur2(b"ab"), 316155434);
        assert_eq!(murmur2(b"kafka"), -798503068);
        assert_eq!(murmur2(b"10001:10002"), 1018523827);
        assert_eq!(murmur2(b"0"), 971027396);
        assert_eq!(murmur2(b"63"), 548637756);
        assert_eq!(murmur2("你好".as_bytes()), 183567948); // UTF-8 字节
    }

    #[test]
    fn single_key_is_ordered() {
        assert_eq!(single_conversation_key("10002", "10001"), "10001:10002");
        assert_eq!(single_conversation_key("10001", "10002"), "10001:10002");
    }

    #[test]
    fn resolve_shard_matches_real_java() {
        // shard 值取自真实 `ConversationKeyResolver`/`SessionPartitionResolver`（N=64）
        let single = |from: &str, to: &str| {
            resolve_shard(
                &serde_json::json!({"fromId": from, "toId": to}),
                "ignored",
                64,
            )
        };
        assert_eq!(single("10001", "10002"), 43);
        assert_eq!(single("10002", "10001"), 43); // 顺序无关
        assert_eq!(single("20003", "10007"), 51);
        assert_eq!(single("abc", "xyz"), 1);
        // group：data 带 groupId
        assert_eq!(
            resolve_shard(&serde_json::json!({"groupId": "500100"}), "u", 64),
            4
        );
        assert_eq!(
            resolve_shard(&serde_json::json!({"groupId": "999999999999"}), "u", 64),
            63
        );
        // user：data 无会话字段，回退 userId 分片
        assert_eq!(
            resolve_shard(&serde_json::json!({}), "1800000000001", 64),
            1
        );
        assert_eq!(resolve_shard(&serde_json::json!({}), "lt-smoke-1", 64), 14);
    }

    #[test]
    fn end_to_end_partition_matches_real_kafka() {
        // 复合链路：shard → key=String.valueOf(shard) → Kafka murmur2 分区，全部对齐真实 Java+Kafka。
        let part = |data: serde_json::Value, uid: &str| {
            let shard = resolve_shard(&data, uid, 64);
            kafka_partition(shard.to_string().as_bytes(), 64)
        };
        assert_eq!(
            part(serde_json::json!({"fromId": "10001", "toId": "10002"}), "u"),
            42
        );
        assert_eq!(
            part(serde_json::json!({"fromId": "20003", "toId": "10007"}), "u"),
            4
        );
        assert_eq!(
            part(serde_json::json!({"fromId": "abc", "toId": "xyz"}), "u"),
            15
        );
        assert_eq!(part(serde_json::json!({"groupId": "500100"}), "u"), 33);
        assert_eq!(
            part(serde_json::json!({"groupId": "999999999999"}), "u"),
            60
        );
        assert_eq!(part(serde_json::json!({}), "1800000000001"), 15);
        assert_eq!(part(serde_json::json!({}), "lt-smoke-1"), 47);
    }
}
