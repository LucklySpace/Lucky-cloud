//! WebSocket RFC6455 帧编解码（服务端视角）。
//!
//! 服务端发帧不掩码（RFC6455 要求）；客户端帧必掩码，`read_frame` 自动处理。
//! 本模块只保留服务端需要的帧能力；HTTP 握手由 `server.rs` 直接处理（校验 token）。

use tokio::io::{AsyncRead, AsyncReadExt, AsyncWrite, AsyncWriteExt};

/// RFC6455 握手魔数（供握手响应计算 Accept）。
pub const WS_GUID: &str = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

/// 读一帧到复用缓冲 `buf`，返回 `(opcode, 载荷长度)`；解掩码后的载荷位于 `buf[..len]`。
///
/// **零分配复用**：不再 `mem::take` 交出缓冲——`buf` 跨帧保留其容量（增长到历史最大帧后不再分配），
/// 稳态心跳（~50B）复用同一块内存。调用方按 `&buf[..len]` 读取本帧载荷。
pub async fn read_frame<R: AsyncRead + Unpin>(
    r: &mut R,
    buf: &mut Vec<u8>,
) -> std::io::Result<(u8, usize)> {
    let mut hdr = [0u8; 2];
    r.read_exact(&mut hdr).await?;
    let opcode = hdr[0] & 0x0F;
    let masked = hdr[1] & 0x80 != 0;
    let mut len: u64 = (hdr[1] & 0x7F) as u64;
    if len == 126 {
        let mut ext = [0u8; 2];
        r.read_exact(&mut ext).await?;
        len = u16::from_be_bytes(ext) as u64;
    } else if len == 127 {
        let mut ext = [0u8; 8];
        r.read_exact(&mut ext).await?;
        len = u64::from_be_bytes(ext);
    }
    if len > 1 << 20 {
        return Err(std::io::Error::new(
            std::io::ErrorKind::InvalidData,
            format!("帧过长: {len}"),
        ));
    }
    let mut mask = [0u8; 4];
    if masked {
        r.read_exact(&mut mask).await?;
    }
    let len = len as usize;
    buf.clear();
    buf.resize(len, 0);
    r.read_exact(buf).await?;
    if masked {
        for (i, b) in buf.iter_mut().enumerate() {
            *b ^= mask[i & 3];
        }
    }
    Ok((opcode, len))
}

/// 写一帧。服务端发帧必须 masked=false（RFC6455 禁止服务端掩码）。
///
/// 帧头写入**栈上定长数组**（最长 10 字节：1 opcode + 1 len 标志 + 8 扩展长度），
/// 避免每帧一次堆分配——热路径上每次心跳 pong 都会调用，50w 连接下累积可观。
pub async fn write_frame<W: AsyncWrite + Unpin>(
    w: &mut W,
    opcode: u8,
    payload: &[u8],
) -> std::io::Result<()> {
    let n = payload.len();
    let mut hdr = [0u8; 10];
    hdr[0] = 0x80 | opcode; // FIN + opcode
    let hdr_len = match n {
        0..=125 => {
            hdr[1] = n as u8;
            2
        }
        126..=65535 => {
            hdr[1] = 126;
            hdr[2..4].copy_from_slice(&(n as u16).to_be_bytes());
            4
        }
        _ => {
            hdr[1] = 127;
            hdr[2..10].copy_from_slice(&(n as u64).to_be_bytes());
            10
        }
    };
    w.write_all(&hdr[..hdr_len]).await?;
    if n > 0 {
        w.write_all(payload).await?;
    }
    w.flush().await
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::duplex;

    #[tokio::test]
    async fn write_read_roundtrip() {
        let (mut a, mut b) = duplex(1024);
        let payload = b"hello";
        write_frame(&mut a, 0x2, payload).await.unwrap();
        drop(a);
        let mut buf = Vec::new();
        let (opcode, len) = read_frame(&mut b, &mut buf).await.unwrap();
        assert_eq!(opcode, 0x2);
        assert_eq!(&buf[..len], payload);
    }

    #[tokio::test]
    async fn buffer_is_reused_across_frames() {
        let (mut a, mut b) = duplex(4096);
        write_frame(&mut a, 0x2, &[0u8; 300]).await.unwrap(); // 大帧撑起容量
        write_frame(&mut a, 0x2, b"hi").await.unwrap(); // 小帧
        drop(a);
        let mut buf = Vec::new();
        let (_, len1) = read_frame(&mut b, &mut buf).await.unwrap();
        assert_eq!(len1, 300);
        let cap_after_big = buf.capacity();
        let (_, len2) = read_frame(&mut b, &mut buf).await.unwrap();
        assert_eq!(len2, 2);
        // 小帧不缩容：容量保留，稳态心跳零分配
        assert_eq!(buf.capacity(), cap_after_big);
    }
}
