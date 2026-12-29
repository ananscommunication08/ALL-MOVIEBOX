use crate::auth::{get_or_refresh_bearer, now_millis, CLIENT_INFO, GOGO_BFF_BASE_URL};
use crate::models::{
    ActorProfile, CastActor, DubLanguage, HomeFeed, HomeSection, MovieItem, PlayResult, SeasonInfo,
    StreamItem, SubjectDetail, SubtitleItem,
};
use once_cell::sync::Lazy;
use reqwest::Client;
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::time::Duration;

static HTTP_CLIENT: Lazy<Client> = Lazy::new(|| {
    Client::builder()
        .connect_timeout(Duration::from_secs(12))
        .timeout(Duration::from_secs(20))
        .gzip(true)
        .build()
        .unwrap_or_else(|_| Client::new())
});

pub fn http_client() -> &'static Client {
    &HTTP_CLIENT
}

fn s_opt(v: &Value, key: &str) -> String {
    v.get(key)
        .and_then(|x| x.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty() && !s.eq_ignore_ascii_case("null"))
        .unwrap_or_default()
}

fn i_opt(v: &Value, key: &str) -> i64 {
    v.get(key)
        .and_then(|x| {
            x.as_i64()
                .or_else(|| x.as_str().and_then(|s| s.parse::<i64>().ok()))
        })
        .unwrap_or(0)
}

fn is_placeholder_stream(url: &str, size: i64, duration: i64) -> bool {
    let lower = url.trim().to_lowercase();
    lower.is_empty()
        || lower.contains("80da52722ee7de7a4303290af6783424.mp4")
        || lower.contains("macdn.aoneroom.com/other/")
        || (size == 824720 && (1..=30).contains(&duration))
}

fn parse_resolutions(raw: &str) -> Vec<i32> {
    let mut out = Vec::new();
    let mut num = String::new();
    for ch in raw.chars() {
        if ch.is_ascii_digit() {
            num.push(ch);
        } else if !num.is_empty() {
            if let Ok(val) = num.parse::<i32>() {
                if (144..=4320).contains(&val) && !out.contains(&val) {
                    out.push(val);
                }
            }
            num.clear();
        }
    }
    if !num.is_empty() {
        if let Ok(val) = num.parse::<i32>() {
            if (144..=4320).contains(&val) && !out.contains(&val) {
                out.push(val);
            }
        }
    }
    let upper = raw.to_uppercase();
    if out.is_empty() {
        if upper.contains("4K") || upper.contains("UHD") || upper.contains("2160") {
            out.push(2160);
        } else if upper.contains("2K") || upper.contains("QHD") || upper.contains("1440") {
            out.push(1440);
        } else if upper.contains("FHD") || upper.contains("1080") {
            out.push(1080);
        } else if upper.contains("HD") || upper.contains("720") {
            out.push(720);
        } else if upper.contains("480") {
            out.push(480);
        } else if upper.contains("360") {
            out.push(360);
        }
    }
    out.sort_unstable();
    out
}

async fn get_gogo_json(url: &str) -> Result<Value, String> {
    let client = http_client();
    for attempt in 0..2 {
        let bearer = get_or_refresh_bearer(client, attempt == 1).await;
        let ts = now_millis();
        let resp = client
            .get(url)
            .header("User-Agent", "okhttp/4.12.0")
            .header("x-client-info", CLIENT_INFO)
            .header("x-client-status", "0")
            .header("x-tr-signature", format!("{}|2|", ts))
            .header("authorization", bearer)
            .send()
            .await
            .map_err(|e| format!("Network error: {}", e))?;

        let status = resp.status();
        if (status.as_u16() == 401 || status.as_u16() == 403) && attempt == 0 {
            continue;
        }
        if !status.is_success() {
            return Err(format!("HTTP {}", status.as_u16()));
        }
        let body = resp
            .json::<Value>()
            .await
            .map_err(|e| format!("JSON parse error: {}", e))?;
        let code = body.get("code").and_then(|c| c.as_i64()).unwrap_or(0);
        if (code == 401 || code == 1001) && attempt == 0 {
            continue;
        }
        return Ok(body);
    }
    Err("Unauthorized".to_string())
}

