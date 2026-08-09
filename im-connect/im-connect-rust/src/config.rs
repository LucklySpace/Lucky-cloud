//! 服务端配置——字段与 springboot `--lucky.im.connect.netty.*` 参数一一对应，
//! 保证同一套调优参数（30w 压测验证过的）可直接平移。

use std::collections::HashMap;

/// IMRegisterUser 的 driver 子结构（Redis 路由 JSON 值）。
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct Driver {
    pub request_id: String,
    #[serde(rename = "type")]
    pub device_type: String,
    pub broker_id: String,
    pub timestamp: String,
}

/// Redis 路由值：`im:user:{userId}` → IMRegisterUser JSON。
#[derive(Debug, Clone, Default, serde::Serialize, serde::Deserialize)]
pub struct RegisterUser {
    pub user_id: String,
    pub token: Option<String>,
    pub broker_id: Option<String>,
    pub drivers: HashMap<String, Driver>,
}

impl RegisterUser {
    /// 所有在线 broker 的并集（多端分连不同节点时取并集）。
    pub fn all_broker_ids(&self) -> Vec<String> {
        let mut set: Vec<String> = Vec::new();
        for d in self.drivers.values() {
            if !d.broker_id.is_empty() && !set.contains(&d.broker_id) {
                set.push(d.broker_id.clone());
            }
        }
        set
    }
}

/// 服务端配置。
#[derive(Debug, Clone)]
pub struct Config {
    pub host: String,
    /// 监听端口列表（默认 19000-19009 共 10 个）。
    pub ports: Vec<u16>,
    pub ws_path: String,
    /// 心跳超时（毫秒，默认 60000=60s；压测调优结论 heart-beat-time=60000）。
    pub heart_beat_time_ms: u64,
    pub heartbeat_refresh_batch_size: usize,
    pub heartbeat_refresh_flush_interval_ms: u64,
    pub heartbeat_refresh_queue_capacity: usize,
    /// Redis 路由 TTL（秒，默认 120）。
    pub route_ttl_seconds: u64,
    pub redis_url: String,
    pub kafka_bootstrap: String,
    pub kafka_downlink_topic_prefix: String,
    /// 上行业务消息 topic（对齐 im-message `lucky.im.message.kafka.upstream-topic`）。
    pub message_upstream_topic: String,
    /// 上行呼叫信令 topic（对齐 im-live `lucky.im.live.kafka.upstream-topic`）。
    pub live_upstream_topic: String,
    /// 上行分区数（须与 im-message `lucky.im.message.upstream.partition-count` 一致）。
    pub upstream_partition_count: i32,
    /// 设备变更广播开关（903）——压测可关（`device-change-notify-enabled=false`）。
    pub device_change_notify_enabled: bool,
    pub nacos_server_addr: String,
    pub nacos_namespace: String,
    pub nacos_group: String,
    pub broker_id: String,
    pub jwt_secret: String,
    /// 单节点最大连接护栏（0=不限制）。
    pub max_connections: usize,
    /// 握手/鉴权超时（秒）。
    pub handshake_timeout_s: u64,
}

impl Default for Config {
    fn default() -> Self {
        Self {
            host: "0.0.0.0".to_string(),
            ports: (19000..19010).collect(),
            ws_path: "/im".to_string(),
            heart_beat_time_ms: 60_000,
            heartbeat_refresh_batch_size: 30_000,
            heartbeat_refresh_flush_interval_ms: 200,
            heartbeat_refresh_queue_capacity: 262_144,
            route_ttl_seconds: 120,
            redis_url: "redis://127.0.0.1:6379/".to_string(),
            kafka_bootstrap: "127.0.0.1:9092".to_string(),
            kafka_downlink_topic_prefix: "im.connect.downlink.".to_string(),
            message_upstream_topic: "im.message.upstream".to_string(),
            live_upstream_topic: "im.live.upstream".to_string(),
            upstream_partition_count: 64,
            device_change_notify_enabled: true,
            nacos_server_addr: "127.0.0.1:8848".to_string(),
            nacos_namespace: "dev".to_string(),
            nacos_group: "DEFAULT_GROUP".to_string(),
            broker_id: "broker-local".to_string(),
            jwt_secret: "YourVerySecureSuperLongSecretKeyAtLeast32Byte!".to_string(),
            max_connections: 500_000,
            handshake_timeout_s: 10,
        }
    }
}

impl Config {
    /// 从命令行 `--key=value` / `--key value` 覆盖默认值（对齐 springboot 覆盖风格）。
    pub fn from_env() -> Self {
        let mut cfg = Self::default();
        let mut it = std::env::args().skip(1);
        while let Some(arg) = it.next() {
            let (key, val) = match arg.strip_prefix("--") {
                Some(rest) => match rest.split_once('=') {
                    Some((k, v)) => (k.to_string(), v.to_string()),
                    None => {
                        let v = it.next().unwrap_or_default();
                        (rest.to_string(), v)
                    }
                },
                None => continue,
            };
            cfg.apply(&key, &val);
        }
        cfg
    }

    fn apply(&mut self, key: &str, val: &str) {
        match key {
            "host" => self.host = val.to_string(),
            "ports" => {
                self.ports = val
                    .split(',')
                    .filter_map(|p| p.trim().parse().ok())
                    .collect();
            }
            "ws-path" => self.ws_path = val.to_string(),
            "heart-beat-time" => self.heart_beat_time_ms = val.parse().unwrap_or(60_000),
            "heartbeat-refresh-batch-size" => {
                self.heartbeat_refresh_batch_size = val.parse().unwrap_or(30_000);
            }
            "heartbeat-refresh-flush-interval-ms" => {
                self.heartbeat_refresh_flush_interval_ms = val.parse().unwrap_or(200);
            }
            "heartbeat-refresh-queue-capacity" => {
                self.heartbeat_refresh_queue_capacity = val.parse().unwrap_or(262_144);
            }
            "route-ttl-seconds" => self.route_ttl_seconds = val.parse().unwrap_or(120),
            "redis-url" => self.redis_url = val.to_string(),
            "redis-password" => {
                if !val.is_empty() {
                    self.redis_url = format!("redis://:{val}@127.0.0.1:6379/");
                }
            }
            "kafka-bootstrap" => self.kafka_bootstrap = val.to_string(),
            "kafka-downlink-topic-prefix" => self.kafka_downlink_topic_prefix = val.to_string(),
            "message-upstream-topic" => self.message_upstream_topic = val.to_string(),
            "live-upstream-topic" => self.live_upstream_topic = val.to_string(),
            "upstream-partition-count" => {
                self.upstream_partition_count = val.parse().unwrap_or(64);
            }
            "device-change-notify-enabled" => {
                self.device_change_notify_enabled = val.parse().unwrap_or(true);
            }
            "nacos-server-addr" => self.nacos_server_addr = val.to_string(),
            "nacos-namespace" => self.nacos_namespace = val.to_string(),
            "nacos-group" => self.nacos_group = val.to_string(),
            "broker-id" => self.broker_id = val.to_string(),
            "jwt-secret" => self.jwt_secret = val.to_string(),
            "max-connections" => self.max_connections = val.parse().unwrap_or(500_000),
            "handshake-timeout" => self.handshake_timeout_s = val.parse().unwrap_or(10),
            other => eprintln!("[warn] 未知配置项: {other}"),
        }
    }
}
