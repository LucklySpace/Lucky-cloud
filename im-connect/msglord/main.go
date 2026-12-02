// msglord — im-connect 上行消息吞吐压测客户端（Go，纯标准库）
// 基于 goload 的 WS 握手/帧编解码/JWT/proto 注册，新增：
//   - 每连接定时发送 SINGLE_MESSAGE(code=1000) 业务消息
//   - ACK(300)/SEND_FAILED(304) 统计（服务端完整处理链路：Netty→Jackson→Kafka确认→回执）
//   - ACK 延迟采样直方图（每 20 条采样 1 条，1ms 粒度 0-200ms）
// 用法: ./msglord --host 10.40.96.3 --connections 1000 --msg-rate 40 --hold-seconds 120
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
	"sync"
	"sync/atomic"
	"time"
)

const WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

var (
	host            = flag.String("host", "10.40.96.3", "服务端地址")
	basePort        = flag.Int("base-port", 19000, "起始端口")
	ports           = flag.Int("ports", 10, "端口数")
	connections     = flag.Int("connections", 1000, "目标连接数")
	rampSeconds     = flag.Int("ramp-seconds", 60, "爬坡秒数")
	holdSeconds     = flag.Int("hold-seconds", 120, "稳态秒数")
	msgRate         = flag.Int("msg-rate", 40, "每连接消息速率(条/秒)，对齐服务端频控上限")
	batchSize       = flag.Int("batch-size", 10, "每 tick 批量发送条数(单次 Write 拼帧，降低 goroutine 调度开销；瞬时 burst 须 < 频控 burst 80)")
	msgSize         = flag.Int("msg-size", 128, "消息文本大小(字节)")
	heartbeatMs     = flag.Int("heartbeat-ms", 20000, "心跳间隔")
	concurrency     = flag.Int("connect-concurrency", 512, "并发建连")
	connectTimeoutS = flag.Int("connect-timeout", 10, "建连超时(秒)")
	secret          = flag.String("jwt-secret", "YourVerySecureSuperLongSecretKeyAtLeast32Byte!", "JWT 密钥")
	reportInterval  = flag.Int("report-interval", 5, "输出间隔(秒)")
	uidOffset       = flag.Int("uid-offset", 0, "userId 起始偏移")
)

var (
	connOK, connFail, wsOK, wsFail, active, closed     atomic.Int64
	sent, acked, failed, other, dropped, hbSent        atomic.Int64
	ackSampleTotal, ackSampleSumNanos                  atomic.Int64 // 采样延迟总和(用于均值)
	latencyHist                                       [201]atomic.Int64 // 1ms 桶, 0..200ms
)

func main() {
	flag.Parse()
	totalRate := *connections * *msgRate
	fmt.Printf("[msglord] host=%s ports=%d..%d connections=%d msg-rate=%d/s/conn 总目标=%d/s hold=%ds heartbeat=%dms\n",
		*host, *basePort, *basePort+*ports-1, *connections, *msgRate, totalRate, *holdSeconds, *heartbeatMs)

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
	buildDur := time.Since(start).Seconds()
	fmt.Printf("[建连完成] 目标=%d TCP成功=%d 握手成功=%d 在线=%d 耗时=%.0fs\n",
		*connections, connOK.Load(), wsOK.Load(), active.Load(), buildDur)
	if *holdSeconds > 0 {
		time.Sleep(time.Duration(*holdSeconds) * time.Second)
	}
	// 收尾：停发送器，等 3s 让在途 ACK 到达，再出报告
	stopSenders.Store(true)
	time.Sleep(3 * time.Second)
	reportFinal(buildDur)
}

var stopSenders atomic.Bool

func monitor() {
	lastSent, lastAck, lastFail := int64(0), int64(0), int64(0)
	for {
		time.Sleep(time.Duration(*reportInterval) * time.Second)
		s := sent.Load()
		a := acked.Load()
		f := failed.Load()
		dt := int64(*reportInterval)
		p50, p95, p99 := histPercentiles()
		fmt.Printf("[t+%ds] 在线=%d 发送=%d(+%d/s) ACK=%d(+%d/s) FAILED=%d(+%d/s) 延迟p50=%dms p95=%dms p99=%dms 断开=%d\n",
			elapsedSec(), active.Load(), s, (s-lastSent)/dt, a, (a-lastAck)/dt, f, (f-lastFail)/dt,
			p50, p95, p99, closed.Load())
		lastSent, lastAck, lastFail = s, a, f
	}
}

func reportFinal(buildDur float64) {
	s, a, f := sent.Load(), acked.Load(), failed.Load()
	el := time.Since(startTime).Seconds()
	p50, p95, p99 := histPercentiles()
	var avgMs int64 = 0
	if n := ackSampleTotal.Load(); n > 0 {
		avgMs = ackSampleSumNanos.Load() / n / 1e6
	}
	fmt.Printf("[报告] 发送=%d ACK=%d FAILED=%d 其他=%d 在线=%d 断开=%d\n", s, a, f, other.Load(), active.Load(), closed.Load())
	fmt.Printf("[报告] 总耗时=%.0fs(建连%.0fs+稳态%.0fs) 平均吞吐: 发送=%.0f/s ACK=%.0f/s 失败率=%.2f%%\n",
		el, buildDur, el-buildDur, float64(s)/el, float64(a)/el, 100*float64(f)/float64(max64(s, 1)))
	fmt.Printf("[报告] ACK延迟(采样): 均值=%dms p50=%dms p95=%dms p99=%dms\n", avgMs, p50, p95, p99)
}

