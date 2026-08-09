//! 本地用户连接映射——对标 springboot `UserChannelMap` + `IMUserChannel`：
//!   userId → 三个固定设备组槽位（MOBILE / DESKTOP / WEB），每槽至多一条连接。
//!
//! 与 springboot 语义一致：
//!   - 同组新连接**顶替**旧连接（旧连接被关闭）；不同组共存（多端在线）。
//!   - 下行按 userId 取该用户全部在线连接，或按 `targetDeviceGroup` 只取某槽。
//!   - 连接关闭时按「同一句柄」精确移除（避免顶替竞态下误删新连接）。
//!
//! Rust 实现：`DashMap<String, UserChannel>`（分段锁，对标 ConcurrentHashMap 的 per-key 原子）。
//! 每条连接持一个出站 [`OutboundHandle`]（mpsc 发送端 + 唯一序号）；下行/响应经此句柄投递，
//! 由该连接的 writer task 串行写 socket（单写者，杜绝帧交错）。

use bytes::Bytes;
use dashmap::DashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use tokio::sync::{mpsc, Notify};

/// 设备分组（对标 core `IMDeviceType.DeviceGroup`）。
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DeviceGroup {
    Mobile,
    Desktop,
    Web,
}

impl DeviceGroup {
    /// 设备类型 → 分组（对标 IMDeviceType：android/ios=MOBILE，mac/win/linux=DESKTOP，web=WEB）。
    /// 未知类型归入 WEB（与 springboot `getDeviceGroupOrDefault(.., WEB)` 的兜底一致）。
    pub fn of(device_type: &str) -> Self {
        match device_type.to_ascii_lowercase().as_str() {
            "android" | "ios" => DeviceGroup::Mobile,
            "mac" | "win" | "linux" => DeviceGroup::Desktop,
            _ => DeviceGroup::Web,
        }
    }

    /// 解析分组名（MOBILE/DESKTOP/WEB），用于下行「按槽推」的 targetDeviceGroup；非法返回 None。
    pub fn parse(name: &str) -> Option<Self> {
        match name.trim().to_ascii_uppercase().as_str() {
            "MOBILE" => Some(DeviceGroup::Mobile),
            "DESKTOP" => Some(DeviceGroup::Desktop),
            "WEB" => Some(DeviceGroup::Web),
            _ => None,
        }
    }

    fn index(self) -> usize {
        match self {
            DeviceGroup::Mobile => 0,
            DeviceGroup::Desktop => 1,
            DeviceGroup::Web => 2,
        }
    }
}

/// 出站帧（经连接的 writer task 写出）。opcode 通常为 0x2(binary/proto)；0x8 表示关闭。
#[derive(Clone)]
pub struct Outbound {
    pub opcode: u8,
    pub payload: Bytes,
}

impl Outbound {
    pub fn binary(payload: Bytes) -> Self {
        Self {
            opcode: 0x2,
            payload,
        }
    }
}

/// 一条连接的出站句柄：唯一序号（精确移除用）+ 出站队列发送端 + 关闭信号。
#[derive(Clone)]
pub struct OutboundHandle {
    /// 全局唯一连接序号，等价 springboot 里「同一 Channel 实例」的身份判定。
    pub id: u64,
    tx: mpsc::Sender<Outbound>,
    /// 关闭信号（顶替下线/超时/主动关闭共用）：notify 后该连接 select 循环退出并清理。
    close: Arc<Notify>,
}

impl OutboundHandle {
    /// 非阻塞投递：队列满（慢消费者）即丢弃并返回 false，由客户端按 sequence 重连补齐
    /// （对标 springboot `pushIfWritable` 的背压跳过语义）。
    pub fn try_push(&self, msg: Outbound) -> bool {
        self.tx.try_send(msg).is_ok()
    }

    /// 请求关闭该连接（顶替旧连接下线时调用，对标 springboot 关闭被顶替的 Channel）。
    pub fn close(&self) {
        self.close.notify_one();
    }
}

/// 单用户的三设备组槽位。
#[derive(Default)]
struct UserChannel {
    slots: [Option<OutboundHandle>; 3],
}

impl UserChannel {
    fn is_empty(&self) -> bool {
        self.slots.iter().all(Option::is_none)
    }
}

/// 全局用户连接映射。
#[derive(Default)]
pub struct UserChannelMap {
    users: DashMap<String, UserChannel>,
    seq: AtomicU64,
}

impl UserChannelMap {
    pub fn new() -> Arc<Self> {
        Arc::new(Self::default())
    }

    /// 分配一个全局唯一连接序号。
    pub fn next_id(&self) -> u64 {
        self.seq.fetch_add(1, Ordering::Relaxed)
    }

    /// 绑定连接到 (userId, group) 槽位；若该槽已有旧连接则**顶替**并返回其句柄供关闭。
    /// per-key 原子（DashMap entry 写锁），杜绝顶替竞态下的孤儿槽。
    pub fn add(
        &self,
        user_id: &str,
        group: DeviceGroup,
        handle: OutboundHandle,
    ) -> Option<OutboundHandle> {
        let mut entry = self.users.entry(user_id.to_string()).or_default();
        entry.slots[group.index()].replace(handle)
    }

