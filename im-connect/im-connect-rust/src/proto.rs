//! IMessageWrap protobuf wire format（proto3，与 springboot im_message_wrap.proto 严格一致）。
//!
//! 字段号：code=1  token=2  data=3  metadata=4  message=5  request_id=6  timestamp=7  device_type=11
//! 入站：注册 code=200（token/requestId/deviceType）；心跳 code=206（requestId/timestamp）。
//! 出站：注册成功 209、心跳 pong 207、在线事件 903、token 刷新 208。
//! 本模块提供编码（响应）与解码（请求）两个方向。

/// 协议常量（与 IMessageType 对齐）。完整声明线协议码，部分暂未在服务端被读取。
#[allow(dead_code)]
pub mod code {
    pub const REGISTER: i64 = 200;
    pub const HEART_BEAT_PING: i64 = 206;
    pub const HEART_BEAT_PONG: i64 = 207;
    pub const REFRESH_TOKEN: i64 = 208;
    pub const REGISTER_SUCCESS: i64 = 209;
    pub const BUSINESS_NOTIFICATION: i64 = 903;
}

/// 解码后的 IMessageWrap（只取服务端关心的字段）。
#[derive(Debug, Default, Clone)]
pub struct Message {
    pub code: i64,
    pub token: Option<String>,
    pub request_id: Option<String>,
    pub timestamp: i64,
    pub device_type: Option<String>,
    pub message: Option<String>,
}

/// varint 编码。
pub fn pb_varint(mut v: u64, out: &mut Vec<u8>) {
    while v > 0x7F {
        out.push((v as u8 & 0x7F) | 0x80);
        v >>= 7;
    }
    out.push(v as u8);
}

/// varint 解码（返回 (值, 消耗字节数)）。
pub fn decode_varint(b: &[u8]) -> (u64, usize) {
    let mut v: u64 = 0;
    for (i, &byte) in b.iter().enumerate().take(10) {
        v |= u64::from(byte & 0x7F) << (7 * i);
        if byte & 0x80 == 0 {
            return (v, i + 1);
        }
    }
    (v, b.len().min(10))
}

fn pb_string(field: u32, s: &str, out: &mut Vec<u8>) {
    out.push((field << 3 | 2) as u8);
    pb_varint(s.len() as u64, out);
    out.extend_from_slice(s.as_bytes());
}

fn pb_int(field: u32, v: i64, out: &mut Vec<u8>) {
    // protobuf tag = (field_number << 3) | wire_type；wire_type 0 = varint
    out.push((field << 3) as u8);
    pb_varint(v as u64, out);
}

// ============================================================================
// 下行消息编码（IMessageWrap，含 data=Any(Struct)）——对标 springboot
// ProtoMessageMapper.toProto + ProtoJsonUtils.packAny，使客户端 proto 解码得到完整消息体。
//
// well-known 类型线格式：
//   Value  = oneof{ null=1(enum varint), number=2(double), string=3, bool=4(varint),
//                   struct=5(msg), list=6(msg) }
//   Struct = repeated FieldsEntry fields=1；FieldsEntry{ string key=1; Value value=2 }
//   ListValue = repeated Value values=1
//   Any    = { string type_url=1; bytes value=2 }
// ============================================================================

const STRUCT_TYPE_URL: &str = "type.googleapis.com/google.protobuf.Struct";

/// 写 len-delimited 字段（wire type 2）：tag + varint(len) + bytes。
fn pb_bytes(field: u32, bytes: &[u8], out: &mut Vec<u8>) {
    out.push(((field << 3) | 2) as u8);
    pb_varint(bytes.len() as u64, out);
    out.extend_from_slice(bytes);
}

/// 写 double 字段（wire type 1，小端 8 字节）。
fn pb_double(field: u32, v: f64, out: &mut Vec<u8>) {
    out.push(((field << 3) | 1) as u8);
    out.extend_from_slice(&v.to_le_bytes());
}

