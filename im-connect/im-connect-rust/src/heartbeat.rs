//! 心跳时间轮——复刻 springboot HeartbeatTimeoutWheel 语义：
//! tick 1s 推进；register 挂 deadline；renew 重置 deadline；到期 fire 回调清理并断开。
//!
//! 实现：每 tick 扫描一个槽（简单可靠，50w 连接下每槽均摊 <1w 个检查），
//! 用 HashMap<u64/*slot*/, Vec<Arc<TimeoutState>>> 组织。与 springboot 的
//! 环形轮 + deadline CAS 语义等价（renew 与 fire 竞争时以 CAS 判定）。

use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, AtomicU64, Ordering};
use std::sync::Arc;
use tokio::sync::Notify;

/// 单个超时状态（挂在连接上）。
///
/// 到期时**只唤醒连接任务**（`notify`），由该任务自行完成清理（删 Redis 路由 + 断开）——
/// 复用连接本已需要的关闭信号,故不再持有装箱回调闭包（省一次每连接堆分配），
/// 也消除了「fire 删一次 + 连接关闭清理再删一次」的冗余双删。
pub struct TimeoutState {
    /// 过期 tick；EXPIRED 表示已判死（CAS 防复活）。
    pub deadline_tick: AtomicI64,
    /// 到期唤醒句柄。与连接的**关闭信号共用同一个** `Arc<Notify>`（超时/顶替下线/主动关闭三方共享，
    /// 见 `channel::OutboundHandle`）：到期只唤醒连接任务，由其统一完成 Redis 清理与断开。
    notify: Arc<Notify>,
}

impl TimeoutState {
    pub const EXPIRED: i64 = i64::MIN;

    pub fn new(notify: Arc<Notify>) -> Self {
        Self {
            deadline_tick: AtomicI64::new(0),
            notify,
        }
    }

    /// 到期触发：唤醒连接任务去清理（非阻塞，不占用时间轮 tick 循环）。
    fn fire(&self) {
        self.notify.notify_one();
    }
}

/// 心跳时间轮（全局单例，tokio task 驱动）。
pub struct HeartbeatWheel {
    tick_ms: u64,
    timeout_ticks: i64,
    /// 当前 tick。
    pub current: AtomicU64,
    /// 槽位 → 超时状态。
    slots: tokio::sync::Mutex<HashMap<u64, Vec<Arc<TimeoutState>>>>,
    /// 跟踪中的连接数（health 指标）。
    pub tracked: AtomicU64,
}

impl HeartbeatWheel {
    /// timeout_ticks = heart_beat_time_ms / tick_ms（对齐 springboot timeoutTicks）。
    pub fn new(tick_ms: u64, heart_beat_time_ms: u64) -> Arc<Self> {
        Arc::new(Self {
            tick_ms,
            timeout_ticks: (heart_beat_time_ms / tick_ms) as i64,
            current: AtomicU64::new(0),
            slots: tokio::sync::Mutex::new(HashMap::new()),
            tracked: AtomicU64::new(0),
        })
    }

    /// 注册：到期 tick = now + timeout_ticks。
    pub async fn register(self: &Arc<Self>, state: Arc<TimeoutState>) {
        let tick = self.current_tick() + self.timeout_ticks as u64;
        state.deadline_tick.store(tick as i64, Ordering::Release);
        self.slots.lock().await.entry(tick).or_default().push(state);
        self.tracked.fetch_add(1, Ordering::Relaxed);
    }

    /// 续期：重置到期 tick 并把状态重放回新槽（原子 fetch_update——已 EXPIRED 不复活）。
    ///
    /// 必须重放：`run_loop` 只按槽位扫描，若不重放，状态残留在旧槽——
    /// 旧槽到期时会被 remove 丢弃，连接将不再被追踪（永不超时，僵尸连接）。
    /// 旧槽的残留副本会在旧 deadline 到期时被 remove 清出（有界，最多一个超时窗口）。
    pub async fn renew(self: &Arc<Self>, state: &Arc<TimeoutState>) {
        let tick = self.current_tick() + self.timeout_ticks as u64;
        let updated = state
            .deadline_tick
            .fetch_update(Ordering::AcqRel, Ordering::Acquire, |cur| {
                if cur == TimeoutState::EXPIRED {
                    None
                } else {
                    Some(tick as i64)
                }
            });
        if updated.is_ok() {
            let mut slots = self.slots.lock().await;
            slots.entry(tick).or_default().push(state.clone());
        }
    }

    /// 连接正常关闭时注销。
    ///
    /// 将状态 CAS 置 `EXPIRED`：其残留在旧 deadline 槽位的 `Arc<TimeoutState>` 会在该 tick 到期时
    /// 被 `run_loop` 清出（有界，最长一个心跳超时窗口）；届时 fire 循环因 `deadline == EXPIRED` 而跳过，
    /// **不重复触发 on_fire（省一次 Redis delete），也不重复自减 tracked（避免计数为负）**。
    /// 若本状态已被 fire 抢先判死（返回 `Err`），则 tracked 已在 fire 里减过，这里不再减。
    pub async fn unregister(self: &Arc<Self>, state: &TimeoutState) {
        let prev = state
            .deadline_tick
            .swap(TimeoutState::EXPIRED, Ordering::AcqRel);
        if prev != TimeoutState::EXPIRED {
            self.tracked.fetch_sub(1, Ordering::Relaxed);
        }
    }

    /// 当前 tick。
    pub fn current_tick(&self) -> u64 {
        self.current.load(Ordering::Acquire)
    }

    /// 后台推进循环：每秒 +1 tick，扫描对应槽位，到期 fire。
    pub async fn run_loop(self: Arc<Self>) {
        let mut interval = tokio::time::interval(std::time::Duration::from_millis(self.tick_ms));
        interval.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        loop {
            interval.tick().await;
            let tick = self.current.fetch_add(1, Ordering::AcqRel) + 1;
            let due = {
                let mut slots = self.slots.lock().await;
                slots.remove(&tick)
            };
            if let Some(states) = due {
                for state in states {
                    let deadline = state.deadline_tick.load(Ordering::Acquire);
                    // 只有 deadline 精确等于当前 tick 才算到期：
                    // renew 过（deadline 已被更新为未来值）的状态在此槽不 fire——
                    // 它已被重放进新槽，由新槽负责后续到期判定。
                    if deadline == tick as i64
                        && state
                            .deadline_tick
                            .compare_exchange(
                                deadline,
                                TimeoutState::EXPIRED,
                                Ordering::AcqRel,
                                Ordering::Acquire,
                            )
                            .is_ok()
                    {
                        state.fire();
                        self.tracked.fetch_sub(1, Ordering::Relaxed);
                    }
                }
            }
        }
    }
}
