//! Redis 用户路由存储——复刻 springboot 的 stringRedisTemplate 用法：
//!   注册：GET im:user:{userId} → 合并 drivers → SET（TTL=routeTtlSeconds）
//!   心跳：批量 EXPIRE 续期（pipeline，对齐 heartbeat-refresh-batch-size/flush-interval-ms）
//!   登出/超时：删除路由 key
//! 值结构：IMRegisterUser JSON（user_id/token/broker_id/drivers）。

use crate::config::Config;
use crate::config::RegisterUser;
use redis::AsyncCommands;
use std::sync::Arc;

pub const USER_CACHE_PREFIX: &str = "im:user:";

/// Redis 路由存储。
///
/// 内部持有 [`redis::aio::ConnectionManager`]——它自身即为**可克隆的并发句柄**：
/// 多任务克隆后在同一条多路复用连接上并发 pipeline，并在断线时自动重连。
/// 因此本类型只需 `#[derive(Clone)]` 并按 `&self` 取用，**绝不能**再套 `Mutex` 串行化——
/// 那会把 50w 连接的注册/续期/清理全部挤到一把锁上（本次重构移除的头号瓶颈）。
#[derive(Clone)]
pub struct RouteStore {
    manager: redis::aio::ConnectionManager,
}

impl RouteStore {
    pub async fn connect(cfg: &Config) -> redis::RedisResult<Self> {
        let client = redis::Client::open(cfg.redis_url.as_str())?;
        let manager = redis::aio::ConnectionManager::new(client).await?;
        Ok(Self { manager })
    }

    /// 读取用户路由（注册时合并 drivers）。
    pub async fn get(&self, user_id: &str) -> redis::RedisResult<Option<RegisterUser>> {
        let key = format!("{USER_CACHE_PREFIX}{user_id}");
        let mut conn = self.manager.clone();
        let json: Option<String> = conn.get(&key).await?;
        Ok(json.and_then(|s| serde_json::from_str(&s).ok()))
    }

    /// 写入用户路由（SET + TTL）。
    pub async fn set(&self, user: &RegisterUser, ttl_seconds: u64) -> redis::RedisResult<()> {
        let key = format!("{USER_CACHE_PREFIX}{}", user.user_id);
        let json = serde_json::to_string(user).unwrap_or_default();
        let mut conn = self.manager.clone();
        let _: () = conn.set_ex(&key, json, ttl_seconds).await?;
        Ok(())
    }

    /// 心跳批量续期（EXPIRE pipeline）——与 springboot routeHeartbeatBatcher 语义一致。
    pub async fn refresh_batch(&self, keys: &[String], ttl_seconds: u64) -> redis::RedisResult<()> {
        if keys.is_empty() {
            return Ok(());
        }
        let mut pipe = redis::pipe();
        for key in keys {
            pipe.expire(key.as_str(), ttl_seconds as i64);
        }
        let mut conn = self.manager.clone();
        let _: () = pipe.query_async(&mut conn).await?;
        Ok(())
    }

    /// 删除用户路由（登出/超时清理）。
    pub async fn delete(&self, user_id: &str) -> redis::RedisResult<()> {
        let key = format!("{USER_CACHE_PREFIX}{user_id}");
        let mut conn = self.manager.clone();
        let _: () = conn.del(&key).await?;
        Ok(())
    }
}

/// 心跳续期批处理器：非阻塞队列 + 定时 flush（对齐 springboot RouteHeartbeatBatcher）。
/// 队列满时拒绝（计数 rejected）并依赖 TTL 兜底，绝不阻塞 EventLoop。
#[derive(Clone)]
pub struct HeartbeatBatcher {
    store: RouteStore,
    ttl_seconds: u64,
    batch_size: usize,
    flush_interval_ms: u64,
    queue: tokio::sync::mpsc::UnboundedSender<String>,
    pub rejected: Arc<std::sync::atomic::AtomicU64>,
    pub queued: Arc<std::sync::atomic::AtomicU64>,
    capacity: usize,
}

impl HeartbeatBatcher {
    pub fn new(
        store: RouteStore,
        cfg: Arc<Config>,
        metrics: crate::metrics::SharedMetrics,
    ) -> Self {
        let (tx, rx) = tokio::sync::mpsc::unbounded_channel();
        let batcher = Self {
            store,
            ttl_seconds: cfg.route_ttl_seconds,
            batch_size: cfg.heartbeat_refresh_batch_size,
            flush_interval_ms: cfg.heartbeat_refresh_flush_interval_ms,
            queue: tx,
            rejected: metrics.refresh_rejected.clone(),
            queued: metrics.refresh_queue.clone(),
            capacity: cfg.heartbeat_refresh_queue_capacity,
        };
        let run_batcher = batcher.clone();
        tokio::spawn(async move { run_batcher.run(rx).await });
        batcher
    }

    /// 投递续期请求（非阻塞；队列满 → rejected 计数，TTL 兜底）。
    pub fn refresh(&self, route_key: Option<&str>) {
        let Some(key) = route_key else { return };
        if self.queued.load(std::sync::atomic::Ordering::Relaxed) >= self.capacity as u64 {
            self.rejected
                .fetch_add(1, std::sync::atomic::Ordering::Relaxed);
            return;
        }
        self.queued
            .fetch_add(1, std::sync::atomic::Ordering::Relaxed);
        let _ = self.queue.send(key.to_string());
    }

    async fn run(self, mut rx: tokio::sync::mpsc::UnboundedReceiver<String>) {
        let mut interval =
            tokio::time::interval(std::time::Duration::from_millis(self.flush_interval_ms));
        interval.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        let mut batch: Vec<String> = Vec::with_capacity(self.batch_size);
        loop {
            tokio::select! {
                _ = interval.tick() => {
                    if !batch.is_empty() {
                        let keys = std::mem::take(&mut batch);
                        self.queued.fetch_sub(keys.len() as u64, std::sync::atomic::Ordering::Relaxed);
                        if let Err(e) = self.store.refresh_batch(&keys, self.ttl_seconds).await {
                            log::warn!("心跳路由批量续期失败: error={e}");
                        }
                    }
                }
                Some(key) = rx.recv() => {
                    if batch.len() < self.batch_size {
                        batch.push(key);
                    } else {
                        // 批已满：立即 flush（保持吞吐）
                        let keys = std::mem::take(&mut batch);
                        batch.push(key);
                        self.queued.fetch_sub(keys.len() as u64, std::sync::atomic::Ordering::Relaxed);
                        if let Err(e) = self.store.refresh_batch(&keys, self.ttl_seconds).await {
                            log::warn!("心跳路由批量续期失败: error={e}");
                        }
                    }
                }
            }
        }
    }
}