/// 编码一个 `google.protobuf.Value`（写入其 oneof 字段），输入为 serde_json 值。
fn encode_value(v: &serde_json::Value, out: &mut Vec<u8>) {
    match v {
        serde_json::Value::Null => {
            // null_value=1（枚举 NULL_VALUE=0，varint）
            out.push(1 << 3);
            pb_varint(0, out);
        }
        serde_json::Value::Bool(b) => {
            out.push(4 << 3);
            pb_varint(u64::from(*b), out);
        }
        serde_json::Value::Number(n) => {
            pb_double(2, n.as_f64().unwrap_or(0.0), out);
        }
        serde_json::Value::String(s) => {
            pb_string(3, s, out);
        }
        serde_json::Value::Object(_) => {
            let mut s = Vec::new();
            encode_struct(v, &mut s);
            pb_bytes(5, &s, out);
        }
        serde_json::Value::Array(arr) => {
            let mut lv = Vec::new();
            for item in arr {
                let mut val = Vec::new();
                encode_value(item, &mut val);
                pb_bytes(1, &val, &mut lv); // ListValue.values=1
            }
            pb_bytes(6, &lv, out);
        }
    }
}

/// 编码一个 `google.protobuf.Struct`（要求输入为 JSON 对象；非对象由调用方包成 {value:..}）。
fn encode_struct(obj: &serde_json::Value, out: &mut Vec<u8>) {
    if let Some(map) = obj.as_object() {
        for (k, v) in map {
            let mut entry = Vec::new();
            pb_string(1, k, &mut entry); // FieldsEntry.key=1
            let mut val = Vec::new();
            encode_value(v, &mut val);
            pb_bytes(2, &val, &mut entry); // FieldsEntry.value=2
            pb_bytes(1, &entry, out); // Struct.fields=1
        }
    }
}

/// 把任意 JSON 值打包为 `Any(Struct)` 字节（对标 packAny：对象直接成 Struct，其余包成 {value:..}）。
fn pack_any_struct(data: &serde_json::Value) -> Vec<u8> {
    let mut struct_bytes = Vec::new();
    if data.is_object() {
        encode_struct(data, &mut struct_bytes);
    } else {
        // 基础类型/数组：包成 Struct{ "value": data }
        let wrapper = serde_json::json!({ "value": data });
        encode_struct(&wrapper, &mut struct_bytes);
    }
    let mut any = Vec::new();
    pb_string(1, STRUCT_TYPE_URL, &mut any); // Any.type_url=1
    pb_bytes(2, &struct_bytes, &mut any); // Any.value=2
    any
}

/// 编码下行 IMessageWrap 为 proto 字节：从 MQ 的 IMessageWrap JSON 取
/// code / requestId / timestamp / metadata / data，其中 data 编为 Any(Struct)。
/// 客户端按 proto 解码即得完整消息体（与 springboot 出站编码一致）。
pub fn encode_downlink(wrap: &serde_json::Value) -> Vec<u8> {
    let mut out = Vec::with_capacity(256);
    if let Some(code) = wrap.get("code").and_then(serde_json::Value::as_i64) {
        pb_int(1, code, &mut out);
    }
    if let Some(rid) = wrap.get("requestId").and_then(serde_json::Value::as_str) {
        if !rid.is_empty() {
            pb_string(6, rid, &mut out);
        }
    }
    if let Some(ts) = wrap.get("timestamp").and_then(serde_json::Value::as_i64) {
        pb_int(7, ts, &mut out);
    }
    // metadata: map<string,string> field 4（FieldsEntry{key=1,value=2}）
    if let Some(meta) = wrap.get("metadata").and_then(serde_json::Value::as_object) {
        for (k, v) in meta {
            if let Some(vs) = v.as_str() {
                let mut entry = Vec::new();
                pb_string(1, k, &mut entry);
                pb_string(2, vs, &mut entry);
                pb_bytes(4, &entry, &mut out);
            }
        }
    }
    // data: Any(Struct) field 3
    if let Some(data) = wrap.get("data") {
        if !data.is_null() {
            let any = pack_any_struct(data);
            pb_bytes(3, &any, &mut out);
        }
    }
    out
}

// ---- 上行方向：解码客户端 proto 的 data 字段（Any(Struct) → serde_json）----

/// 解码入站 IMessageWrap 的 `data` 字段（field 3 = Any(Struct)）为 serde_json 值。
/// 无 data 返回 `Null`。用于上行转发：把客户端 proto 消息体还原为 JSON 交给 im-message。
pub fn decode_data(payload: &[u8]) -> serde_json::Value {
    // 定位 field 3（wire type 2）
    let mut i = 0;
    while i < payload.len() {
        let tag = payload[i] as u32;
        let field = tag >> 3;
        let wire = tag & 0x07;
        i += 1;
        match wire {
            0 => {
                let (_, n) = decode_varint(&payload[i..]);
                i += n;
            }
            1 => i += 8,
            5 => i += 4,
            2 => {
                let (len, n) = decode_varint(&payload[i..]);
                i += n;
                let end = (i + len as usize).min(payload.len());
                if field == 3 {
                    return decode_any(&payload[i..end]);
                }
                i = end;
            }
            _ => break,
        }
    }
    serde_json::Value::Null
}

