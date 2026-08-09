//! 设备变更广播（903）——复刻 springboot DeviceChangeNotifier：
//! 注册/登出时查 Redis 该用户所有在线 broker，向每个 broker 的 downlink topic
//! 发布 IMessageWrap{BUSINESS_NOTIFICATION(903)} JSON。
//!
//! 开关 `device-change-notify-enabled=false`（压测/纯在线场景）→ NoopNotifier。

use crate::config::Config;
use crate::proto;
use crate::redis_store::RouteStore;
use std::sync::Arc;

/// 903 广播抽象（异步；失败只记日志，绝不阻塞主链路）。
#[async_trait::async_trait]
pub trait DeviceNotifier: Send + Sync {
    async fn notify_device_changed(&self, user_id: &str, reason: &str);
}

/// 关闭时的空实现（`--device-change-notify-enabled=false`）。
pub struct NoopNotifier;

#[async_trait::async_trait]
impl DeviceNotifier for NoopNotifier {
    async fn notify_device_changed(&self, _user_id: &str, _reason: &str) {
        // 压测/纯在线场景：零开销
    }
}

/// Kafka 实现：查 Redis broker 集合 → 逐 broker 发布 903。
pub struct KafkaNotifier {
    store: RouteStore,
    client: Arc<rskafka::client::Client>,
    topic_prefix: String,
}

impl KafkaNotifier {
    pub async fn new(store: RouteStore, cfg: Arc<Config>) -> anyhow::Result<Self> {
        let client = rskafka::client::ClientBuilder::new(vec![cfg.kafka_bootstrap.clone()])
            .build()
            .await?;
        Ok(Self {
            store,
            client: Arc::new(client),
            topic_prefix: cfg.kafka_downlink_topic_prefix.clone(),
        })
    }

    fn build_payload(&self, user_id: &str, reason: &str) -> String {
        serde_json::json!({
            "code": proto::code::BUSINESS_NOTIFICATION,
            "ids": [user_id],
            "data": {"type": "DEVICE_CHANGED", "reason": reason, "userId": user_id},
            "timestamp": now_ms(),
        })
        .to_string()
    }
}

#[async_trait::async_trait]
impl DeviceNotifier for KafkaNotifier {
    async fn notify_device_changed(&self, user_id: &str, reason: &str) {
        if user_id.is_empty() {
            return;
        }
        let payload = self.build_payload(user_id, reason);
        // 查 Redis 该用户在线 broker（无锁；失败降级：跳过广播）
        let brokers = match self.store.get(user_id).await {
            Ok(Some(u)) => u.all_broker_ids(),
            _ => Vec::new(),
        };
        if brokers.is_empty() {
            return;
        }
        let topic_prefix = self.topic_prefix.clone();
        let client = self.client.clone();
        for broker in brokers {
            let topic = format!("{topic_prefix}{broker}");
            let record = rskafka::record::Record {
                key: Some(user_id.as_bytes().to_vec()),
                value: Some(payload.as_bytes().to_vec()),
                headers: Default::default(),
                timestamp: chrono::Utc::now(),
            };
            // 单分区 produce（rskafka 0.6 API：partition_client + produce）
            match client
                .partition_client(
                    topic.clone(),
                    0,
                    rskafka::client::partition::UnknownTopicHandling::Retry,
                )
                .await
            {
                Ok(pc) => {
                    if let Err(e) = pc
                        .produce(
                            vec![record],
                            rskafka::client::partition::Compression::default(),
                        )
                        .await
                    {
                        log::warn!("903 广播失败: topic={topic} error={e}");
                    }
                }
                Err(e) => log::warn!("903 分区客户端失败: topic={topic} error={e}"),
            }
        }
    }
}

fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}