func max64(a, b int64) int64 {
	if a > b {
		return a
	}
	return b
}

// ---- 直方图分位 ----
func histPercentiles() (int64, int64, int64) {
	var total int64
	var bins [201]int64
	for i := 0; i < 201; i++ {
		bins[i] = latencyHist[i].Load()
		total += bins[i]
	}
	if total == 0 {
		return 0, 0, 0
	}
	pct := func(p float64) int64 {
		need := int64(float64(total)*p + 0.5)
		var cum int64
		for i := 0; i < 201; i++ {
			cum += bins[i]
			if cum >= need {
				return int64(i)
			}
		}
		return 200
	}
	return pct(0.50), pct(0.95), pct(0.99)
}

func recordLatency(ms int64) {
	if ms < 0 {
		ms = 0
	}
	if ms > 200 {
		ms = 200
	}
	latencyHist[ms].Add(1)
	ackSampleTotal.Add(1)
	ackSampleSumNanos.Add(ms * 1e6)
}

// ---- 连接 ----
func connect(i int) {
	port := *basePort + (i % *ports)
	addr := net.JoinHostPort(*host, strconv.Itoa(port))
	conn, err := net.DialTimeout("tcp", addr, time.Duration(*connectTimeoutS)*time.Second)
	if err != nil {
		connFail.Add(1)
		return
	}
	connOK.Add(1)
	uid := fmt.Sprintf("ml-%d", i+*uidOffset)
	token := makeJWT(uid)
	key := randKey()
	req := fmt.Sprintf("GET /im?token=%s&deviceType=web HTTP/1.1\r\nHost: %s\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: %s\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: json\r\n\r\n",
		token, addr, key)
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
	// 注册 (proto, code=200)
	writeFrame(conn, 0x2, protoRegister(uid, token, "web"))
	// 消息发送器
	go sender(conn, uid, i)
	// 读循环（收 ACK/FAILED/下行 + 心跳）
	go readLoop(conn)
}

// 发送器：以 msg-rate 稳定速率发 SINGLE_MESSAGE(1000)，requestId 单调递增用于 ACK 匹配
func sender(conn net.Conn, uid string, idx int) {
	defer func() {
		if r := recover(); r != nil {
			fmt.Printf("[sender-panic] uid=%s err=%v\n", uid, r)
		}
	}()
	bs := *batchSize
	if bs < 1 {
		bs = 1
	}
	interval := time.Duration(float64(bs) / float64(*msgRate) * float64(time.Second))
	if interval < time.Millisecond {
		interval = time.Millisecond
	}
	// 打底消息文本（含 uid 保证 payload 有差异，长度对齐 msg-size）
	base := fmt.Sprintf("upstream-msg-%s:", uid)
	pad := make([]byte, 0, *msgSize)
	pad = append(pad, base...)
	for len(pad) < *msgSize {
		pad = append(pad, byte('a'+len(pad)%26))
	}
	msgText := string(pad[:*msgSize])
	ticker := time.NewTicker(interval)
	defer ticker.Stop()
	seq := int64(0)
	for range ticker.C {
		if stopSenders.Load() {
			return
		}
		// 批量拼帧：每 tick 拼 bs 个【完整 WS 帧】（各自独立帧头）后单次 Write，
		// 每连接每秒仅 Write 次数 = rate/bs，goroutine 调度开销大降；
		// 瞬时 burst=bs 须 < 服务端频控 burst(80)，否则触发 304。
		// 注意：绝不能把多条消息 payload 拼成一个 WS 帧——服务端会当 1 条消息解析，
		// 每批只回 1 个 ACK（实测 ACK=发送/10）。
		nowMs := time.Now().UnixMilli()
		buf := make([]byte, 0, bs*200)
		sampleRid := ""
		for b := 0; b < bs; b++ {
			seq++
			rid := fmt.Sprintf("m-%d-%d-%d", idx, seq, time.Now().UnixNano())
			if b == 0 {
				sampleRid = rid
			}
			buf = append(buf, buildFrame(0x2, protoMessage(rid, nowMs, msgText))...)
		}
		if _, err := conn.Write(buf); err != nil {
			dropped.Add(1)
			return
		}
		sent.Add(int64(bs))
		// 采样 ACK 延迟：每批采样 1 条（批内首条），rid 必须与实际发出的一致
		registerAckSample(sampleRid, time.Now().UnixNano())
	}
}