async fn post_gogo_json(url: &str, payload: &Value) -> Result<Value, String> {
    let client = http_client();
    for attempt in 0..2 {
        let bearer = get_or_refresh_bearer(client, attempt == 1).await;
        let ts = now_millis();
        let resp = client
            .post(url)
            .header("User-Agent", "okhttp/4.12.0")
            .header("Content-Type", "application/json; charset=utf-8")
            .header("x-client-info", CLIENT_INFO)
            .header("x-client-status", "0")
            .header("x-tr-signature", format!("{}|2|", ts))
            .header("authorization", bearer)
            .json(payload)
            .send()
            .await
            .map_err(|e| format!("Network error: {}", e))?;

        let status = resp.status();
        if (status.as_u16() == 401 || status.as_u16() == 403) && attempt == 0 {
            continue;
        }
        if !status.is_success() {
            return Err(format!("HTTP {}", status.as_u16()));
        }
        return resp
            .json::<Value>()
            .await
            .map_err(|e| format!("JSON parse error: {}", e));
    }
    Err("Unauthorized".to_string())
}

fn parse_movie_item(subj: &Value, rank: usize) -> Option<MovieItem> {
    let id = s_opt(subj, "subjectId");
    let title = s_opt(subj, "title");
    if id.is_empty() || title.is_empty() {
        return None;
    }
    let poster_url = subj
        .get("cover")
        .map(|c| s_opt(c, "url"))
        .unwrap_or_else(|| s_opt(subj, "coverUrl"));
    let backdrop_url = subj
        .get("stills")
        .map(|c| s_opt(c, "url"))
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| poster_url.clone());
    let release = s_opt(subj, "releaseDate");
    let year = if release.len() >= 4 {
        release[..4].to_string()
    } else {
        String::new()
    };
    let genre = s_opt(subj, "genre");
    let country = s_opt(subj, "countryName");
    let rating = s_opt(subj, "imdbRatingValue");
    let corner = s_opt(subj, "corner");
    let desc = s_opt(subj, "description");
    let detail_path = s_opt(subj, "detailPath");
    let raw_type = i_opt(subj, "subjectType") as i32;
    let is_series = raw_type == 2
        || raw_type == 7
        || corner.to_lowercase().contains("season")
        || corner.to_lowercase().contains("series");
    let is_short = raw_type == 7 || genre.to_lowercase().contains("short");

    let corner_badge = if !corner.is_empty() {
        corner
    } else if title.to_lowercase().contains("hindi") {
        "Hindi".to_string()
    } else {
        String::new()
    };

    Some(MovieItem {
        id,
        title,
        poster_url,
        backdrop_url,
        rating,
        year,
        genre,
        country,
        corner_badge,
        description: desc,
        detail_path,
        is_series,
        is_short,
        duration_seconds: i_opt(subj, "durationSeconds"),
        rank,
        subject_type: if raw_type > 0 { raw_type } else if is_series { 2 } else { 1 },
    })
}

fn collect_subjects_from_recommend(root: &Value) -> Vec<MovieItem> {
    let mut items = Vec::new();
    let mut seen = HashSet::new();
    let data = match root.get("data") {
        Some(d) => d,
        None => return items,
    };

    let mut push_subj = |subj: &Value| {
        if let Some(m) = parse_movie_item(subj, items.len() + 1) {
            if seen.insert(m.id.clone()) {
                items.push(m);
            }
        }
    };

    if let Some(arr) = data.get("items").and_then(|x| x.as_array()) {
        for entry in arr {
            if let Some(subj) = entry.get("subject") {
                push_subj(subj);
            } else {
                push_subj(entry);
            }
        }
    }
    if let Some(arr) = data.get("subjectList").and_then(|x| x.as_array()) {
        for entry in arr {
            push_subj(entry);
        }
    }
    if let Some(arr) = data.get("cards").and_then(|x| x.as_array()) {
        for entry in arr {
            if let Some(subj) = entry.get("subject") {
                push_subj(subj);
            }
        }
    }
    if let Some(arr) = data.get("operatingList").and_then(|x| x.as_array()) {
        for op in arr {
            if let Some(subjs) = op.get("subjects").and_then(|x| x.as_array()) {
                for entry in subjs {
                    push_subj(entry);
                }
            }
        }
    }
    items
}

pub async fn fetch_recommend(
    tag: &str,
    sub_tag: &str,
    op_id: &str,
    page: i32,
    page_size: i32,
) -> Result<Vec<MovieItem>, String> {
    let effective_op = if op_id.trim().is_empty() {
        "0"
    } else {
        op_id.trim()
    };
    let url = format!(
        "{}/recommend?tag={}&subTag={}&opId={}&page={}&pageSize={}",
        GOGO_BFF_BASE_URL,
        urlencoding::encode(tag),
        urlencoding::encode(sub_tag),
        urlencoding::encode(effective_op),
        page.max(1),
        page_size.clamp(6, 40)
    );
    let root = get_gogo_json(&url).await?;
    Ok(collect_subjects_from_recommend(&root))
}

