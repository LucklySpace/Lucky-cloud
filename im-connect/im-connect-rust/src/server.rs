//! WS 接入层——复刻 springboot WebSocketTemplate + AuthHandler + HeartbeatLoginHandler
//! + LoginProcess + HeartBeatProcess 的组合行为：
//!   握手（JWT 校验）→ 注册（Redis 路由 + 903）→ 心跳（时间轮 renew + Redis 批量续期）
//!   → 超时 fire（清理路由 + 断开）→ close 清理。

use crate::channel::{new_outbound, DeviceGroup, Outbound, OutboundHandle, UserChannelMap};
use crate::config::{Config, RegisterUser};
use crate::heartbeat::{HeartbeatWheel, TimeoutState};
use crate::jwt;
use crate::metrics::SharedMetrics;
use crate::notify::DeviceNotifier;
use crate::proto;
use crate::redis_store::{HeartbeatBatcher, RouteStore};
use crate::session::Session;
use crate::upstream::{self, UpstreamPublisher};
use crate::ws::{read_frame, write_frame, WS_GUID};
use base64::Engine;
use bytes::Bytes;
use sha1::{Digest, Sha1};
use std::sync::atomic::Ordering;
use std::sync::Arc;
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};
use tokio::net::tcp::OwnedWriteHalf;
use tokio::net::{TcpListener, TcpStream};
use tokio::sync::{mpsc, Notify};

/// 每连接出站队列容量：容纳下行突发；满即背压丢弃（客户端按 sequence 重连补齐）。
const OUTBOUND_CAPACITY: usize = 256;

/// 接入层共享上下文。
///
/// `store` 直接持 [`RouteStore`]（内部即可克隆的并发 Redis 句柄），**不再包 `Mutex`**：
/// 每次取用 `ctx.store.clone()` 得到独立句柄，注册/续期/清理在多路复用连接上真正并发。
pub struct ServerContext {
    pub cfg: Arc<Config>,
    pub metrics: SharedMetrics,
    pub wheel: Arc<HeartbeatWheel>,
    pub store: RouteStore,
    pub batcher: Arc<HeartbeatBatcher>,
    pub notifier: Arc<dyn DeviceNotifier>,
    /// 本地 userId→连接映射（下行投递的落点，对标 springboot UserChannelMap）。
    pub channels: Arc<UserChannelMap>,
    /// 上行转发器（Kafka 不可用时为 None，上行降级丢弃并回执失败）。
    pub upstream: Option<Arc<UpstreamPublisher>>,
}

/// 每端口 accept 循环。
pub async fn serve_port(ctx: Arc<ServerContext>, port: u16) -> anyhow::Result<()> {
    let listener = TcpListener::bind((ctx.cfg.host.as_str(), port)).await?;
    log::info!("WS 监听端口 {port}（路径 {}）", ctx.cfg.ws_path);
    loop {
        let (stream, _) = listener.accept().await?;
        // 小帧长连接禁用 Nagle，降低心跳/注册往返延迟（对齐 springboot childOption TCP_NODELAY=true）。
        let _ = stream.set_nodelay(true);
        let ctx = ctx.clone();
        tokio::spawn(async move {
            if let Err(e) = handle_conn(ctx, stream).await {
                log::debug!("连接处理结束: error={e}");
            }
        });
    }
}

