//! 运行指标——对齐 springboot /health 暴露的字段：
//! nodeConnections / heartbeatTracked / heartbeatRefreshQueue / heartbeatRefreshRejected /
//! heartbeatRefreshCompleted / rejectedConnections / connections。

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;

/// 全局指标（原子计数，无锁）。
#[derive(Default)]
pub struct Metrics {
    /// 当前在线连接（含未注册）。
    pub connections: AtomicU64,
    /// 已注册（进心跳轮）。
    pub node_connections: AtomicU64,
    /// 心跳续期批处理队列积压（Arc：HeartbeatBatcher 独立线程共享）。
    pub refresh_queue: Arc<AtomicU64>,
    /// 心跳续期被拒数（队列满）。
    pub refresh_rejected: Arc<AtomicU64>,
    /// 心跳续期完成总数。
    pub refresh_completed: AtomicU64,
    /// 容量护栏拒绝数。
    pub rejected_connections: AtomicU64,
    /// 下行成功推送数（投入连接出站队列）。
    pub downlink_pushed: AtomicU64,
    /// 下行丢弃数（目标离线 / 出站队列满背压）。
    pub downlink_dropped: AtomicU64,
    /// 上行转发成功数（已确认投递 MQ）。
    pub upstream_forwarded: AtomicU64,
    /// 上行转发失败数（未确认）。
    pub upstream_failed: AtomicU64,
}

impl Metrics {
    pub fn snapshot(&self) -> MetricsSnapshot {
        MetricsSnapshot {
            connections: self.connections.load(Ordering::Relaxed),
            node_connections: self.node_connections.load(Ordering::Relaxed),
            refresh_queue: self.refresh_queue.load(Ordering::Relaxed),
            refresh_rejected: self.refresh_rejected.load(Ordering::Relaxed),
            refresh_completed: self.refresh_completed.load(Ordering::Relaxed),
            rejected_connections: self.rejected_connections.load(Ordering::Relaxed),
            downlink_pushed: self.downlink_pushed.load(Ordering::Relaxed),
            downlink_dropped: self.downlink_dropped.load(Ordering::Relaxed),
            upstream_forwarded: self.upstream_forwarded.load(Ordering::Relaxed),
            upstream_failed: self.upstream_failed.load(Ordering::Relaxed),
        }
    }
}

/// 快照（health 端点序列化用，字段名对齐 springboot /health）。
#[derive(Debug, serde::Serialize)]
pub struct MetricsSnapshot {
    pub connections: u64,
    #[serde(rename = "nodeConnections")]
    pub node_connections: u64,
    #[serde(rename = "heartbeatRefreshQueue")]
    pub refresh_queue: u64,
    #[serde(rename = "heartbeatRefreshRejected")]
    pub refresh_rejected: u64,
    #[serde(rename = "heartbeatRefreshCompleted")]
    pub refresh_completed: u64,
    #[serde(rename = "rejectedConnections")]
    pub rejected_connections: u64,
    #[serde(rename = "downlinkPushed")]
    pub downlink_pushed: u64,
    #[serde(rename = "downlinkDropped")]
    pub downlink_dropped: u64,
    #[serde(rename = "upstreamForwarded")]
    pub upstream_forwarded: u64,
    #[serde(rename = "upstreamFailed")]
    pub upstream_failed: u64,
}

/// 共享指标句柄。
pub type SharedMetrics = Arc<Metrics>;