pub async fn fetch_home_feed(tab: &str) -> Result<HomeFeed, String> {
    let norm = tab.trim().to_lowercase();

    let section_specs: Vec<(&str, &str, &str, &str, bool, Vec<&str>)> = match norm.as_str() {
        "movie" | "movies" => vec![
            ("Popular Movies", "Movies", "Popular Movies", "0", true, vec!["Cinema", "TOP Movies", "Bollywood", "Hollywood"]),
            ("Bollywood Movies", "Movies", "Bollywood Movies", "6017853301595819040", true, vec!["Bollywood", "Hindi"]),
            ("Hollywood Movies", "Movies", "Hollywood Movies", "4674513975244114264", false, vec!["Hollywood", "Action"]),
            ("For You", "Movies", "For you", "0", false, vec!["All"]),
        ],
        "anime" => vec![
            ("Trending Anime", "Anime", "Trending Anime", "9019462595941650792", true, vec!["Top Anime", "Shonen"]),
            ("Burning with Ardour", "Anime", "Burning with Ardour", "4503689175828416400", false, vec!["Action", "Fantasy"]),
            ("Adventurers' Saga", "Anime", "Adventurers' Saga", "3134335833860375240", false, vec!["Adventure"]),
            ("For You", "Anime", "For you", "0", false, vec!["All"]),
        ],
        "series" | "tv" => vec![
            ("Trending TV Series", "Series", "Trending drama", "0", true, vec!["Top Series", "Indian Drama", "Korean Drama", "Western Drama"]),
            ("Indian Drama", "Series", "Indian Drama", "933386079317675808", false, vec!["Hindi", "Drama"]),
            ("Korean Drama", "Series", "Korean Drama", "4736632688541585768", false, vec!["K-Drama"]),
            ("Western Drama", "Series", "Western Drama", "8398270291826328248", false, vec!["English"]),
        ],
        _ => vec![
            ("Trending Movies", "Movies", "Popular Movies", "0", true, vec!["Cinema", "TOP Movies", "Bollywood", "South Indian"]),
            ("Trending TV Series", "Series", "Trending drama", "0", true, vec!["Top Series", "Anime", "Asian Drama", "Indian Drama"]),
            ("Gems for you", "Movies", "Bollywood Movies", "6017853301595819040", false, vec!["Hindi", "Free"]),
            ("Hot Short TV", "Series", "Indian Drama", "933386079317675808", false, vec!["Shorts"]),
            ("Trending Now", "Movies", "Hollywood Movies", "4674513975244114264", false, vec!["Hollywood"]),
            ("Free Now!", "Anime", "Trending Anime", "9019462595941650792", false, vec!["Anime"]),
        ],
    };

    let mut handles = Vec::new();
    for (idx, (_title, tag, sub, op, _rank, _tabs)) in section_specs.iter().enumerate() {
        let tag_s = (*tag).to_string();
        let sub_s = (*sub).to_string();
        let op_s = (*op).to_string();
        handles.push(tokio::spawn(async move {
            (idx, fetch_recommend(&tag_s, &sub_s, &op_s, 1, 18).await)
        }));
    }

    let mut results: Vec<(usize, Result<Vec<MovieItem>, String>)> = Vec::new();
    for h in handles {
        if let Ok(r) = h.await {
            results.push(r);
        }
    }
    results.sort_by_key(|(i, _)| *i);

    let mut sections = Vec::new();
    let mut banners = Vec::new();
    for (idx, res) in results {
        let (title, tag, sub, op, show_rank, sub_tabs) = &section_specs[idx];
        let items = res.unwrap_or_default();
        if banners.is_empty() && !items.is_empty() {
            banners = items.iter().take(6).cloned().collect();
        }
        if !items.is_empty() {
            sections.push(HomeSection {
                id: format!("sec_{}_{}", norm, idx),
                title: (*title).to_string(),
                tag_name: (*tag).to_string(),
                sub_tag: (*sub).to_string(),
                op_id: (*op).to_string(),
                show_rank: *show_rank,
                sub_tabs: sub_tabs.iter().map(|s| (*s).to_string()).collect(),
                items,
            });
        }
    }

    if sections.is_empty() {
        return Err("Unable to load feed. Check internet and tap retry.".to_string());
    }

    Ok(HomeFeed {
        tab: tab.to_string(),
        banners,
        sections,
    })
}

