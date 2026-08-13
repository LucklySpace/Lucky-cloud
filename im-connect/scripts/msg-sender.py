#!/usr/bin/env python3
# 上行消息发送器（A 机 VPC 内运行）：N 个独立用户连接 → 注册 → 心跳 + 每 5s 发 SINGLE_MESSAGE(1000)
# 验证服务端 upstreamForwarded 计数与 Kafka im.message.upstream 落盘
import socket, base64, hashlib, hmac, json, os, struct, sys, time, threading

HOST = sys.argv[1] if len(sys.argv) > 1 else "10.40.96.3"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 19000
USERS = int(sys.argv[3]) if len(sys.argv) > 3 else 100
SECRET = b"YourVerySecureSuperLongSecretKeyAtLeast32Byte!"
UID_BASE = 990000  # 与 goload 的 lt-0..lt-399999 错开
MSG_INTERVAL = 5  # 秒

def b64url(b): return base64.urlsafe_b64encode(b).rstrip(b"=").decode()
def make_jwt(user):
    now = int(time.time())
    h = b64url(b'{"alg":"HS256","typ":"JWT"}')
    p = b64url(json.dumps({"iat":now,"nbf":now,"exp":now+7200,"jti":f"j-{now}","username":user,"ver":1,"token_use":"access"}).encode())
    s = b64url(hmac.new(SECRET, f"{h}.{p}".encode(), hashlib.sha256).digest())
    return f"{h}.{p}.{s}"

def proto_varint(v):
    out = bytearray()
    while v > 0x7F: out.append((v & 0x7F) | 0x80); v >>= 7
    out.append(v); return bytes(out)
def pb_int(f, v): return bytes([f << 3 | 0]) + proto_varint(v)
def pb_str(f, s):
    b = s.encode(); return bytes([f << 3 | 2]) + proto_varint(len(b)) + b
def build_frame(op, payload):
    n = len(payload); mask = os.urandom(4)
    hdr = bytearray([0x80 | op])
    if n < 126: hdr.append(0x80 | n)
    elif n < 65536: hdr.append(0x80 | 126); hdr += struct.pack(">H", n)
    else: hdr.append(0x80 | 127); hdr += struct.pack(">Q", n)
    hdr += mask
    return bytes(hdr) + bytes(b ^ mask[i & 3] for i, b in enumerate(payload))
def recv_exact(s, n):
    data = b""
    while len(data) < n:
        c = s.recv(n - len(data))
        if not c: raise ConnectionError("closed")
        data += c
    return data
def read_frame(s):
    hdr = recv_exact(s, 2); op = hdr[0] & 0x0F; ln = hdr[1] & 0x7F; masked = hdr[1] & 0x80
    if ln == 126: ln = struct.unpack(">H", recv_exact(s, 2))[0]
    elif ln == 127: ln = struct.unpack(">Q", recv_exact(s, 8))[0]
    mk = recv_exact(s, 4) if masked else b""
    data = recv_exact(s, ln)
    return op, data

class Sender(threading.Thread):
    def __init__(self, idx):
        super().__init__(daemon=True)
        self.idx = idx
        self.sent = 0
        self.ok = False
        self.alive = True
    def run(self):
        uid = f"lt-{UID_BASE + self.idx}"
        s = None
        try:
            s = socket.create_connection((HOST, PORT), timeout=10)
            s.settimeout(35)
            token = make_jwt(uid)
            key = base64.b64encode(os.urandom(16)).decode()
            req = (f"GET /im?token={token}&deviceType=web HTTP/1.1\r\nHost: {HOST}:{PORT}\r\n"
                   "Upgrade: websocket\r\nConnection: Upgrade\r\n"
                   f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n"
                   "Sec-WebSocket-Protocol: json\r\n\r\n")
            s.sendall(req.encode())
            buf = b""
            while b"\r\n\r\n" not in buf: buf += s.recv(1)
            reg = pb_int(1, 200) + pb_str(2, token) + pb_str(6, f"login-{uid}") + pb_str(11, "web")
            s.sendall(build_frame(0x2, reg))
            read_frame(s)  # 209
            self.ok = True
            last_hb = time.time()
            while self.alive:
                s.settimeout(min(35, MSG_INTERVAL + 2))
                try:
                    op, _ = read_frame(s)  # 收帧（207/下行/close）
                    if op == 0x8: break
                except socket.timeout:
                    pass
                except ConnectionError:
                    break
                now = time.time()
                if now - last_hb >= 25:  # 心跳 25s（< 60s 超时）
                    hb = pb_int(1, 206) + pb_str(6, f"hb-{uid}-{int(now*1000)}") + pb_int(7, int(now*1000))
                    s.sendall(build_frame(0x2, hb)); last_hb = now
                if now - self.last_msg >= MSG_INTERVAL:
                    mid = f"m-{uid}-{int(now*1000)}"
                    msg = (pb_int(1, 1000) + pb_str(6, mid) + pb_int(7, int(now*1000))
                           + pb_str(5, f"upstream-msg-{uid}") + pb_str(11, "web"))
                    s.sendall(build_frame(0x2, msg))
                    self.sent += 1; self.last_msg = now
        except Exception as e:
            print(f"[sender-{uid}] 异常: {e}", flush=True)
        finally:
            if s is not None:
                try: s.close()
                except Exception: pass

senders = [Sender(i) for i in range(USERS)]
for t in senders: t.last_msg = time.time(); t.start()
print(f"[msg-sender] {USERS} 用户上行发送器启动: {HOST}:{PORT} uid=lt-{UID_BASE}..lt-{UID_BASE+USERS-1}", flush=True)
start = time.time()
while True:
    time.sleep(30)
    elapsed = int(time.time() - start)
    ok = sum(1 for t in senders if t.ok)
    sent = sum(t.sent for t in senders)
    print(f"[msg-sender t+{elapsed}s] 在线={ok}/{USERS} 上行发送={sent} 速率={sent/elapsed:.1f}/s", flush=True)