/// 单连接处理：握手 → 业务循环。
///
/// 采用**读写分离 + 单写者**架构（对标 Netty pipeline：入站读、出站由 EventLoop 串行写）：
/// TcpStream 拆为读半/写半，写半交给独立 writer task 从出站队列串行取帧写出；
/// 注册/心跳响应与**下行推送**都经该连接的 [`OutboundHandle`] 投递，杜绝帧交错。
async fn handle_conn(ctx: Arc<ServerContext>, stream: TcpStream) -> anyhow::Result<()> {
    // 容量护栏（对齐 ConnectionLimitHandler：TCP 建立即计数）
    let now_conns = ctx.metrics.connections.fetch_add(1, Ordering::Relaxed) + 1;
    if ctx.cfg.max_connections > 0 && now_conns > ctx.cfg.max_connections as u64 {
        ctx.metrics
            .rejected_connections
            .fetch_add(1, Ordering::Relaxed);
        ctx.metrics.connections.fetch_sub(1, Ordering::Relaxed);
        let mut stream = stream;
        let _ = stream.shutdown().await;
        return Ok(());
    }
    // 读写分离：读半包 BufReader（128B，握手逐行 + 帧读共用，稳态心跳一次填满即够）；
    // 写半移交 writer task。
    let (read_half, mut write_half) = stream.into_split();
    let mut reader = BufReader::with_capacity(128, read_half);

    // ---- 握手：读请求头 + JWT 校验（GET /health 短路返回指标）----
    let user_id = match do_handshake(&mut reader, &mut write_half, &ctx).await {
        HandshakeOutcome::Upgrade(user_id) => user_id,
        HandshakeOutcome::Health => {
            let json = serde_json::to_string(&ctx.metrics.snapshot()).unwrap_or_default();
            let resp = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                json.len(),
                json
            );
            let _ = write_half.write_all(resp.as_bytes()).await;
            let _ = write_half.flush().await;
            ctx.metrics.connections.fetch_sub(1, Ordering::Relaxed);
            return Ok(());
        }
        HandshakeOutcome::Rejected => {
            ctx.metrics.connections.fetch_sub(1, Ordering::Relaxed);
            return Ok(());
        }
    };

    let session = Session::new(user_id);

    // ---- 关闭信号：超时/顶替下线/主动关闭三方共用同一 Arc<Notify>；出站队列 + writer task ----
    let close = Arc::new(Notify::new());
    let (handle, out_rx) = new_outbound(&ctx.channels, OUTBOUND_CAPACITY, close.clone());
    let wheel_state = Arc::new(TimeoutState::new(close.clone()));
    let writer = tokio::spawn(writer_loop(write_half, out_rx));

    // 业务循环。payload 为连接级复用缓冲：增长到历史最大帧后不再分配，稳态心跳零分配。
    let mut payload = Vec::new();
    let mut registered = false;
    // 注册后确定的设备组（关闭时按此组精确移除本连接）。
    let mut group = DeviceGroup::Web;
    // pong 回带的设备类型（注册帧给出，缺省 web）。
    let mut device_type = String::from("web");
    loop {
        tokio::select! {
            frame = read_frame(&mut reader, &mut payload) => {
                let (opcode, len) = match frame {
                    Ok(f) => f,
                    Err(_) => break, // 对端关闭/读错误
                };
                match opcode {
                    0x8 => {
                        // 客户端 close：回 close 后退出（writer 排空关闭帧再关 socket）
                        handle.try_push(Outbound { opcode: 0x8, payload: Bytes::new() });
                        break;
                    }
                    0x9 => {
                        // ping → pong（原样回显）
                        handle.try_push(Outbound { opcode: 0xA, payload: Bytes::copy_from_slice(&payload[..len]) });
                    }
                    0x1 | 0x2 => {
                        let msg = proto::decode(&payload[..len]);
                        match msg.code {
                            proto::code::REGISTER => {
                                if !registered {
                                    device_type = msg.device_type.clone().unwrap_or_else(|| "web".to_string());
                                    group = DeviceGroup::of(&device_type);
                                    // Redis 路由合并写 + 903 + 209 响应（响应经出站队列）
                                    handle_register(&ctx, &session, &msg, &device_type, &handle).await;
                                    // 绑定本地连接映射；顶替同组旧连接则令其下线（对标 UserChannelMap 顶替语义）
                                    if let Some(old) = ctx.channels.add(&session.user_id, group, handle.clone()) {
                                        old.close();
                                    }
                                    registered = true;
                                    ctx.wheel.register(wheel_state.clone()).await;
                                    ctx.metrics.node_connections.fetch_add(1, Ordering::Relaxed);
                                    // 注册帧带 JWT（~300B）撑大 payload，其后只有 ~50B 心跳：缩回小容量。
                                    payload.shrink_to(64);
                                    payload.clear();
                                }
                            }
                            proto::code::HEART_BEAT_PING => {
                                if registered {
                                    ctx.wheel.renew(&wheel_state).await;
                                    ctx.batcher.refresh(Some(&session.route_key));
                                    ctx.metrics.refresh_completed.fetch_add(1, Ordering::Relaxed);
                                    let resp = proto::encode(
                                        proto::code::HEART_BEAT_PONG,
                                        msg.request_id.as_deref(),
                                        Some("心跳成功"),
                                        Some(&device_type),
                                    );
                                    handle.try_push(Outbound::binary(Bytes::from(resp)));
                                }
                            }
                            other if registered && upstream::is_upstream(other) => {
                                // 上行业务消息：解出 data → enrich → 发布 MQ → 依确认回 ACK_RESP/SEND_FAILED。
                                // 发布是异步 IO，spawn 出去不阻塞读循环；回执经出站队列（handle 可 clone/Send）。
                                if let Some(publisher) = ctx.upstream.clone() {
                                    let data = proto::decode_data(&payload[..len]);
                                    let request_id = msg.request_id.clone().unwrap_or_default();
                                    let ts = if msg.timestamp > 0 { msg.timestamp } else { now_ms() as i64 };
                                    let h = handle.clone();
                                    let uid = session.user_id.clone();
                                    let dt = device_type.clone();
                                    let metrics = ctx.metrics.clone();
                                    tokio::spawn(async move {
                                        let ok = publisher
                                            .forward(upstream::UpstreamMsg {
                                                code: other,
                                                request_id: &request_id,
                                                timestamp: ts,
                                                device_type: &dt,
                                                data,
                                                user_id: &uid,
                                                client_ip: None,
                                            })
                                            .await;
                                        let resp = if ok {
                                            metrics.upstream_forwarded.fetch_add(1, Ordering::Relaxed);
                                            upstream::ack_resp(&request_id, other)
                                        } else {
                                            metrics.upstream_failed.fetch_add(1, Ordering::Relaxed);
                                            upstream::send_failed(&request_id, other, "消息发送失败，请重试")
                                        };
                                        h.try_push(Outbound::binary(Bytes::from(resp)));
                                    });
                                }
                            }
                            _ => {
                                // 未注册的业务帧 / 未知 code：忽略（高频路径不打日志）。
                            }
                        }
                    }
                    _ => {}
                }
            }
            _ = close.notified() => {
                // 时间轮到期 / 被顶替下线：唤醒本任务，下方清理路径删 Redis 后断开
                break;
            }
        }
    }

    // ---- 连接关闭清理 ----
    if registered {
        // 精确移除本连接（顶替竞态下不会误删已占槽的新连接）
        ctx.channels
            .remove_if_same(&session.user_id, group, handle.id);
        // 时间轮标记失效（避免旧 deadline 槽到期时重复触发 + tracked 二次自减）
        ctx.wheel.unregister(&wheel_state).await;
        ctx.metrics.node_connections.fetch_sub(1, Ordering::Relaxed);
        // 登出清理 Redis 路由 + 903 通知（best-effort）
        let uid = session.user_id.clone();
        let store = ctx.store.clone();
        tokio::spawn(async move {
            if let Err(e) = store.delete(&uid).await {
                log::warn!("登出清理路由失败: user={uid} error={e}");
            }
        });
        if ctx.cfg.device_change_notify_enabled {
            let notifier = ctx.notifier.clone();
            let uid = session.user_id.clone();
            tokio::spawn(async move {
                notifier.notify_device_changed(&uid, "logout").await;
            });
        }
    }
    ctx.metrics.connections.fetch_sub(1, Ordering::Relaxed);
    // 丢弃出站句柄 → 出站队列关闭 → writer task 排空后关 socket 退出
    drop(handle);
    let _ = writer.await;
    Ok(())
}

