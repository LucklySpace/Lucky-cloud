//! Nacos 服务注册——复刻 springboot NacosRegistrationService：
//! 启动注册实例（open API）+ 每 5s 心跳（beat），关闭时注销。
//! 实现走 Nacos v1 open API（HTTP），不引入重 SDK。

use crate::config::Config;
use std::sync::Arc;
use std::time::Duration;

/// Nacos 注册（失败降级：只 warn 不退出——服务发现失败不影响连接面）。
#[derive(Clone)]
pub struct NacosRegistry {
    addr: String,
    namespace: String,
    group: String,
    service: String,
    ip: String,
    port: u16,
    client: reqwest::Client,
    registered: Arc<std::sync::atomic::AtomicBool>,
}

impl NacosRegistry {
    pub fn new(cfg: Arc<Config>, port: u16) -> Self {
        Self {
            addr: cfg.nacos_server_addr.clone(),
            namespace: cfg.nacos_namespace.clone(),
            group: cfg.nacos_group.clone(),
            service: "im-connect".to_string(),
            ip: local_ip(),
            port,
            client: reqwest::Client::builder()
                .timeout(Duration::from_secs(3))
                .build()
                .unwrap_or_default(),
            registered: Arc::new(std::sync::atomic::AtomicBool::new(false)),
        }
    }

    /// 注册实例（ephemeral，随心跳续命）。
    pub async fn register(&self) -> anyhow::Result<()> {
        let qs = format!(
            "ip={}&port={}&serviceName={}&groupName={}&namespaceId={}&ephemeral=true&weight=1&enabled=true&healthy=true",
            self.ip, self.port, self.service, self.group, self.namespace
        );
        let url = format!("http://{}/nacos/v1/ns/instance?{qs}", self.addr);
        let resp = self.client.post(&url).send().await?;
        if !resp.status().is_success() {
            anyhow::bail!("Nacos 注册失败: status={}", resp.status());
        }
        self.registered
            .store(true, std::sync::atomic::Ordering::Release);
        log::info!(
            "Nacos 注册成功: service={} ip={} port={} group={} ns={}",
            self.service,
            self.ip,
            self.port,
            self.group,
            self.namespace
        );
        Ok(())
    }

    /// 心跳循环（每 5s 一次，对齐 Nacos ephemeral 实例的心跳约定）。
    pub async fn beat_loop(self) {
        let mut interval = tokio::time::interval(Duration::from_secs(5));
        interval.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        loop {
            interval.tick().await;
            if !self.registered.load(std::sync::atomic::Ordering::Acquire) {
                continue;
            }
            let beat = serde_json::json!({
                "serviceName": self.service,
                "ip": self.ip,
                "port": self.port,
                "groupName": self.group,
            })
            .to_string();
            let qs = format!(
                "serviceName={}&groupName={}&namespaceId={}&ip={}&port={}&beat={}",
                self.service,
                self.group,
                self.namespace,
                self.ip,
                self.port,
                urlencode(&beat)
            );
            let url = format!("http://{}/nacos/v1/ns/instance/beat?{qs}", self.addr);
            match self.client.put(&url).send().await {
                Ok(r) if r.status().is_success() => {}
                Ok(r) => log::warn!("Nacos 心跳失败: status={}", r.status()),
                Err(e) => log::warn!("Nacos 心跳失败: error={e}"),
            }
        }
    }

    /// 注销（进程退出时）。
    pub async fn deregister(&self) {
        if !self.registered.load(std::sync::atomic::Ordering::Acquire) {
            return;
        }
        let url = format!(
            "http://{}/nacos/v1/ns/instance?ip={}&port={}&serviceName={}&groupName={}&namespaceId={}&ephemeral=true",
            self.addr, self.ip, self.port, self.service, self.group, self.namespace
        );
        let _ = self.client.delete(url).send().await;
    }
}

/// 简单 URL 编码（Nacos 参数场景足够：空格与特殊字符）。
fn urlencode(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for b in s.bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(b as char);
            }
            _ => out.push_str(&format!("%{b:02X}")),
        }
    }
    out
}

/// 本机 IP（注册用；取第一个非回环地址，失败回退 127.0.0.1）。
fn local_ip() -> String {
    // 用 UDP 连接技巧获取本机出口 IP（不实际发包）
    if let Ok(socket) = std::net::UdpSocket::bind("0.0.0.0:0") {
        if socket.connect("8.8.8.8:53").is_ok() {
            if let Ok(addr) = socket.local_addr() {
                return addr.ip().to_string();
            }
        }
    }
    "127.0.0.1".to_string()
}
