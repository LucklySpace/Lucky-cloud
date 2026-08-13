// im-connect 轻量压测客户端（Go，40w 连接目标）
// 纯标准库：手写 WebSocket 握手/帧编解码 + HS256 JWT。
// 单 goroutine/连接（读循环 + 心跳合一），每连接 ~2KB，40w 连接 ~1G 内存。
// 用法: ./goload --host 10.40.96.3 --connections 400000 --ramp-seconds 240 --hold-seconds 600
package main

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha1"
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"flag"
	"fmt"
	"io"
	"net"
	"os"
	"strconv"
	"strings"
	"sync/atomic"
	"time"
)

const WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

var (
	host            = flag.String("host", "10.40.96.3", "服务端地址")
	basePort        = flag.Int("base-port", 19000, "起始端口")
	ports           = flag.Int("ports", 10, "端口数")
	connections     = flag.Int("connections", 400000, "目标连接数")
	rampSeconds     = flag.Int("ramp-seconds", 240, "爬坡秒数")
	holdSeconds     = flag.Int("hold-seconds", 600, "稳态秒数")
	heartbeatMs     = flag.Int("heartbeat-ms", 20000, "心跳间隔")
	concurrency     = flag.Int("connect-concurrency", 1024, "并发建连")
	connectTimeoutS = flag.Int("connect-timeout", 10, "建连超时(秒)")
	secret          = flag.String("jwt-secret", "YourVerySecureSuperLongSecretKeyAtLeast32Byte!", "JWT 密钥")
	protocol        = flag.String("protocol", "proto", "帧协议: proto(生产) 或 json(对照)")
	reportInterval  = flag.Int("report-interval", 5, "输出间隔(秒)")
	uidOffset       = flag.Int("uid-offset", 0, "userId 起始偏移(多实例并行时用不相交区间,避免同 uid 顶号互踢)")
)

var (
	connOK, connFail, wsOK, wsFail, hbSent, closed, active atomic.Int64
)

func main() {
	flag.Parse()
	fmt.Printf("[goload] host=%s ports=%d..%d connections=%d ramp=%ds hold=%ds heartbeat=%dms\n",
		*host, *basePort, *basePort+*ports-1, *connections, *rampSeconds, *holdSeconds, *heartbeatMs)

	go monitor()

	start := time.Now()
	rampPerConn := time.Duration(0)
	if *rampSeconds > 0 {
		rampPerConn = time.Duration(*rampSeconds) * time.Second / time.Duration(*connections)
	}
	sem := make(chan struct{}, *concurrency)
	for i := 0; i < *connections; i++ {
		sem <- struct{}{}
		go func(i int) {
			defer func() { <-sem }()
			connect(i)
		}(i)
		if rampPerConn > 0 {
			time.Sleep(rampPerConn)
		}
	}
	for i := 0; i < *concurrency; i++ {
		sem <- struct{}{}
	}
	fmt.Printf("[建连完成] 目标=%d TCP成功=%d TCP失败=%d 握手成功=%d 握手失败=%d 在线=%d 耗时=%.0fs\n",
		*connections, connOK.Load(), connFail.Load(), wsOK.Load(), wsFail.Load(), active.Load(), time.Since(start).Seconds())
	if *holdSeconds > 0 {
		time.Sleep(time.Duration(*holdSeconds) * time.Second)
	}
	fmt.Printf("[报告] TCP成功=%d 失败=%d 握手成功=%d 失败=%d 在线=%d 心跳=%d 断开=%d 总耗时=%.0fs\n",
		connOK.Load(), connFail.Load(), wsOK.Load(), wsFail.Load(), active.Load(), hbSent.Load(), closed.Load(), time.Since(start).Seconds())
}

func monitor() {
	lastHb := int64(0)
	for {
		time.Sleep(time.Duration(*reportInterval) * time.Second)
		hb := hbSent.Load()
		act := active.Load()
		fmt.Printf("[t+%ds] conn=%d ws=%d 在线=%d hb=%d(+%d/s) 断开=%d\n",
			elapsedSec(),
			connOK.Load(), wsOK.Load(), act, hb, (hb-lastHb)/int64(*reportInterval), closed.Load())
		lastHb = hb
	}
}

var startTime = time.Now()

func elapsedSec() int {
	return int(time.Since(startTime).Seconds())
}

