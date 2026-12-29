use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct MovieItem {
    pub id: String,
    pub title: String,
    pub poster_url: String,
    pub backdrop_url: String,
    pub rating: String,
    pub year: String,
    pub genre: String,
    pub country: String,
    pub corner_badge: String,
    pub description: String,
    pub detail_path: String,
    pub is_series: bool,
    pub is_short: bool,
    pub duration_seconds: i64,
    pub rank: usize,
    pub subject_type: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct HomeSection {
    pub id: String,
    pub title: String,
    pub tag_name: String,
    pub sub_tag: String,
    pub op_id: String,
    pub show_rank: bool,
    pub sub_tabs: Vec<String>,
    pub items: Vec<MovieItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct HomeFeed {
    pub tab: String,
    pub banners: Vec<MovieItem>,
    pub sections: Vec<HomeSection>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct CastActor {
    pub staff_id: String,
    pub name: String,
    pub character: String,
    pub role: String,
    pub avatar_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct DubLanguage {
    pub subject_id: String,
    pub language: String,
    pub detail_path: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SeasonInfo {
    pub season_number: i32,
    pub max_episode: i32,
    pub resolutions: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SubjectDetail {
    pub subject_id: String,
    pub title: String,
    pub description: String,
    pub poster_url: String,
    pub backdrop_url: String,
    pub rating: String,
    pub year: String,
    pub country: String,
    pub genre: String,
    pub uploaded_by: String,
    pub duration_seconds: i64,
    pub is_series: bool,
    pub detail_path: String,
    pub seasons: Vec<SeasonInfo>,
    pub dubs: Vec<DubLanguage>,
    pub cast: Vec<CastActor>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct StreamItem {
    pub id: String,
    pub resolution: String,
    pub resolution_value: i32,
    pub format: String,
    pub url: String,
    pub size_bytes: i64,
    pub duration_seconds: i64,
    pub codec_name: String,
    pub is_premium_quality: bool,
    pub headers: HashMap<String, String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SubtitleItem {
    pub id: String,
    pub lan: String,
    pub lan_name: String,
    pub url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct PlayResult {
    pub streams: Vec<StreamItem>,
    pub subtitles: Vec<SubtitleItem>,
    pub has_resource: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct ActorProfile {
    pub staff_id: String,
    pub name: String,
    pub role: String,
    pub avatar_url: String,
    pub bio: String,
    pub filmography: Vec<MovieItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct DownloadStatus {
    pub id: String,
    pub state: String, // "downloading" | "paused" | "completed" | "failed"
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    pub speed_bytes_per_sec: u64,
    pub file_path: String,
    pub error: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ApiEnvelope<T> {
    pub ok: bool,
    pub data: Option<T>,
    pub error: String,
}

impl<T> ApiEnvelope<T> {
    pub fn success(data: T) -> String
    where
        T: Serialize,
    {
        serde_json::to_string(&ApiEnvelope {
            ok: true,
            data: Some(data),
            error: String::new(),
        })
        .unwrap_or_else(|_| r#"{"ok":false,"data":null,"error":"serialization error"}"#.to_string())
    }
}

impl ApiEnvelope<serde_json::Value> {
    pub fn err(msg: impl Into<String>) -> String {
        serde_json::to_string(&ApiEnvelope::<serde_json::Value> {
            ok: false,
            data: None,
            error: msg.into(),
        })
        .unwrap_or_else(|_| r#"{"ok":false,"data":null,"error":"unknown error"}"#.to_string())
    }
}