    /// 按「同一句柄」精确移除：仅当槽内句柄 id 等于 `handle_id` 才移除（顶替后旧连接关闭不会误删新连接）。
    pub fn remove_if_same(&self, user_id: &str, group: DeviceGroup, handle_id: u64) {
        let mut remove_user = false;
        if let Some(mut entry) = self.users.get_mut(user_id) {
            let slot = &mut entry.slots[group.index()];
            if slot.as_ref().is_some_and(|h| h.id == handle_id) {
                *slot = None;
                remove_user = entry.is_empty();
            }
        }
        // 空用户条目回收（写锁下二次确认仍空，避免与并发 add 竞态）
        if remove_user {
            self.users.remove_if(user_id, |_, v| v.is_empty());
        }
    }

    /// 取该用户全部在线连接句柄（下行全通道投递）。
    pub fn channels_of(&self, user_id: &str) -> Vec<OutboundHandle> {
        match self.users.get(user_id) {
            Some(entry) => entry.slots.iter().flatten().cloned().collect(),
            None => Vec::new(),
        }
    }

    /// 取该用户某设备组的连接句柄（下行「按槽推」）。
    pub fn channel_of_group(&self, user_id: &str, group: DeviceGroup) -> Option<OutboundHandle> {
        self.users
            .get(user_id)
            .and_then(|entry| entry.slots[group.index()].clone())
    }
}

/// 创建一个连接的出站通道：返回（句柄，接收端）。writer task 持有接收端串行写 socket。
/// `close` 为该连接的共享关闭信号（select 循环与超时轮共用同一个）。
pub fn new_outbound(
    map: &UserChannelMap,
    capacity: usize,
    close: Arc<Notify>,
) -> (OutboundHandle, mpsc::Receiver<Outbound>) {
    let (tx, rx) = mpsc::channel(capacity);
    (
        OutboundHandle {
            id: map.next_id(),
            tx,
            close,
        },
        rx,
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    fn handle(map: &UserChannelMap) -> (OutboundHandle, mpsc::Receiver<Outbound>) {
        new_outbound(map, 8, Arc::new(Notify::new()))
    }

    #[test]
    fn group_mapping_matches_core() {
        assert_eq!(DeviceGroup::of("ios"), DeviceGroup::Mobile);
        assert_eq!(DeviceGroup::of("android"), DeviceGroup::Mobile);
        assert_eq!(DeviceGroup::of("mac"), DeviceGroup::Desktop);
        assert_eq!(DeviceGroup::of("win"), DeviceGroup::Desktop);
        assert_eq!(DeviceGroup::of("web"), DeviceGroup::Web);
        assert_eq!(DeviceGroup::of("unknown"), DeviceGroup::Web);
    }

    #[test]
    fn add_remove() {
        let map = UserChannelMap::new();
        let (h1, _r1) = handle(&map);
        assert!(map.add("u1", DeviceGroup::Web, h1.clone()).is_none());
        assert_eq!(map.channels_of("u1").len(), 1);
        map.remove_if_same("u1", DeviceGroup::Web, h1.id);
        assert!(map.channels_of("u1").is_empty());
    }

    #[test]
    fn same_group_kicks_old() {
        let map = UserChannelMap::new();
        let (h1, _r1) = handle(&map);
        let (h2, _r2) = handle(&map);
        map.add("u1", DeviceGroup::Web, h1.clone());
        let replaced = map.add("u1", DeviceGroup::Web, h2.clone());
        assert_eq!(replaced.map(|h| h.id), Some(h1.id)); // 旧连接被顶替返回
        assert_eq!(map.channels_of("u1").len(), 1); // 顶替后仍只一条
    }

    #[test]
    fn different_groups_coexist() {
        let map = UserChannelMap::new();
        let (h1, _r1) = handle(&map);
        let (h2, _r2) = handle(&map);
        map.add("u1", DeviceGroup::Web, h1);
        map.add("u1", DeviceGroup::Mobile, h2);
        assert_eq!(map.channels_of("u1").len(), 2);
        assert!(map.channel_of_group("u1", DeviceGroup::Desktop).is_none());
    }

    #[test]
    fn stale_remove_does_not_evict_new() {
        // 顶替后，旧连接关闭用旧 id 精确移除，不应误删已占槽的新连接
        let map = UserChannelMap::new();
        let (h1, _r1) = handle(&map);
        let (h2, _r2) = handle(&map);
        map.add("u1", DeviceGroup::Web, h1.clone());
        map.add("u1", DeviceGroup::Web, h2.clone()); // h2 顶替 h1
        map.remove_if_same("u1", DeviceGroup::Web, h1.id); // 旧 h1 关闭
        assert_eq!(map.channels_of("u1").len(), 1); // h2 仍在
        assert_eq!(map.channels_of("u1")[0].id, h2.id);
    }
}