/// Any → JSON：取 field 2(value=Struct bytes) 解为对象；若对象仅含单 "value" 字段则解包（对齐 packAny 逆）。
fn decode_any(any: &[u8]) -> serde_json::Value {
    let mut i = 0;
    while i < any.len() {
        let tag = any[i] as u32;
        let field = tag >> 3;
        let wire = tag & 0x07;
        i += 1;
        if wire == 2 {
            let (len, n) = decode_varint(&any[i..]);
            i += n;
            let end = (i + len as usize).min(any.len());
            if field == 2 {
                let obj = decode_struct(&any[i..end]);
                // packAny 对基础类型/数组包成 {value:..}，此处逆解包
                if let serde_json::Value::Object(m) = &obj {
                    if m.len() == 1 {
                        if let Some(v) = m.get("value") {
                            return v.clone();
                        }
                    }
                }
                return obj;
            }
            i = end;
        } else if wire == 0 {
            let (_, n) = decode_varint(&any[i..]);
            i += n;
        } else {
            break;
        }
    }
    serde_json::Value::Null
}

/// Struct → JSON 对象（repeated FieldsEntry field 1）。
fn decode_struct(sb: &[u8]) -> serde_json::Value {
    let mut map = serde_json::Map::new();
    let mut i = 0;
    while i < sb.len() {
        let tag = sb[i] as u32;
        let wire = tag & 0x07;
        i += 1;
        if wire == 2 {
            let (len, n) = decode_varint(&sb[i..]);
            i += n;
            let end = (i + len as usize).min(sb.len());
            if (tag >> 3) == 1 {
                if let Some((k, v)) = decode_fields_entry(&sb[i..end]) {
                    map.insert(k, v);
                }
            }
            i = end;
        } else {
            break;
        }
    }
    serde_json::Value::Object(map)
}

/// FieldsEntry{key=1,value=2(Value)} → (key, json)。
fn decode_fields_entry(eb: &[u8]) -> Option<(String, serde_json::Value)> {
    let mut key = None;
    let mut val = serde_json::Value::Null;
    let mut i = 0;
    while i < eb.len() {
        let tag = eb[i] as u32;
        let field = tag >> 3;
        let wire = tag & 0x07;
        i += 1;
        match wire {
            2 => {
                let (len, n) = decode_varint(&eb[i..]);
                i += n;
                let end = (i + len as usize).min(eb.len());
                if field == 1 {
                    key = Some(String::from_utf8_lossy(&eb[i..end]).into_owned());
                } else if field == 2 {
                    val = decode_value(&eb[i..end]);
                }
                i = end;
            }
            0 => {
                let (_, n) = decode_varint(&eb[i..]);
                i += n;
            }
            1 => i += 8,
            _ => break,
        }
    }
    key.map(|k| (k, val))
}

/// Value → JSON（oneof: null=1/number=2/string=3/bool=4/struct=5/list=6）。
fn decode_value(vb: &[u8]) -> serde_json::Value {
    let mut i = 0;
    while i < vb.len() {
        let tag = vb[i] as u32;
        let field = tag >> 3;
        let wire = tag & 0x07;
        i += 1;
        match (field, wire) {
            (1, 0) => {
                // null_value：直接返回 Null（无需推进游标，随即结束）
                return serde_json::Value::Null;
            }
            (2, 1) => {
                let bytes: [u8; 8] = vb[i..i + 8].try_into().unwrap_or([0; 8]);
                let d = f64::from_le_bytes(bytes);
                return serde_json::Number::from_f64(d)
                    .map(serde_json::Value::Number)
                    .unwrap_or(serde_json::Value::Null);
            }
            (4, 0) => {
                let (v, _) = decode_varint(&vb[i..]);
                return serde_json::Value::Bool(v != 0);
            }
            (3, 2) => {
                let (len, n) = decode_varint(&vb[i..]);
                i += n;
                let end = (i + len as usize).min(vb.len());
                return serde_json::Value::String(
                    String::from_utf8_lossy(&vb[i..end]).into_owned(),
                );
            }
            (5, 2) => {
                let (len, n) = decode_varint(&vb[i..]);
                i += n;
                let end = (i + len as usize).min(vb.len());
                return decode_struct(&vb[i..end]);
            }
            (6, 2) => {
                let (len, n) = decode_varint(&vb[i..]);
                i += n;
                let end = (i + len as usize).min(vb.len());
                return decode_list(&vb[i..end]);
            }
            (_, 2) => {
                let (len, n) = decode_varint(&vb[i..]);
                i += n;
                i = (i + len as usize).min(vb.len());
            }
            (_, 0) => {
                let (_, n) = decode_varint(&vb[i..]);
                i += n;
            }
            (_, 1) => i += 8,
            _ => break,
        }
    }
    serde_json::Value::Null
}

