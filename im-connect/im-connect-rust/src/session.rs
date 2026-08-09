//! 连接会话状态——等价 springboot 的 ConnectionHeartbeatState + 业务 attr 合并。
//! 每连接一个 Session，握手后构建，全程只读；心跳续期与超时轮通过共享引用访问。
//!
//! 「是否已注册」由 `server::handle_conn` 的本地布尔量驱动（单连接单 task，无需共享原子），
//! 故 Session 只保留分发/续期真正会读到的三个字段，保持精简。

/// 每连接会话（只读）。
pub struct Session {
    /// 用户 ID（JWT username）。
    pub user_id: String,
    /// Redis 路由 key（`im:user:{userId}`），预格式化避免每次心跳续期重复拼接。
    pub route_key: String,
}

impl Session {
    pub fn new(user_id: String) -> Self {
        Self {
            route_key: format!("im:user:{user_id}"),
            user_id,
        }
    }
}
