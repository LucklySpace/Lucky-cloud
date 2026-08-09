//! 下行消息消费——对标 springboot `KafkaMessageBrokerService.handleMessage` + `MessageHandler`
//! + `MessageUtils.fanOut`：
//!   消费本 broker 的下行 topic `im.connect.downlink.{brokerId}`（载荷 IMessageWrap JSON）
//!   → 按 `ids` 查本地 `UserChannelMap` → proto 编码一次 → 扇出推送到目标连接。
//!
//! 语义说明：rskafka 无消费者组/位点提交，采用 `StartOffset::Latest`（至多一次）。
//! 进程重启期间的下行消息可能丢失——这对「在线推送」是可接受降级：客户端重连后由 im-message
//! 侧离线补投/按 sequence 拉取补齐（与 springboot 依赖 outbox+离线库兜底同理）。

use crate::channel::{DeviceGroup, Outbound, UserChannelMap};
use crate::config::Config;
use crate::metrics::SharedMetrics;
use crate::proto;
use bytes::Bytes;
use futures::StreamExt;
use rskafka::client::consumer::{StartOffset, StreamConsumerBuilder};
use rskafka::client::partition::UnknownTopicHandling;
use rskafka::client::Client;
use std::sync::Arc;

/// 启动下行消费：为下行 topic 的每个分区各起一个消费流。失败降级（只 warn，不影响连接面）。
pub async fn run(
    client: Arc<Client>,
    cfg: Arc<Config>,
    channels: Arc<UserChannelMap>,
    metrics: SharedMetrics,
) {
    let topic = format!("{}{}", cfg.kafka_downlink_topic_prefix, cfg.broker_id);
    let partitions = partition_count(&client, &topic).await;
    log::info!(
        "下行消费启动: topic={topic} partitions={partitions} startOffset=Latest（至多一次，重启期消息由离线补投兜底）"
    );
    for partition in 0..partitions {
        let pc = match client
            .partition_client(topic.clone(), partition, UnknownTopicHandling::Retry)
            .await
        {
            Ok(pc) => Arc::new(pc),
            Err(e) => {
                log::warn!(
                    "下行分区客户端创建失败(降级): topic={topic} partition={partition} error={e}"
                );
                continue;
            }
        };
        let channels = channels.clone();
        let metrics = metrics.clone();
        let topic_for_log = topic.clone();
        tokio::spawn(async move {
            let mut stream = StreamConsumerBuilder::new(pc, StartOffset::Latest)
                .with_max_wait_ms(500)
                .build();
            while let Some(item) = stream.next().await {
                match item {
                    Ok((rec, _high_watermark)) => {
                        if let Some(payload) = rec.record.value {
                            fan_out(&channels, &metrics, &payload);
                        }
                    }
                    Err(e) => {
                        log::warn!(
                            "下行消费错误: topic={topic_for_log} partition={partition} error={e}"
                        );
                    }
                }
            }
            log::warn!("下行消费流结束: topic={topic_for_log} partition={partition}");
        });
    }
}

/// 查询 topic 分区数；topic 尚不存在或查询失败时回退单分区（首次 produce 后由 Retry 补上）。
async fn partition_count(client: &Client, topic: &str) -> i32 {
    match client.list_topics().await {
        Ok(topics) => topics
            .into_iter()
            .find(|t| t.name == topic)
            .map(|t| t.partitions.len() as i32)
            .filter(|&n| n > 0)
            .unwrap_or(1),
        Err(e) => {
            log::warn!("查询下行 topic 分区数失败，回退单分区: topic={topic} error={e}");
            1
        }
    }
}

/// 下行扇出：解析 IMessageWrap JSON → 按 ids/targetDeviceGroup 查表 → proto 编码一次 → 推送。
/// 对标 `MessageUtils.fanOut`：空目标忽略、离线（无连接）跳过、队列满（背压）跳过由客户端重连补齐。
fn fan_out(channels: &UserChannelMap, metrics: &SharedMetrics, payload: &[u8]) {
    let wrap: serde_json::Value = match serde_json::from_slice(payload) {
        Ok(v) => v,
        Err(e) => {
            log::warn!(
                "下行消息解析失败(丢弃): payloadSize={} reason={e}",
                payload.len()
            );
            return;
        }
    };
    let ids: Vec<&str> = wrap
        .get("ids")
        .and_then(serde_json::Value::as_array)
        .map(|a| a.iter().filter_map(serde_json::Value::as_str).collect())
        .unwrap_or_default();
    if ids.is_empty() {
        return;
    }
    // per-device「按槽推」：targetDeviceGroup 非空且合法时只投该设备槽，否则投该用户全部在线连接。
    let group = wrap
        .get("targetDeviceGroup")
        .and_then(serde_json::Value::as_str)
        .and_then(DeviceGroup::parse);

    // 编码一次、字节共享：所有目标连接零拷贝复用同一份 proto 字节。
    let bytes = Bytes::from(proto::encode_downlink(&wrap));

    for uid in ids {
        match group {
            Some(g) => {
                if let Some(handle) = channels.channel_of_group(uid, g) {
                    push(&handle, &bytes, metrics);
                }
            }
            None => {
                for handle in channels.channels_of(uid) {
                    push(&handle, &bytes, metrics);
                }
            }
        }
    }
}

fn push(handle: &crate::channel::OutboundHandle, bytes: &Bytes, metrics: &SharedMetrics) {
    if handle.try_push(Outbound::binary(bytes.clone())) {
        metrics
            .downlink_pushed
            .fetch_add(1, std::sync::atomic::Ordering::Relaxed);
    } else {
        metrics
            .downlink_dropped
            .fetch_add(1, std::sync::atomic::Ordering::Relaxed);
    }
}