func connect(i int) {
	port := *basePort + (i % *ports)
	addr := net.JoinHostPort(*host, strconv.Itoa(port))
	conn, err := net.DialTimeout("tcp", addr, time.Duration(*connectTimeoutS)*time.Second)
	if err != nil {
		connFail.Add(1)
		return
	}
	connOK.Add(1)
	uid := fmt.Sprintf("lt-%d", i+*uidOffset)
	token := makeJWT(uid)
	key := randKey()
	req := fmt.Sprintf("GET /im?token=%s&deviceType=web HTTP/1.1\r\nHost: %s\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: %s\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: json\r\n\r\n",
		token, addr, key)
	// 只设读 deadline（握手响应超时保护）；不能 SetDeadline——它会同时锁死写 deadline，
	// 30s 后心跳 write 会 i/o timeout 导致连接被客户端自己断开（实测踩坑）。
	conn.SetReadDeadline(time.Now().Add(30 * time.Second))
	if _, err := conn.Write([]byte(req)); err != nil {
		conn.Close()
		wsFail.Add(1)
		return
	}
	resp := readHeaders(conn)
	if !strings.HasPrefix(resp, "HTTP/1.1 101") {
		conn.Close()
		wsFail.Add(1)
		return
	}
	wsOK.Add(1)
	active.Add(1)
	// 注册
	var regOpcode byte = 0x1
	var regPayload []byte
	if *protocol == "proto" {
		regOpcode = 0x2
		regPayload = protoRegister(uid, token, "web")
	} else {
		regPayload = []byte(fmt.Sprintf(`{"code":200,"requestId":"login-%s","token":"%s","deviceType":"web"}`, uid, token))
	}
	writeFrame(conn, regOpcode, regPayload)
	hbSent.Add(1) // 注册帧计数（近似）
	// 读循环 + 心跳：独立 goroutine，不占用建连并发槽位
	// （否则 connect-concurrency 个存活连接会永久占满信号量，后续建连全部排队）
	go readLoop(conn)
}

// 读循环：阻塞读帧；读超时（心跳间隔）→ 发心跳；收到 close → 退出
func readLoop(conn net.Conn) {
	defer func() {
		conn.Close()
		active.Add(-1)
		closed.Add(1)
	}()
	var buf [512]byte
	for {
		conn.SetReadDeadline(time.Now().Add(time.Duration(*heartbeatMs) * time.Millisecond))
		opcode, payload, err := readFrame(conn, buf[:])
		if err != nil {
			if ne, ok := err.(net.Error); ok && ne.Timeout() {
				// 心跳
				nowMs := time.Now().UnixMilli()
				rid := fmt.Sprintf("hb-%d-%d", time.Now().UnixNano(), time.Now().UnixNano())
				var werr error
				if *protocol == "proto" {
					werr = writeFrame(conn, 0x2, protoHeartbeat(rid, nowMs))
				} else {
					hb := fmt.Sprintf(`{"code":206,"requestId":"hb-%d-%d","timestamp":%d}`, time.Now().UnixNano(), time.Now().UnixNano(), nowMs)
					werr = writeFrame(conn, 0x1, []byte(hb))
				}
				if werr != nil {
					fmt.Printf("[HB-WRITE-FAIL] err=%v\n", werr)
					return
				}
				hbSent.Add(1)
				continue
			} else {
				fmt.Printf("[CLOSE] err=%v\n", err)
				return
			}
		}
		switch opcode {
		case 0x8: // close
			if len(payload) >= 2 {
				fmt.Printf("[WS-CLOSE] code=%d\n", binary.BigEndian.Uint16(payload[:2]))
			} else {
				fmt.Printf("[WS-CLOSE] code=?(len=%d)\n", len(payload))
			}
			writeFrame(conn, 0x8, nil)
			return
		case 0x9: // ping -> pong
			writeFrame(conn, 0xA, payload)
		case 0x1, 0x2: // text/binary: 服务端数据
			// 40w 实测教训：此处原有逐帧 [RECV] 调试打印，40 万连接时每秒上万次
			// Printf+write 系统调用把压测机自己打瘫（sy 65%、TCP 缓冲堆积、爬坡失速），
			// 且写往 tmpfs 会吃光内存盘。高频路径禁止逐帧输出。
			// 仅打印非心跳响应帧（下行消息等，低频）以保留下行投递的可观测性。
			if code := recvCode(payload); code != 0 && code != 207 {
				fmt.Printf("[RECV] code=%d\n", code)
			}
		}
	}
}

// ---- WS 帧 ----
func readFrame(conn net.Conn, buf []byte) (byte, []byte, error) {
	if _, err := io.ReadFull(conn, buf[:2]); err != nil {
		return 0, nil, err
	}
	opcode := buf[0] & 0x0F
	// 服务端帧不掩码
	ln := int64(buf[1] & 0x7F)
	if ln == 126 {
		var ext [2]byte
		if _, err := io.ReadFull(conn, ext[:]); err != nil {
			return 0, nil, err
		}
		ln = int64(binary.BigEndian.Uint16(ext[:]))
	} else if ln == 127 {
		var ext [8]byte
		if _, err := io.ReadFull(conn, ext[:]); err != nil {
			return 0, nil, err
		}
		ln = int64(binary.BigEndian.Uint64(ext[:]))
	}
	if ln < 0 || ln > 1<<20 {
		return 0, nil, fmt.Errorf("bad frame len %d", ln)
	}
	payload := make([]byte, ln)
	if _, err := io.ReadFull(conn, payload); err != nil {
		return 0, nil, err
	}
	return opcode, payload, nil
}

