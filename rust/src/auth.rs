use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use base64::Engine;
use md5::{Digest, Md5};
use once_cell::sync::Lazy;
use reqwest::Client;
use serde_json::Value;
use std::time::{SystemTime, UNIX_EPOCH};
use tokio::sync::RwLock;

pub const GOGO_BFF_BASE_URL: &str = "https://api.lookr.cloud/wefeed-gogo-bff";
pub const VISITOR_LOGIN_URL: &str = "https://api.lookr.cloud/wefeed-gogo-bff/user/visitor-login";
pub const CLIENT_INFO: &str = r#"{"package_name":"com.wecloud.lookr","version_name":"3.0.16.0706.03","version_code":316,"os":"android","os_version":"14","install_ch":"google-play","device_id":"45fc9f58647307f975f5c2e70048a08e","install_store":"ps","gaid":"ad74fab5dc9bf1f9","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia/Kolkata","sp_code":"405872"}"#;

const FALLBACK_BEARER: &str = "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs";

struct TokenState {
    bearer: String,
    refreshed_once: bool,
}

static TOKEN_STATE: Lazy<RwLock<TokenState>> = Lazy::new(|| {
    RwLock::new(TokenState {
        bearer: FALLBACK_BEARER.to_string(),
        refreshed_once: false,
    })
});

pub fn now_millis() -> u128 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0)
}

pub fn now_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

pub fn normalize_bearer(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        String::new()
    } else if trimmed.starts_with("Bearer ") {
        trimmed.to_string()
    } else {
        format!("Bearer {}", trimmed)
    }
}

pub fn is_jwt_expired(bearer_or_jwt: &str) -> bool {
    let raw = bearer_or_jwt
        .strip_prefix("Bearer")
        .unwrap_or(bearer_or_jwt)
        .trim();
    let mut parts = raw.split('.');
    let _header = parts.next();
    let payload_b64 = match parts.next() {
        Some(p) if !p.is_empty() => p,
        _ => return true,
    };
    let clean = payload_b64.trim_end_matches('=');
    let bytes = match URL_SAFE_NO_PAD.decode(clean) {
        Ok(b) => b,
        Err(_) => return true,
    };
    let parsed: Value = match serde_json::from_slice(&bytes) {
        Ok(v) => v,
        Err(_) => return true,
    };
    let exp = parsed.get("exp").and_then(|v| v.as_u64()).unwrap_or(0);
    exp == 0 || exp <= now_secs().saturating_add(60)
}

pub fn generate_client_token() -> String {
    let ts = now_secs().to_string();
    let reversed: String = ts.chars().rev().collect();
    let mut hasher = Md5::new();
    hasher.update(reversed.as_bytes());
    let digest = hasher.finalize();
    let hex: String = digest.iter().map(|b| format!("{:02x}", b)).collect();
    format!("{},{}", ts, hex)
}

pub async fn get_or_refresh_bearer(client: &Client, force_refresh: bool) -> String {
    if !force_refresh {
        let guard = TOKEN_STATE.read().await;
        if guard.refreshed_once && !guard.bearer.is_empty() && !is_jwt_expired(&guard.bearer) {
            return guard.bearer.clone();
        }
    }

    let ts = now_millis();
    let fresh = client
        .post(VISITOR_LOGIN_URL)
        .header("User-Agent", "okhttp/4.12.0")
        .header("Content-Type", "application/json; charset=utf-8")
        .header("x-client-info", CLIENT_INFO)
        .header("x-client-status", "0")
        .header("x-tr-signature", format!("{}|2|", ts))
        .body("{}")
        .send()
        .await;

    if let Ok(resp) = fresh {
        if resp.status().is_success() {
            if let Ok(json) = resp.json::<Value>().await {
                if let Some(tok) = json
                    .get("data")
                    .and_then(|d| d.get("token"))
                    .and_then(|t| t.as_str())
                {
                    let norm = normalize_bearer(tok);
                    if !norm.is_empty() {
                        let mut guard = TOKEN_STATE.write().await;
                        guard.bearer = norm.clone();
                        guard.refreshed_once = true;
                        return norm;
                    }
                }
            }
        }
    }

    let guard = TOKEN_STATE.read().await;
    guard.bearer.clone()
}