/// ListValue → JSON 数组（repeated Value field 1）。
fn decode_list(lb: &[u8]) -> serde_json::Value {
    let mut arr = Vec::new();
    let mut i = 0;
    while i < lb.len() {
        let tag = lb[i] as u32;
        let wire = tag & 0x07;
        i += 1;
        if wire == 2 {
            let (len, n) = decode_varint(&lb[i..]);
            i += n;
            let end = (i + len as usize).min(lb.len());
            if (tag >> 3) == 1 {
                arr.push(decode_value(&lb[i..end]));
            }
            i = end;
        } else {
            break;
        }
    }
    serde_json::Value::Array(arr)
}

/// 编码出站响应帧（code + requestId + message + deviceType + token 可选）。
pub fn encode(
    code: i64,
    request_id: Option<&str>,
    message: Option<&str>,
    device_type: Option<&str>,
) -> Vec<u8> {
    let mut out = Vec::with_capacity(128);
    pb_int(1, code, &mut out);
    if let Some(rid) = request_id {
        pb_string(6, rid, &mut out);
    }
    if let Some(msg) = message {
        pb_string(5, msg, &mut out);
    }
    if let Some(dt) = device_type {
        pb_string(11, dt, &mut out);
    }
    out
}

/// 解码入站 IMessageWrap。
pub fn decode(payload: &[u8]) -> Message {
    let mut msg = Message::default();
    let mut i = 0;
    while i + 1 < payload.len() {
        let tag = payload[i];
        let field = tag >> 3;
        let wire = tag & 0x07;
        i += 1;
        match wire {
            0 => {
                let (v, n) = decode_varint(&payload[i..]);
                i += n;
                match field {
                    1 => msg.code = v as i64,
                    7 => msg.timestamp = v as i64,
                    _ => {}
                }
            }
            2 => {
                let (len, n) = decode_varint(&payload[i..]);
                i += n;
                let end = (i + len as usize).min(payload.len());
                let s = String::from_utf8_lossy(&payload[i..end]).into_owned();
                i = end;
                match field {
                    2 => msg.token = Some(s),
                    5 => msg.message = Some(s),
                    6 => msg.request_id = Some(s),
                    11 => msg.device_type = Some(s),
                    _ => {}
                }
            }
            _ => break,
        }
    }
    msg
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn varint_roundtrip() {
        let mut v = Vec::new();
        pb_varint(300, &mut v);
        assert_eq!(v, vec![0xAC, 0x02]);
        let (d, n) = decode_varint(&v);
        assert_eq!((d, n), (300, 2));
    }

    #[test]
    fn decode_register() {
        // 手工构造：code=200(08 c8 01) token=2("tok") requestId=6("login-x") deviceType=11("web")
        let mut f = Vec::new();
        pb_int(1, 200, &mut f);
        pb_string(2, "tok", &mut f);
        pb_string(6, "login-x", &mut f);
        pb_string(11, "web", &mut f);
        let m = decode(&f);
        assert_eq!(m.code, 200);
        assert_eq!(m.token.as_deref(), Some("tok"));
        assert_eq!(m.request_id.as_deref(), Some("login-x"));
        assert_eq!(m.device_type.as_deref(), Some("web"));
    }

    #[test]
    fn encode_has_code() {
        let f = encode(209, Some("login-x"), None, Some("web"));
        assert_eq!(f[0], 0x08);
        assert_eq!(f[1], 209);
    }
}
