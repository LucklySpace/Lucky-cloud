//! JWT 校验（HS256）——复刻 springboot JwtUtil.validateAccessToken：
//! 验签（HMAC-SHA256）+ exp 未过期 + token_use == "access" + username 提取。

use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use base64::Engine;
use hmac::{Hmac, Mac};
use serde_json::Value;
use sha2::Sha256;

type HmacSha256 = Hmac<Sha256>;

const TOKEN_USE_ACCESS: &str = "access";

/// JWT 校验结果（exp/token_use 已在 [`validate_access_token`] 内部强制校验，此处只带出业务身份）。
#[derive(Debug)]
pub struct Claims {
    pub username: String,
}

/// 校验 access token：签名 + 过期 + token_use；成功返回声明（含 username）。
pub fn validate_access_token(token: &str, secret: &str) -> Option<Claims> {
    let mut parts = token.split('.');
    let header = parts.next()?;
    let payload = parts.next()?;
    let signature = parts.next()?;
    if parts.next().is_some() {
        return None; // 多于三段
    }

    // 验签
    let signing_input = format!("{header}.{payload}");
    let mut mac = HmacSha256::new_from_slice(secret.as_bytes()).ok()?;
    mac.update(signing_input.as_bytes());
    let expected = URL_SAFE_NO_PAD.encode(mac.finalize().into_bytes());
    if expected != signature {
        return None;
    }

    // payload 解析
    let payload_bytes = URL_SAFE_NO_PAD.decode(payload).ok()?;
    let json: Value = serde_json::from_slice(&payload_bytes).ok()?;

    // exp 未过期
    let now = now_unix();
    let exp = json.get("exp")?.as_i64()?;
    if exp <= now {
        return None;
    }
    // token_use == access
    if json.get("token_use")?.as_str()? != TOKEN_USE_ACCESS {
        return None;
    }
    let username = json.get("username")?.as_str()?.to_string();
    if username.is_empty() {
        return None;
    }
    Some(Claims { username })
}

fn now_unix() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;
    use hmac::{Hmac, Mac};
    use sha2::Sha256;

    fn make_jwt(username: &str, secret: &str, exp_offset: i64) -> String {
        let now = now_unix();
        let header = URL_SAFE_NO_PAD.encode(br#"{"alg":"HS256","typ":"JWT"}"#);
        let payload = URL_SAFE_NO_PAD.encode(
            format!(
                r#"{{"iat":{now},"nbf":{now},"exp":{},"username":"{username}","ver":1,"token_use":"access"}}"#,
                now + exp_offset
            )
            .as_bytes(),
        );
        let input = format!("{header}.{payload}");
        let mut mac = Hmac::<Sha256>::new_from_slice(secret.as_bytes()).unwrap();
        mac.update(input.as_bytes());
        format!(
            "{input}.{}",
            URL_SAFE_NO_PAD.encode(mac.finalize().into_bytes())
        )
    }

    #[test]
    fn valid_token_passes() {
        let t = make_jwt("lt-0", "secret", 3600);
        let c = validate_access_token(&t, "secret").expect("应通过");
        assert_eq!(c.username, "lt-0");
    }

    #[test]
    fn wrong_secret_rejected() {
        let t = make_jwt("lt-0", "secret", 3600);
        assert!(validate_access_token(&t, "wrong").is_none());
    }

    #[test]
    fn expired_token_rejected() {
        let t = make_jwt("lt-0", "secret", -100);
        assert!(validate_access_token(&t, "secret").is_none());
    }

    #[test]
    fn tampered_payload_rejected() {
        let t = make_jwt("lt-0", "secret", 3600);
        let tampered = format!("{}X", t); // 追加字符 → 签名不匹配
        assert!(validate_access_token(&tampered, "secret").is_none());
    }
}