/// 连接写半的单写者循环：从出站队列串行取帧写 socket；队列关闭（所有句柄丢弃）后关闭连接退出。
async fn writer_loop(mut write_half: OwnedWriteHalf, mut rx: mpsc::Receiver<Outbound>) {
    while let Some(out) = rx.recv().await {
        if write_frame(&mut write_half, out.opcode, &out.payload)
            .await
            .is_err()
        {
            break; // 写失败：对端已断，退出
        }
    }
    let _ = write_half.shutdown().await;
}

/// 注册处理：Redis 路由合并写 + 903 广播 + 209 响应（响应经出站队列投递）。
async fn handle_register(
    ctx: &ServerContext,
    session: &Session,
    msg: &proto::Message,
    device_type: &str,
    handle: &OutboundHandle,
) {
    // token 校验（注册帧带 token 时复验；握手已验过，这里做二次确认）
    if let Some(token) = &msg.token {
        if jwt::validate_access_token(token, &ctx.cfg.jwt_secret).is_none() {
            log::warn!("注册 token 无效: user={}", session.user_id);
            return;
        }
    }
    let ttl = ctx.cfg.route_ttl_seconds;

    // Redis 路由：GET → 合并 driver → SET（无锁；克隆句柄在多路复用连接上并发）
    let mut user = ctx
        .store
        .get(&session.user_id)
        .await
        .ok()
        .flatten()
        .unwrap_or_else(|| RegisterUser {
            user_id: session.user_id.clone(),
            ..Default::default()
        });
    user.token = Some(
        msg.token
            .clone()
            .unwrap_or_else(|| "handshake-token".to_string()),
    );
    user.broker_id = Some(ctx.cfg.broker_id.clone());
    user.drivers.insert(
        device_type.to_uppercase(),
        crate::config::Driver {
            request_id: msg
                .request_id
                .clone()
                .unwrap_or_else(|| format!("login-{}", session.user_id)),
            device_type: device_type.to_string(),
            broker_id: ctx.cfg.broker_id.clone(),
            timestamp: now_ms().to_string(),
        },
    );
    let drivers = user.drivers.len();
    if let Err(e) = ctx.store.set(&user, ttl).await {
        log::warn!("注册写路由失败: user={} error={e}", session.user_id);
    }

    // 903 设备变更广播（best-effort）
    if ctx.cfg.device_change_notify_enabled {
        let notifier = ctx.notifier.clone();
        let uid = session.user_id.clone();
        tokio::spawn(async move {
            notifier.notify_device_changed(&uid, "login").await;
        });
    }

    // 209 注册成功响应（经出站队列，由 writer task 串行写出）
    let resp = proto::encode(
        proto::code::REGISTER_SUCCESS,
        msg.request_id.as_deref(),
        Some("注册成功"),
        Some(device_type),
    );
    handle.try_push(Outbound::binary(Bytes::from(resp)));
    log::info!(
        "注册成功: user={} deviceType={} brokerId={} drivers={}",
        session.user_id,
        device_type,
        ctx.cfg.broker_id,
        drivers
    );
}