pub async fn search_movies(keyword: &str, page: i32, per_page: i32) -> Result<Vec<MovieItem>, String> {
    let kw = keyword.trim();
    if kw.is_empty() {
        return Ok(Vec::new());
    }
    let url = format!("{}/subject/search/v3", GOGO_BFF_BASE_URL);
    let payload = json!({
        "page": page.max(1).to_string(),
        "perPage": per_page.clamp(10, 30).to_string(),
        "keyword": kw,
        "subjectType": "0"
    });
    let root = post_gogo_json(&url, &payload).await?;
    let mut items = Vec::new();
    if let Some(cards) = root
        .get("data")
        .and_then(|d| d.get("cards"))
        .and_then(|c| c.as_array())
    {
        for card in cards {
            if let Some(subj) = card.get("subject") {
                if let Some(item) = parse_movie_item(subj, items.len() + 1) {
                    items.push(item);
                }
            }
        }
    }
    Ok(items)
}

pub async fn fetch_subject_detail(subject_id: &str) -> Result<SubjectDetail, String> {
    let sid = subject_id.trim();
    if sid.is_empty() {
        return Err("Missing subjectId".to_string());
    }

    let detail_url = format!("{}/subject/get?subjectId={}", GOGO_BFF_BASE_URL, urlencoding::encode(sid));
    let season_url = format!(
        "{}/subject/season-info?subjectId={}",
        GOGO_BFF_BASE_URL,
        urlencoding::encode(sid)
    );

    let (detail_res, season_res) = tokio::join!(get_gogo_json(&detail_url), get_gogo_json(&season_url));
    let root = detail_res?;
    let data = root.get("data").unwrap_or(&root);
    let subj = data.get("subject").unwrap_or(data);

    let base_item = parse_movie_item(subj, 0).ok_or_else(|| "Invalid subject response".to_string())?;

    let mut cast = Vec::new();
    if let Some(arr) = subj.get("staffList").and_then(|x| x.as_array()) {
        for star in arr {
            let name = s_opt(star, "name");
            if name.is_empty() {
                continue;
            }
            cast.push(CastActor {
                staff_id: s_opt(star, "staffId"),
                name,
                character: s_opt(star, "character"),
                role: s_opt(star, "staffType").replace('_', " "),
                avatar_url: s_opt(star, "avatarUrl"),
            });
        }
    }

    let mut dubs = Vec::new();
    if let Some(arr) = subj.get("dubs").and_then(|x| x.as_array()) {
        for d in arr {
            let d_id = s_opt(d, "subjectId");
            let lang = s_opt(d, "lanName");
            if !d_id.is_empty() && !lang.is_empty() {
                dubs.push(DubLanguage {
                    subject_id: d_id,
                    language: lang,
                    detail_path: s_opt(d, "detailPath"),
                });
            }
        }
    }

    let mut seasons = Vec::new();
    if let Ok(s_root) = season_res {
        if let Some(arr) = s_root
            .get("data")
            .and_then(|d| d.get("seasons"))
            .and_then(|s| s.as_array())
        {
            for se_obj in arr {
                let se_num = i_opt(se_obj, "se") as i32;
                let max_ep = i_opt(se_obj, "maxEp") as i32;
                if se_num > 0 && max_ep > 0 {
                    let mut res_list = Vec::new();
                    if let Some(r_arr) = se_obj.get("resolutions").and_then(|x| x.as_array()) {
                        for r in r_arr {
                            if let Some(rv) = r.as_i64() {
                                res_list.push(format!("{}P", rv));
                            } else if let Some(rs) = r.get("resolution").and_then(|v| v.as_i64()) {
                                res_list.push(format!("{}P", rs));
                            }
                        }
                    }
                    seasons.push(SeasonInfo {
                        season_number: se_num,
                        max_episode: max_ep,
                        resolutions: res_list,
                    });
                }
            }
        }
    }

    let uploaded_by = subj
        .get("resource")
        .map(|r| s_opt(r, "uploadBy"))
        .filter(|s| !s.is_empty())
        .or_else(|| {
            data.get("resource")
                .map(|r| s_opt(r, "uploadBy"))
                .filter(|s| !s.is_empty())
        })
        .unwrap_or_default();

    Ok(SubjectDetail {
        subject_id: base_item.id,
        title: base_item.title,
        description: base_item.description,
        poster_url: base_item.poster_url,
        backdrop_url: base_item.backdrop_url,
        rating: base_item.rating,
        year: base_item.year,
        country: base_item.country,
        genre: base_item.genre,
        uploaded_by,
        duration_seconds: base_item.duration_seconds,
        is_series: base_item.is_series || !seasons.is_empty(),
        detail_path: base_item.detail_path,
        seasons,
        dubs,
        cast,
    })
}