// ACK 采样表：rid -> sendNanos；读循环收到 ACK 后查表算延迟
var (
	ackSamplesMu sync.Mutex
	ackSamples   = make(map[string]int64, 65536)
)

func registerAckSample(rid string, sendNanos int64) {
	ackSamplesMu.Lock()
	ackSamples[rid] = sendNanos
	ackSamplesMu.Unlock()
}

func consumeAckSample(rid string) (int64, bool) {
	ackSamplesMu.Lock()
	defer ackSamplesMu.Unlock()
	if v, ok := ackSamples[rid]; ok {
		delete(ackSamples, rid)
		return v, true
	}
	return 0, false
}

// 读循环：统计 ACK(300)/FAILED(304)/其他；读超时发心跳
func readLoop(conn net.Conn) {
	defer func() {
		conn.Close()
		active.Add(-1)
		closed.Add(1)
	}()
	var buf [4096]byte
	for {
		conn.SetReadDeadline(time.Now().Add(time.Duration(*heartbeatMs) * time.Millisecond))
		opcode, payload, err := readFrame(conn, buf[:])
		if err != nil {
			if ne, ok := err.(net.Error); ok && ne.Timeout() {
				nowMs := time.Now().UnixMilli()
				rid := fmt.Sprintf("hb-%d-%d", time.Now().UnixNano(), time.Now().UnixNano())
				if werr := writeFrame(conn, 0x2, protoHeartbeat(rid, nowMs)); werr != nil {
					return
				}
				hbSent.Add(1)
				continue
			}
			return
		}
		switch opcode {
		case 0x8:
			writeFrame(conn, 0x8, nil)
			return
		case 0x9:
			writeFrame(conn, 0xA, payload)
		case 0x1, 0x2:
			code := recvCode(payload)
			switch code {
			case 300, 301: // ACK(300)/ACK_RESP(301)：服务端 sendAck 用 ACK_RESP(301)，兼容 300
				acked.Add(1)
				if rid := recvRequestId(payload); rid != "" {
					if sendNanos, ok := consumeAckSample(rid); ok {
						recordLatency((time.Now().UnixNano() - sendNanos) / 1e6)
					}
				}
			case 304:
				failed.Add(1)
			default:
				other.Add(1)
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
	buf := buildFrame(opcode, payload)
	_, err := conn.Write(buf)
	return err
}

// buildFrame 构造一个完整 WS 帧（单 buffer：hdr+mask+payload）。
// 多 goroutine 并发写时，两次 Write 会被对方插入导致帧交错（服务端报
// fragmented control frame 断连）——调用方须保证单次 Write 交付完整帧。
func buildFrame(opcode byte, payload []byte) []byte {
	var hdr [14]byte
	idx := 0
	hdr[idx] = 0x80 | opcode
	idx++
	n := len(payload)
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
	buf := make([]byte, 0, idx+n)
	buf = append(buf, hdr[:idx]...)
	buf = append(buf, framed...)
	return buf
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

// ---- protobuf 编码 (IMessageWrap: code=1 token=2 data=3 metadata=4 message=5 request_id=6 timestamp=7 device_type=11) ----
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

func protoMessage(rid string, ts int64, text string) []byte {
	var out []byte
	out = append(out, pbInt(1, 1000)...) // SINGLE_MESSAGE
	out = append(out, pbString(6, rid)...)
	out = append(out, pbInt(7, ts)...)
	out = append(out, pbString(5, text)...)
	out = append(out, pbString(11, "web")...)
	return out
}

// recvCode 解析二进制帧首字段（code，field=1 varint）；失败返回 0。
func recvCode(payload []byte) int64 {
	if len(payload) < 2 {
		return 0
	}
	if payload[0]>>3 != 1 {
		return 0
	}
	return pbDecodeVarint(payload[1:])
}

// recvRequestId 解析 field=6 (request_id, string)
func recvRequestId(payload []byte) string {
	i := 0
	for i < len(payload) {
		tag := payload[i]
		field := tag >> 3
		wire := tag & 0x07
		i++
		switch wire {
		case 0: // varint
			for i < len(payload) && payload[i]&0x80 != 0 {
				i++
			}
			i++
		case 2: // length-delimited
			if i >= len(payload) {
				return ""
			}
			l, n := decodeVarintAt(payload[i:])
			i += n
			li := int(l)
			if li < 0 || i+li > len(payload) {
				return ""
			}
			if field == 6 {
				return string(payload[i : i+li])
			}
			i += li
		case 5:
			i += 4
		case 1:
			i += 8
		default:
			return ""
		}
	}
	return ""
}

func decodeVarintAt(b []byte) (int64, int) {
	var v uint64
	for i := 0; i < len(b) && i < 10; i++ {
		v |= uint64(b[i]&0x7F) << (7 * i)
		if b[i]&0x80 == 0 {
			return int64(v), i + 1
		}
	}
	return 0, 0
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

var startTime = time.Now()

func elapsedSec() int {
	return int(time.Since(startTime).Seconds())
}

// 确保编译通过（sha1 用于潜在扩展）
var _ = sha1.New
var _ = os.Stdout
