//! im-connect Rust 服务端入口——完全复刻 springboot 版：
//!   WS 多端口接入（JWT 校验）→ Redis 路由（注册/批量续期/清理）→ 心跳时间轮
//!   → Kafka 903 广播 → Nacos 注册 + 心跳 → /health 指标端点。
//!
//! 用法（参数对齐 springboot `--lucky.im.connect.netty.*` 覆盖风格）：
//!   cargo run --release -- --heart-beat-time 60000 --ports 19000,19001 --device-change-notify-enabled false
//! 本地依赖：Redis 127.0.0.1:6379、Kafka 127.0.0.1:9092、Nacos 127.0.0.1:8848（可选）

mod channel;
mod config;
mod downlink;
mod heartbeat;
mod jwt;
mod metrics;
mod nacos;
mod notify;
mod proto;
mod redis_store;
mod server;
mod session;
mod upstream;
mod ws;

/// 全局分配器：mimalloc（降每连接常驻内存的碎片，见 Cargo.toml 说明）。
#[global_allocator]
static GLOBAL: mimalloc::MiMalloc = mimalloc::MiMalloc;

use config::Config;
use heartbeat::HeartbeatWheel;
use metrics::Metrics;
use notify::{DeviceNotifier, KafkaNotifier, NoopNotifier};
use redis_store::{HeartbeatBatcher, RouteStore};
use server::{serve_port, ServerContext};
use std::sync::Arc;

// 不硬编码 worker 线程数：tokio 默认取 CPU 核数。硬编码 8 会在 4 核机上 2 倍超订，
// 白白多占线程栈（每线程 ~2MB）并加剧调度抖动；跟随核数在 4c 与多核机上都最优。
#[tokio::main(flavor = "multi_thread")]
async fn main() -> anyhow::Result<()> {
    env_logger::Builder::from_env(env_logger::Env::default().default_filter_or("info")).init();
    let cfg = Arc::new(Config::from_env());
    log::info!(
        "im-connect-rust 启动: ports={:?} heartBeatTime={}ms routeTtl={}s maxConnections={} 903={}",
        cfg.ports,
        cfg.heart_beat_time_ms,
        cfg.route_ttl_seconds,
        cfg.max_connections,
        cfg.device_change_notify_enabled
    );

    // Redis 路由存储（RouteStore 内部即可克隆的并发句柄，无需外层 Mutex）
    let store = RouteStore::connect(&cfg).await?;
    log::info!("Redis 连接成功: {}", cfg.redis_url);

    // 心跳续期批处理器
    let metrics = Arc::new(Metrics::default());
    let batcher = Arc::new(HeartbeatBatcher::new(
        RouteStore::connect(&cfg).await?,
        cfg.clone(),
        metrics.clone(),
    ));

    // 心跳时间轮
    let wheel = HeartbeatWheel::new(1000, cfg.heart_beat_time_ms);
    let wheel_task = wheel.clone();
    tokio::spawn(async move { wheel_task.run_loop().await });

    // 903 广播（Kafka 或 Noop）
    let notifier: Arc<dyn DeviceNotifier> = if cfg.device_change_notify_enabled {
        match KafkaNotifier::new(RouteStore::connect(&cfg).await?, cfg.clone()).await {
            Ok(k) => {
                log::info!("Kafka 903 广播就绪: {}", cfg.kafka_bootstrap);
                Arc::new(k)
            }
            Err(e) => {
                log::warn!("Kafka 不可用，903 降级为 Noop: {e}");
                Arc::new(NoopNotifier)
            }
        }
    } else {
        Arc::new(NoopNotifier)
    };

    // 本地用户连接映射（下行投递落点）
    let channels = channel::UserChannelMap::new();

    // 上下行 MQ（核心功能，与 903 开关无关）：共用一个 Kafka 客户端建下行消费 + 上行发布器。
    // Kafka 不可用时降级为 warn，不阻断连接面（上行回执失败、下行不投递）。
    let upstream = match rskafka::client::ClientBuilder::new(vec![cfg.kafka_bootstrap.clone()])
        .build()
        .await
    {
        Ok(client) => {
            let client = Arc::new(client);
            // 下行消费：消费本 broker 的下行 topic → 查表扇出推送。
            downlink::run(
                client.clone(),
                cfg.clone(),
                channels.clone(),
                metrics.clone(),
            )
            .await;
            // 上行发布器：转发客户端业务消息到 im.message.upstream / im.live.upstream。
            match upstream::UpstreamPublisher::new(&client, &cfg).await {
                Ok(p) => {
                    log::info!(
                        "上行发布器就绪: messageTopic={} liveTopic={} partitions={}",
                        cfg.message_upstream_topic,
                        cfg.live_upstream_topic,
                        cfg.upstream_partition_count
                    );
                    Some(Arc::new(p))
                }
                Err(e) => {
                    log::warn!("上行发布器初始化失败(上行降级): {e}");
                    None
                }
            }
        }
        Err(e) => {
            log::warn!("Kafka 不可用，上下行降级关闭（本节点在线用户收发消息受影响）: {e}");
            None
        }
    };

    // 接入层上下文
    let ctx = Arc::new(ServerContext {
        cfg: cfg.clone(),
        metrics: metrics.clone(),
        wheel,
        store,
        batcher,
        notifier,
        channels,
        upstream,
    });

    // Nacos 注册（每个端口注册一个实例；失败只 warn）。
    // 保留成功注册的句柄，用于退出时优雅注销——否则 Nacos 仍把流量路由到已死节点。
    let nacos_ports = cfg.ports.clone();
    let mut registries = Vec::new();
    for &port in &nacos_ports {
        let reg = nacos::NacosRegistry::new(cfg.clone(), port);
        if let Err(e) = reg.register().await {
            log::warn!("Nacos 注册失败(降级): port={port} error={e}");
        } else {
            let beat = reg.clone();
            tokio::spawn(async move { beat.beat_loop().await });
            registries.push(reg);
        }
    }

    // 多端口监听
    let mut handles = Vec::new();
    for &port in &nacos_ports {
        let ctx = ctx.clone();
        handles.push(tokio::spawn(async move {
            if let Err(e) = serve_port(ctx, port).await {
                log::error!("端口 {port} 监听失败: {e}");
            }
        }));
    }

    // 等待退出信号（Ctrl-C）
    tokio::signal::ctrl_c().await.ok();
    log::info!("收到退出信号，正在优雅关闭");
    // 先从 Nacos 注销所有实例，摘除流量后再退出（避免路由到已死节点）
    for reg in &registries {
        reg.deregister().await;
    }
    // handles 随进程退出自然终止（连接由内核 RST 收尾）；此处不 join 以免卡住退出
    drop(handles);
    Ok(())
}
