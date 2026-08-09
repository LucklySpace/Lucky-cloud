#!/usr/bin/env python3
"""im-connect-rust 与 im-connect-springboot 功能一致性集成测试（严谨版）。

覆盖连接生命周期 / 下行投递 / 上行转发 / 安全负例的全行为矩阵，每例独立 PASS/FAIL。
纯标准库（手写 WS 帧 + HS256 JWT + protobuf 编解码），无第三方依赖。

前置（本地）：
  - im-connect-rust 运行于 127.0.0.1:19000，broker-id=broker-local，protocol=proto
  - Kafka 127.0.0.1:9092（下行 topic im.connect.downlink.broker-local，上行 im.message.upstream）
  - Redis 127.0.0.1:6379 密码 lucky
  - Docker 容器名 lucky-cloud-kafka（用其 CLI 投递/消费下行/上行）、lucky-cloud-redis
运行：python3 parity_test.py
跨语言分区一致性（Java hashCode + Kafka murmur2）由 Rust 单测 upstream::tests 用
gen_shard_golden.java 生成的真实 Java/Kafka golden 值锁定，此处不重复。
"""
import socket, hmac, hashlib, base64, json, struct, time, os, sys, subprocess, threading

HOST, PORT = "127.0.0.1", 19000
SECRET = b"YourVerySecureSuperLongSecretKeyAtLeast32Byte!"
BROKER = "broker-local"
KAFKA = "lucky-cloud-kafka"
REDIS = "lucky-cloud-redis"
REDIS_PASS = "lucky"

# ---------------- 基础工具 ----------------
def b64url(b): return base64.urlsafe_b64encode(b).rstrip(b"=")

def make_jwt(username, exp_offset=3600, secret=SECRET, token_use="access"):
    now = int(time.time())
    h = b64url(json.dumps({"alg":"HS256","typ":"JWT"}, separators=(",",":")).encode())
    p = b64url(json.dumps({"iat":now,"nbf":now,"exp":now+exp_offset,"username":username,
                           "ver":1,"token_use":token_use}, separators=(",",":")).encode())
    sig = b64url(hmac.new(secret, h+b"."+p, hashlib.sha256).digest())
    return (h+b"."+p+b"."+sig).decode()

def varint(v):
    out=b""
    while True:
        b=v&0x7f; v>>=7
        out+=bytes([b|0x80]) if v else bytes([b])
        if not v: break
    return out
def pb_int(f,v): return bytes([f<<3])+varint(v)
def pb_str(f,s):
    sb=s.encode(); return bytes([(f<<3)|2])+varint(len(sb))+sb
def pb_bytes(f,b): return bytes([(f<<3)|2])+varint(len(b))+b

def encode_struct(d):
    out=b""
    for k,v in d.items():
        val=encode_value(v)
        entry=pb_bytes(1,k.encode())+pb_bytes(2,val)
        out+=pb_bytes(1,entry)
    return out
def encode_value(v):
    if v is None: return bytes([1<<3])+varint(0)
    if isinstance(v,bool): return bytes([4<<3])+varint(1 if v else 0)
    if isinstance(v,(int,float)): return bytes([(2<<3)|1])+struct.pack("<d",float(v))
    if isinstance(v,str): return bytes([(3<<3)|2])+varint(len(v.encode()))+v.encode()
    if isinstance(v,dict): return pb_bytes(5,encode_struct(v))
    if isinstance(v,list):
        lv=b"".join(pb_bytes(1,encode_value(x)) for x in v); return pb_bytes(6,lv)
    raise ValueError(v)
def encode_any(data):
    if not isinstance(data,dict): data={"value":data}
    return pb_str(1,"type.googleapis.com/google.protobuf.Struct")+pb_bytes(2,encode_struct(data))
def business_frame(code, request_id, data=None, device="web"):
    f=pb_int(1,code)+pb_str(6,request_id)
    if data is not None: f+=pb_bytes(3,encode_any(data))
    f+=pb_str(11,device)
    return f

# ---------------- proto 解码（下行/回执校验）----------------
def read_varint(b,i):
    v=0;s=0
    while i<len(b):
        x=b[i];v|=(x&0x7f)<<s;i+=1
        if not(x&0x80):break
        s+=7
    return v,i
def parse_fields(b):
    out={};i=0
    while i<len(b):
        tag,i=read_varint(b,i);f=tag>>3;w=tag&7
        if w==0: v,i=read_varint(b,i);out.setdefault(f,[]).append(('v',v))
        elif w==2:
            ln,i=read_varint(b,i);val=b[i:i+ln];i+=ln;out.setdefault(f,[]).append(('b',val))
        elif w==1: val=struct.unpack('<d',b[i:i+8])[0];i+=8;out.setdefault(f,[]).append(('d',val))
        elif w==5: i+=4
        else: break
    return out