/// Fetches ALL available stream qualities (360P, 480P, 720P, 1080P, 1440P, 2160P/4K)
/// with NO resolution cap so the native Google Media3 ExoPlayer plays every quality!
pub async fn fetch_streams(subject_id: &str, season: i32, episode: i32) -> Result<PlayResult, String> {
    let sid = subject_id.trim();
    if sid.is_empty() {
        return Err("Missing subjectId".to_string());
    }
    let se = season.max(0);
    let ep = episode.max(0);

    let play_url = format!(
        "{}/subject/play-info?subjectId={}&se={}&ep={}",
        GOGO_BFF_BASE_URL,
        urlencoding::encode(sid),
        se,
        ep
    );
    let root = get_gogo_json(&play_url).await?;
    let data = root.get("data").unwrap_or(&root);

    let mut streams = Vec::new();
    let mut seen_key = HashSet::new();

    for (key, default_fmt) in [
        ("dash", "DASH"),
        ("hls", "HLS"),
        ("streams", ""),
        ("downloads", "MP4"),
    ] {
        let arr = match data.get(key).and_then(|v| v.as_array()) {
            Some(a) => a,
            None => continue,
        };
        for (i, item) in arr.iter().enumerate() {
            let url = s_opt(item, "url");
            let size = i_opt(item, "size");
            let dur = i_opt(item, "duration");
            if is_placeholder_stream(&url, size, dur) {
                continue;
            }
            let fmt_raw = s_opt(item, "format");
            let format = if !fmt_raw.is_empty() {
                fmt_raw.to_uppercase()
            } else if !default_fmt.is_empty() {
                default_fmt.to_string()
            } else if url.to_lowercase().contains(".mpd") {
                "DASH".to_string()
            } else if url.to_lowercase().contains(".m3u8") {
                "HLS".to_string()
            } else {
                "MP4".to_string()
            };

            let raw_res = s_opt(item, "resolutions")
                .if_empty_or(s_opt(item, "resolution"))
                .if_empty_or(s_opt(item, "quality"));
            let res_list = parse_resolutions(&raw_res);
            let sign_cookie = s_opt(item, "signCookie");
            let mut headers = HashMap::new();
            headers.insert("User-Agent".to_string(), "okhttp/4.12.0".to_string());
            if !sign_cookie.is_empty() {
                headers.insert("Cookie".to_string(), sign_cookie);
            }
            let codec = s_opt(item, "codecName");
            let base_id = {
                let b = s_opt(item, "id");
                if b.is_empty() {
                    format!("gogo_{}_{}", key, i)
                } else {
                    b
                }
            };
            let clean_size = if size >= 65536 { size } else { 0 };

            if res_list.is_empty() {
                let dedupe = format!("{}|{}|0", url, format);
                if seen_key.insert(dedupe) {
                    streams.push(StreamItem {
                        id: base_id,
                        resolution: if format == "DASH" || format == "HLS" {
                            "Auto".to_string()
                        } else {
                            "HD".to_string()
                        },
                        resolution_value: 1080,
                        format,
                        url,
                        size_bytes: clean_size,
                        duration_seconds: dur,
                        codec_name: codec,
                        is_premium_quality: false,
                        headers,
                    });
                }
            } else {
                let is_multi = res_list.len() > 1;
                for res in res_list {
                    let dedupe = format!("{}|{}|{}", url, format, res);
                    if seen_key.insert(dedupe) {
                        streams.push(StreamItem {
                            id: if is_multi {
                                format!("{}_{}p", base_id, res)
                            } else {
                                base_id.clone()
                            },
                            resolution: format!("{}P", res),
                            resolution_value: res,
                            format: format.clone(),
                            url: url.clone(),
                            size_bytes: if is_multi { 0 } else { clean_size },
                            duration_seconds: dur,
                            codec_name: codec.clone(),
                            is_premium_quality: res >= 1080,
                            headers: headers.clone(),
                        });
                    }
                }
            }
        }
    }

    // Also pull downloadable resource MP4s (e.g., 1080P/2160P) if play-info returned few streams
    if streams.is_empty() {
        let res_url = format!(
            "{}/subject/resource?subjectId={}&page=1&perPage=100",
            GOGO_BFF_BASE_URL,
            urlencoding::encode(sid)
        );
        if let Ok(r_root) = get_gogo_json(&res_url).await {
            if let Some(arr) = r_root
                .get("data")
                .and_then(|d| d.get("list"))
                .and_then(|l| l.as_array())
            {
                for (i, item) in arr.iter().enumerate() {
                    let r_se = i_opt(item, "se") as i32;
                    let r_ep = i_opt(item, "ep") as i32;
                    if se > 0 && ep > 0 && (r_se != se || r_ep != ep) {
                        continue;
                    }
                    let url = s_opt(item, "resourceLink").if_empty_or(s_opt(item, "url"));
                    let size = i_opt(item, "size");
                    if is_placeholder_stream(&url, size, 0) {
                        continue;
                    }
                    let res = i_opt(item, "resolution") as i32;
                    let rv = if res > 0 { res } else { 720 };
                    let mut headers = HashMap::new();
                    headers.insert("User-Agent".to_string(), "okhttp/4.12.0".to_string());
                    let sign_cookie = s_opt(item, "signCookie");
                    if !sign_cookie.is_empty() {
                        headers.insert("Cookie".to_string(), sign_cookie);
                    }
                    streams.push(StreamItem {
                        id: format!("res_{}", i),
                        resolution: format!("{}P", rv),
                        resolution_value: rv,
                        format: if url.to_lowercase().contains(".mpd") {
                            "DASH"
                        } else if url.to_lowercase().contains(".m3u8") {
                            "HLS"
                        } else {
                            "MP4"
                        }
                        .to_string(),
                        url,
                        size_bytes: if size >= 65536 { size } else { 0 },
                        duration_seconds: i_opt(item, "duration"),
                        codec_name: s_opt(item, "codecName"),
                        is_premium_quality: rv >= 1080,
                        headers,
                    });
                }
            }
        }
    }

    // Parse subtitles
    let mut subtitles = Vec::new();
    if let Some(arr) = data.get("captions").and_then(|v| v.as_array()) {
        for (i, c) in arr.iter().enumerate() {
            let sub_url = s_opt(c, "url");
            if !sub_url.is_empty() {
                subtitles.push(SubtitleItem {
                    id: s_opt(c, "id").if_empty_or(format!("sub_{}", i)),
                    lan: s_opt(c, "lan"),
                    lan_name: s_opt(c, "lanName").if_empty_or(s_opt(c, "lan")),
                    url: sub_url,
                });
            }
        }
    }

    // Sort highest quality first so 2160P/1440P/1080P are right up front; keep DASH/MP4 preferred
    streams.sort_by(|a, b| {
        b.resolution_value
            .cmp(&a.resolution_value)
            .then_with(|| fmt_rank(&a.format).cmp(&fmt_rank(&b.format)))
            .then_with(|| b.size_bytes.cmp(&a.size_bytes))
    });

    let has_resource = !streams.is_empty();
    Ok(PlayResult {
        streams,
        subtitles,
        has_resource,
    })
}

