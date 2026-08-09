#!/usr/bin/env python3
# im-connect 业务消息发送测试（A 机 VPC 内运行）
# 流程：JWT → WS 握手 → 注册(200) → 发 SINGLE_MESSAGE(1000) → 打印响应
# 纯标准库：手写 WS 帧（客户端掩码）+ proto wire format
import socket
import base64
import hashlib
import hmac
import json
import os
import struct
import sys
import time

HOST = sys.argv[1] if len(sys.argv) > 1 else "10.40.96.3"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 19000
SECRET = b"YourVerySecureSuperLongSecretKeyAtLeast32Byte!"
USER = sys.argv[3] if len(sys.argv) > 3 else "msg-test-1"

def b64url(b):
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()

def make_jwt(user):
    now = int(time.time())
    header = b64url(b'{"alg":"HS256","typ":"JWT"}')
    payload = b64url(json.dumps({
        "iat": now, "nbf": now, "exp": now + 3600,
        "jti": f"j-{now}", "username": user, "ver": 1, "token_use": "access"
    }).encode())
    sig = b64url(hmac.new(SECRET, f"{header}.{payload}".encode(), hashlib.sha256).digest())
    return f"{header}.{payload}.{sig}"

def proto_varint(v):
    out = bytearray()
    while v > 0x7F:
        out.append((v & 0x7F) | 0x80)
        v >>= 7
    out.append(v)
    return bytes(out)

def pb_int(field, v):
    return bytes([field << 3 | 0]) + proto_varint(v)

def pb_str(field, s):
    b = s.encode()
    return bytes([field << 3 | 2]) + proto_varint(len(b)) + b

def build_frame(opcode, payload):
    n = len(payload)
    mask = os.urandom(4)
    hdr = bytearray([0x80 | opcode])
    if n < 126:
        hdr.append(0x80 | n)
    elif n < 65536:
        hdr.append(0x80 | 126)
        hdr += struct.pack(">H", n)
    else:
        hdr.append(0x80 | 127)
        hdr += struct.pack(">Q", n)
    hdr += mask
    body = bytes(b ^ mask[i & 3] for i, b in enumerate(payload))
    return bytes(hdr) + body

def recv_exact(s, n):
    data = b""
    while len(data) < n:
        chunk = s.recv(n - len(data))
        if not chunk:
            raise ConnectionError("连接关闭")
        data += chunk
    return data

def read_frame(s):
    hdr = recv_exact(s, 2)
    op = hdr[0] & 0x0F
    ln = hdr[1] & 0x7F
    masked = hdr[1] & 0x80
    if ln == 126:
        ln = struct.unpack(">H", recv_exact(s, 2))[0]
    elif ln == 127:
        ln = struct.unpack(">Q", recv_exact(s, 8))[0]
    mk = recv_exact(s, 4) if masked else b""
    data = recv_exact(s, ln)
    if masked:
        data = bytes(b ^ mk[i & 3] for i, b in enumerate(data))
    return op, data

def recv_http_response(s):
    buf = b""
    while b"\r\n\r\n" not in buf:
        buf += s.recv(1)
    return buf

def proto_decode(payload):
    """解出 code/requestId（测试用）"""
    code, rid = None, None
    i = 0
    while i + 1 < len(payload):
        tag = payload[i]
        field, wire = tag >> 3, tag & 0x07
        i += 1
        if wire == 0:
            v = 0
            while True:
                b = payload[i]
                i += 1
                v |= (b & 0x7F)
                if b & 0x80 == 0:
                    break
                v <<= 7
            if field == 1:
                code = v
        elif wire == 2:
            ln = payload[i]
            i += 1
            s = payload[i:i + ln].decode(errors="replace")
            i += ln
            if field == 6:
                rid = s
        else:
            break
    return code, rid

def main():
    token = make_jwt(USER)
    key = base64.b64encode(os.urandom(16)).decode()
    print(f"[msg-test] user={USER} host={HOST}:{PORT}")

    s = socket.create_connection((HOST, PORT), timeout=10)
    s.settimeout(10)

    # 握手
    req = (f"GET /im?token={token}&deviceType=web HTTP/1.1\r\n"
           f"Host: {HOST}:{PORT}\r\n"
           "Upgrade: websocket\r\nConnection: Upgrade\r\n"
           f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n"
           "Sec-WebSocket-Protocol: json\r\n\r\n")
    s.sendall(req.encode())
    resp = recv_http_response(s)
    first = resp.split(b"\r\n")[0].decode(errors="replace")
    print(f"[msg-test] 握手: {'OK' if b'101' in first.encode() else 'FAIL ' + first}")

    # 注册（proto code=200）
    reg = pb_int(1, 200) + pb_str(2, token) + pb_str(6, f"login-{USER}") + pb_str(11, "web")
    s.sendall(build_frame(0x2, reg))
    op, data = read_frame(s)
    code, rid = proto_decode(data)
    print(f"[msg-test] 注册响应: opcode={op} code={code} requestId={rid}")
    time.sleep(0.5)

    # 发 SINGLE_MESSAGE（code=1000）
    msg_id = f"m-{int(time.time()*1000)}"
    msg = (pb_int(1, 1000) + pb_str(6, msg_id) + pb_int(7, int(time.time()*1000))
           + pb_str(5, "hello-from-msg-test") + pb_str(11, "web"))
    s.sendall(build_frame(0x2, msg))
    print(f"[msg-test] 已发送 SINGLE_MESSAGE(1000): requestId={msg_id}")

    # 收响应（最多 5 帧）
    for i in range(5):
        try:
            op, data = read_frame(s)
            if op == 0x8:
                print(f"[msg-test] 收到 close")
                break
            c, r = proto_decode(data)
            print(f"[msg-test] 响应[{i}]: opcode={op} code={c} requestId={r}")
            if c == 1000:
                break
        except (socket.timeout, ConnectionError):
            print(f"[msg-test] 响应[{i}]: 超时/关闭")
            break
    s.close()
    print("[msg-test] 完成")

if __name__ == "__main__":
    main()