/// 当前 Unix 毫秒时间戳。
fn now_ms() -> u128 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or_default()
}

/// 握手结果。
enum HandshakeOutcome {
    /// 升级成功：携带 JWT 校验出的 userId。
    Upgrade(String),
    /// GET /health：已返回指标，调用方直接关闭。
    Health,
    /// 校验失败。
    Rejected,
}

/// HTTP/WS 握手：读请求头 → GET /health 短路 → 提取 token → JWT 校验 → 101 响应。
///
/// 泛型于 `AsyncBufRead + AsyncWrite`，握手期逐行缓冲读取（`read_until('\n')`）到空行为止，
/// 头部体积上限 8KB 防滥用；替代原「每字节一次 `read` 系统调用」的低效写法。
async fn do_handshake<R, W>(reader: &mut R, writer: &mut W, ctx: &ServerContext) -> HandshakeOutcome
where
    R: tokio::io::AsyncBufRead + Unpin,
    W: AsyncWriteExt + Unpin,
{
    let cfg = &ctx.cfg;
    let mut head = String::with_capacity(512);
    let mut line = Vec::with_capacity(128);
    let mut key = String::new();
    let mut token = String::new();
    loop {
        line.clear();
        match reader.read_until(b'\n', &mut line).await {
            Ok(0) => return HandshakeOutcome::Rejected, // 对端在头部结束前关闭
            Ok(_) => {}
            Err(_) => return HandshakeOutcome::Rejected,
        }
        head.push_str(&String::from_utf8_lossy(&line));
        if head.len() > 8192 {
            return HandshakeOutcome::Rejected;
        }
        // 空行（CRLF 或裸 LF）标志请求头结束
        if line == b"\r\n" || line == b"\n" {
            break;
        }
    }
    let first_line = head.lines().next().unwrap_or_default();
    // /health 短路（对齐 springboot connectHealthHandler）
    if first_line.contains(" /health") {
        return HandshakeOutcome::Health;
    }
    // 提取 token（GET /im?token=...&deviceType=...）
    if let Some(q) = first_line.split(' ').nth(1) {
        if let Some(t) = q.split("token=").nth(1) {
            token = t.split('&').next().unwrap_or("").to_string();
        }
    }
    // 提取 Sec-WebSocket-Key
    for line in head.lines() {
        if let Some((k, v)) = line.split_once(':') {
            if k.trim().eq_ignore_ascii_case("sec-websocket-key") {
                key = v.trim().to_string();
            }
        }
    }
    if key.is_empty() {
        return HandshakeOutcome::Rejected;
    }

    // JWT 校验（HS256 + exp + token_use）
    let Some(claims) = jwt::validate_access_token(&token, &cfg.jwt_secret) else {
        return HandshakeOutcome::Rejected;
    };

    // 101 响应
    let accept = {
        let mut hasher = Sha1::new();
        hasher.update(key.as_bytes());
        hasher.update(WS_GUID.as_bytes());
        base64::engine::general_purpose::STANDARD.encode(hasher.finalize())
    };
    let resp = format!(
        "HTTP/1.1 101 Switching Protocols\r\n\
         Upgrade: websocket\r\n\
         Connection: Upgrade\r\n\
         Sec-WebSocket-Accept: {accept}\r\n\
         Sec-WebSocket-Protocol: json\r\n\r\n"
    );
    if writer.write_all(resp.as_bytes()).await.is_err() {
        return HandshakeOutcome::Rejected;
    }
    if writer.flush().await.is_err() {
        return HandshakeOutcome::Rejected;
    }
    HandshakeOutcome::Upgrade(claims.username)
}