fn fmt_rank(fmt: &str) -> i32 {
    match fmt.to_uppercase().as_str() {
        "MP4" => 0,
        "DASH" => 1,
        "HLS" => 2,
        _ => 3,
    }
}

pub async fn fetch_actor_profile(
    staff_id: &str,
    name: &str,
    avatar_url: &str,
    role: &str,
) -> Result<ActorProfile, String> {
    let films = search_movies(name, 1, 18).await.unwrap_or_default();
    let bio = if films.is_empty() {
        format!("{} is a featured film and television artist.", name)
    } else {
        format!(
            "{} — {}. Featuring {} popular titles available to stream and download in HD and 4K.",
            name,
            if role.is_empty() { "Actor" } else { role },
            films.len()
        )
    };
    Ok(ActorProfile {
        staff_id: staff_id.to_string(),
        name: name.to_string(),
        role: if role.is_empty() {
            "Actor".to_string()
        } else {
            role.to_string()
        },
        avatar_url: avatar_url.to_string(),
        bio,
        filmography: films,
    })
}

trait StrFallback {
    fn if_empty_or(self, other: String) -> String;
}

impl StrFallback for String {
    fn if_empty_or(self, other: String) -> String {
        if self.trim().is_empty() {
            other
        } else {
            self
        }
    }
}