func writeFrame(conn net.Conn, opcode byte, payload []byte) error {
	var hdr [14]byte
	idx := 0
	hdr[idx] = 0x80 | opcode // FIN + opcode
	idx++
	n := len(payload)
	mask := true
	switch {
	case n < 126:
		hdr[idx] = byte(n)
		idx++
	case n < 65536:
		hdr[idx] = 126
		idx++
		binary.BigEndian.PutUint16(hdr[idx:], uint16(n))
		idx += 2
	default:
		hdr[idx] = 127
		idx++
		binary.BigEndian.PutUint64(hdr[idx:], uint64(n))
		idx += 8
	}
	if mask {
		hdr[1] |= 0x80
		var mk [4]byte
		rand.Read(mk[:])
		copy(hdr[idx:], mk[:])
		idx += 4
		framed := make([]byte, n)
		copy(framed, payload)
		for j := range framed {
			framed[j] ^= mk[j&3]
		}
		if _, err := conn.Write(hdr[:idx]); err != nil {
			return err
		}
		_, err := conn.Write(framed)
		return err
	}
	_, err := conn.Write(hdr[:idx])
	if err != nil {
		return err
	}
	_, err = conn.Write(payload)
	return err
}

func readHeaders(conn net.Conn) string {
	var sb strings.Builder
	buf := make([]byte, 1)
	for sb.Len() < 8192 {
		if _, err := conn.Read(buf); err != nil {
			break
		}
		sb.WriteByte(buf[0])
		if strings.Contains(sb.String(), "\r\n\r\n") {
			break
		}
	}
	return sb.String()
}

// ---- protobuf 编码 (proto3 wire format, IMessageWrap: code=1 token=2 data=3 metadata=4 message=5 request_id=6 timestamp=7 device_type=11) ----
func pbVarint(v uint64) []byte {
	var buf [10]byte
	i := 0
	for v > 0x7F {
		buf[i] = byte(v&0x7F) | 0x80
		v >>= 7
		i++
	}
	buf[i] = byte(v)
	return buf[:i+1]
}

// recvCode 解析二进制帧首字段（code，field=1 varint）；失败返回 0。
func recvCode(payload []byte) int64 {
	if len(payload) < 2 {
		return 0
	}
	if payload[0]>>3 != 1 { // 首字段必须是 code
		return 0
	}
	return pbDecodeVarint(payload[1:])
}

func pbDecodeVarint(b []byte) int64 {
	var v uint64
	for i := 0; i < len(b) && i < 10; i++ {
		v |= uint64(b[i]&0x7F) << (7 * i)
		if b[i]&0x80 == 0 {
			break
		}
	}
	return int64(v)
}

func pbString(field int, s string) []byte {
	out := []byte{byte(field<<3 | 2)}
	out = append(out, pbVarint(uint64(len(s)))...)
	return append(out, s...)
}

func pbInt(field int, v int64) []byte {
	out := []byte{byte(field<<3 | 0)}
	return append(out, pbVarint(uint64(v))...)
}

func protoRegister(uid, token, deviceType string) []byte {
	var out []byte
	out = append(out, pbInt(1, 200)...)
	out = append(out, pbString(2, token)...)
	out = append(out, pbString(6, "login-"+uid)...)
	out = append(out, pbString(11, deviceType)...)
	return out
}

func protoHeartbeat(rid string, ts int64) []byte {
	var out []byte
	out = append(out, pbInt(1, 206)...)
	out = append(out, pbString(6, rid)...)
	out = append(out, pbInt(7, ts)...)
	return out
}

// ---- HS256 JWT ----
func makeJWT(username string) string {
	now := time.Now().Unix()
	header := b64url(`{"alg":"HS256","typ":"JWT"}`)
	payload := b64url(fmt.Sprintf(`{"iat":%d,"nbf":%d,"exp":%d,"jti":"j-%d","username":"%s","ver":1,"token_use":"access"}`,
		now, now, now+172800, time.Now().UnixNano(), username))
	mac := hmac.New(sha256.New, []byte(*secret))
	mac.Write([]byte(header + "." + payload))
	return header + "." + payload + "." + b64url(string(mac.Sum(nil)))
}

func b64url(s string) string {
	return base64.RawURLEncoding.EncodeToString([]byte(s))
}

func randKey() string {
	raw := make([]byte, 16)
	rand.Read(raw)
	return base64.StdEncoding.EncodeToString(raw)
}

// 确保编译通过（sha1 用于潜在扩展）
var _ = sha1.New
var _ = os.Stdout