def dec_value(vb):
    fs=parse_fields(vb)
    if 3 in fs: return fs[3][0][1].decode('utf-8','replace')
    if 2 in fs: return fs[2][0][1]
    if 4 in fs: return bool(fs[4][0][1])
    if 5 in fs: return dec_struct(fs[5][0][1])
    if 6 in fs: return [dec_value(e[1]) for e in parse_fields(fs[6][0][1]).get(1,[])]
    return None
def dec_struct(sb):
    d={}
    for _,entry in parse_fields(sb).get(1,[]):
        ef=parse_fields(entry)
        k=ef[1][0][1].decode('utf-8','replace')
        d[k]=dec_value(ef[2][0][1]) if 2 in ef else None
    return d
def decode_msg(payload):
    fs=parse_fields(payload)
    code=fs[1][0][1] if 1 in fs else None
    data=None
    if 3 in fs:
        af=parse_fields(fs[3][0][1])
        if 2 in af: data=dec_struct(af[2][0][1])
    return code,data

# ---------------- WS 客户端 ----------------
class Ws:
    def __init__(self, uid, device="web", token=None, secret=SECRET):
        self.uid=uid; self.device=device
        self.token=token if token is not None else make_jwt(uid, secret=secret)
        self.s=socket.create_connection((HOST,PORT),timeout=6)
        key=base64.b64encode(os.urandom(16)).decode()
        self.s.sendall((f"GET /im?token={self.token}&deviceType={device} HTTP/1.1\r\nHost: x\r\n"
                        f"Upgrade: websocket\r\nConnection: Upgrade\r\n"
                        f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        self.resp=b""
        while b"\r\n\r\n" not in self.resp:
            c=self.s.recv(1024)
            if not c: break
            self.resp+=c
    def upgraded(self): return b" 101 " in self.resp
    def send(self, opcode, payload):
        n=len(payload); hdr=bytes([0x80|opcode])
        if n<=125: hdr+=bytes([0x80|n])
        elif n<=65535: hdr+=bytes([0x80|126])+struct.pack(">H",n)
        else: hdr+=bytes([0x80|127])+struct.pack(">Q",n)
        m=os.urandom(4); hdr+=m
        self.s.sendall(hdr+bytes(b^m[i&3] for i,b in enumerate(payload)))
    def recv(self, timeout=5):
        self.s.settimeout(timeout)
        try:
            h=self._n(2)
            if not h: return None,None
            op=h[0]&0x0f; ln=h[1]&0x7f
            if ln==126: ln=struct.unpack(">H",self._n(2))[0]
            elif ln==127: ln=struct.unpack(">Q",self._n(8))[0]
            if h[1]&0x80: self._n(4)
            return op,self._n(ln)
        except socket.timeout: return "timeout",None
    def _n(self,n):
        buf=b""
        while len(buf)<n:
            c=self.s.recv(n-len(buf))
            if not c: break
            buf+=c
        return buf
    def register(self):
        self.send(0x2, business_frame(200, f"login-{self.uid}", device=self.device))
        op,pl=self.recv()
        c,_=decode_msg(pl) if pl else (None,None)
        return c==209
    def recv_code(self, want, timeout=6):
        """读到指定 code 的帧返回 (code,data)，否则超时/关闭返回 None。"""
        end=time.time()+timeout
        while time.time()<end:
            op,pl=self.recv(timeout=max(0.3,end-time.time()))
            if op is None: return None
            if op=="timeout": return None
            if op in (0x1,0x2):
                c,d=decode_msg(pl)
                if c==want: return c,d
    def close(self):
        try: self.s.close()
        except Exception: pass

def redis_get(key):
    r=subprocess.run(["docker","exec",REDIS,"redis-cli","-a",REDIS_PASS,"--no-auth-warning","GET",key],
                     capture_output=True,text=True)
    return r.stdout.strip()
def kafka_produce(topic, value):
    subprocess.run(["docker","exec","-i",KAFKA,"/opt/kafka/bin/kafka-console-producer.sh",
                    "--bootstrap-server","127.0.0.1:9092","--topic",topic],
                   input=value.encode(),capture_output=True)
def kafka_consume_find(topic, needle, timeout_ms=9000):
    r=subprocess.run(["docker","exec",KAFKA,"/opt/kafka/bin/kafka-console-consumer.sh",
                      "--bootstrap-server","127.0.0.1:9092","--topic",topic,"--from-beginning",
                      "--timeout-ms",str(timeout_ms)],capture_output=True,text=True)
    for line in r.stdout.splitlines():
        if needle in line:
            return json.loads(line)
    return None

# ---------------- 测试框架 ----------------
RESULTS=[]
def case(name):
    def deco(fn):
        try:
            fn(); RESULTS.append((name,True,"")); print(f"  ✅ {name}")
        except AssertionError as e:
            RESULTS.append((name,False,str(e))); print(f"  ❌ {name} — {e}")
        except Exception as e:
            RESULTS.append((name,False,repr(e))); print(f"  ❌ {name} — {e!r}")
    return deco

RUN=str(int(time.time()))  # 本轮唯一后缀，隔离 Redis/Kafka 状态

print("== 连接生命周期 ==")
@case("握手: 合法 JWT → 101 + 注册 209")
def _():
    w=Ws(f"lt-h-{RUN}"); assert w.upgraded(),"无 101"
    assert w.register(),"未回 209"; w.close()

@case("握手: 篡改 JWT → 拒绝(无 101)")
def _():
    t=make_jwt("x")+"tamper"; w=Ws("x",token=t)
    assert not w.upgraded(),"篡改 token 竟升级成功"; w.close()

@case("握手: 错误密钥签发 → 拒绝")
def _():
    t=make_jwt("x",secret=b"WrongSecretWrongSecretWrongSecret1234567"); w=Ws("x",token=t)
    assert not w.upgraded(),"错误密钥竟升级"; w.close()

@case("握手: 过期 JWT → 拒绝")
def _():
    t=make_jwt("x",exp_offset=-100); w=Ws("x",token=t)
    assert not w.upgraded(),"过期 token 竟升级"; w.close()

@case("/health 返回指标 JSON")
def _():
    s=socket.create_connection((HOST,PORT),timeout=5)
    s.sendall(b"GET /health HTTP/1.1\r\nHost: x\r\n\r\n")
    d=b""
    # 读满整个响应（body 可能与 header 同批到达；服务端发完即 close）
    s.settimeout(3)
    try:
        while True:
            c=s.recv(4096)
            if not c: break
            d+=c
    except socket.timeout: pass
    s.close()
    body=d.split(b"\r\n\r\n",1)[1]
    j=json.loads(body.decode().strip())
    for f in ("nodeConnections","downlinkPushed","upstreamForwarded"):
        assert f in j, f"缺字段 {f}"

@case("心跳 206 → 207 pong")
def _():
    w=Ws(f"lt-hb-{RUN}"); assert w.register()
    w.send(0x2, pb_int(1,206)+pb_str(6,"hb"))
    r=w.recv_code(207); assert r,"未回 207"; w.close()

@case("注册写 Redis 路由(broker_id + driver 设备组)")
def _():
    uid=f"lt-route-{RUN}"; w=Ws(uid); assert w.register()
    time.sleep(0.3)
    v=redis_get(f"im:user:{uid}"); assert v,"路由未写"
    j=json.loads(v)
    assert j.get("broker_id")==BROKER, f"broker_id={j.get('broker_id')}"
    assert "WEB" in j.get("drivers",{}), f"drivers={j.get('drivers')}"
    w.close()

@case("登出清理 Redis 路由")
def _():
    uid=f"lt-logout-{RUN}"; w=Ws(uid); assert w.register(); time.sleep(0.3)
    assert redis_get(f"im:user:{uid}"),"注册后应有路由"
    w.close(); time.sleep(0.8)
    assert redis_get(f"im:user:{uid}")=="","登出后路由应删除"

@case("顶替: 同设备组二次登录踢掉旧连接")
def _():
    uid=f"lt-kick-{RUN}"
    w1=Ws(uid,device="web"); assert w1.register()
    w2=Ws(uid,device="web"); assert w2.register()  # 同 WEB 组顶替 w1
    op,_=w1.recv(timeout=4)  # 旧连接应被关闭（close 帧或断开）
    assert op in (0x8,None), f"旧连接未被踢下线(op={op})"
    w1.close(); w2.close()

@case("多端共存: 不同设备组(web+android)同时在线")
def _():
    uid=f"lt-multi-{RUN}"
    w1=Ws(uid,device="web"); assert w1.register()
    w2=Ws(uid,device="android"); assert w2.register()
    op,_=w1.recv(timeout=2)  # web 不应被 android 踢
    assert op=="timeout", f"不同组竟互踢(op={op})"
    w1.close(); w2.close()

print("== 下行投递 ==")
@case("下行: 全通道推送 + data(string/number/bool/nested/array) 完整还原")
def _():
    uid=f"lt-dl-{RUN}"; w=Ws(uid); assert w.register(); time.sleep(1.2)
    data={"messageId":"9001","text":"下行hi","sequence":42,"flag":True,
          "body":{"nested":"n1"},"tags":["a","b"]}
    kafka_produce(f"im.connect.downlink.{BROKER}",
                  json.dumps({"code":1000,"ids":[uid],"requestId":f"dl-{RUN}","data":data},ensure_ascii=False))
    r=w.recv_code(1000); assert r,"未收到下行"
    _,d=r
    assert d["text"]=="下行hi" and d["messageId"]=="9001", f"字符串/id 不符:{d}"
    assert abs(d["sequence"]-42)<0.01, f"数字不符:{d}"
    assert d["flag"] is True, f"布尔不符:{d}"
    assert d["body"]["nested"]=="n1", f"嵌套不符:{d}"
    assert d["tags"]==["a","b"], f"数组不符:{d}"
    w.close()

@case("下行: targetDeviceGroup=WEB 只投 web 端，不投 android")
def _():
    uid=f"lt-slot-{RUN}"
    ww=Ws(uid,device="web"); assert ww.register()
    wa=Ws(uid,device="android"); assert wa.register(); time.sleep(1.2)
    kafka_produce(f"im.connect.downlink.{BROKER}",
                  json.dumps({"code":1000,"ids":[uid],"requestId":f"slot-{RUN}",
                              "targetDeviceGroup":"WEB","data":{"text":"only-web"}}))
    assert ww.recv_code(1000, timeout=6),"web 端应收到"
    assert wa.recv_code(1000, timeout=2) is None,"android 端不应收到(按槽推)"
    ww.close(); wa.close()

@case("下行: ids 含离线用户 → 跳过，在线用户仍收到")
def _():
    uid=f"lt-mix-{RUN}"; w=Ws(uid); assert w.register(); time.sleep(1.2)
    kafka_produce(f"im.connect.downlink.{BROKER}",
                  json.dumps({"code":1000,"ids":[f"offline-{RUN}",uid],"requestId":f"mix-{RUN}",
                              "data":{"text":"mix"}}))
    r=w.recv_code(1000); assert r and r[1]["text"]=="mix","在线用户未收到"
    w.close()

print("== 上行转发 ==")
@case("上行: SINGLE_MESSAGE → enrich(fromId/brokerId) + data 还原 + ACK_RESP(301)")
def _():
    uid=f"lt-up-{RUN}"; w=Ws(uid); assert w.register()
    rid=f"up-{RUN}"
    w.send(0x2, business_frame(1000, rid, {"toId":"20002","text":"上行hi"}))
    ack=w.recv_code(301); assert ack,"未回 ACK_RESP(301)"
    mq=kafka_consume_find("im.message.upstream", rid)
    assert mq,"Kafka 未收到上行"
    assert mq["code"]==1000
    assert mq["metadata"]["fromId"]==uid, f"fromId 未 enrich:{mq['metadata']}"
    assert mq["metadata"]["brokerId"]==BROKER, "brokerId 未 enrich"
    assert mq["data"]["toId"]=="20002" and mq["data"]["text"]=="上行hi", f"data:{mq['data']}"
    w.close()

@case("上行: fromId 不可伪造（服务端以鉴权 userId 覆盖）")
def _():
    uid=f"lt-forge-{RUN}"; w=Ws(uid); assert w.register()
    rid=f"forge-{RUN}"
    # 客户端在 data 里塞假 fromId，服务端 metadata.fromId 必须是鉴权 userId
    w.send(0x2, business_frame(1000, rid, {"fromId":"HACKER","toId":"20002","text":"x"}))
    assert w.recv_code(301),"未回 ACK"
    mq=kafka_consume_find("im.message.upstream", rid)
    assert mq and mq["metadata"]["fromId"]==uid, f"fromId 被伪造:{mq['metadata'] if mq else None}"
    w.close()

@case("上行: GROUP_MESSAGE(1001) → enrich + ACK")
def _():
    uid=f"lt-grp-{RUN}"; w=Ws(uid); assert w.register()
    rid=f"grp-{RUN}"
    w.send(0x2, business_frame(1001, rid, {"groupId":"500100","text":"群消息"}))
    assert w.recv_code(301),"未回 ACK"
    mq=kafka_consume_find("im.message.upstream", rid)
    assert mq and mq["code"]==1001 and mq["data"]["groupId"]=="500100", f"群消息:{mq}"
    w.close()

@case("上行: 未注册连接发业务帧 → 忽略(无 ACK)")
def _():
    w=Ws(f"lt-noreg-{RUN}")  # 不 register
    w.send(0x2, business_frame(1000, f"noreg-{RUN}", {"toId":"1","text":"x"}))
    assert w.recv_code(301, timeout=3) is None,"未注册竟被转发/回执"
    w.close()

# ---------------- 汇总 ----------------
print()
passed=sum(1 for _,ok,_ in RESULTS if ok)
total=len(RESULTS)
print(f"===== 结果: {passed}/{total} 通过 =====")
if passed!=total:
    for n,ok,e in RESULTS:
        if not ok: print(f"  FAIL: {n} — {e}")
    sys.exit(1)
print("✅ 全部功能一致性用例通过")
