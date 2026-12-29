mod api;
mod auth;
mod downloader;
mod models;

use crate::models::ApiEnvelope;
use jni::objects::{JClass, JString};
use jni::sys::{jint, jstring};
use jni::JNIEnv;
use once_cell::sync::Lazy;
use std::collections::HashMap;
use tokio::runtime::Runtime;

static RT: Lazy<Runtime> = Lazy::new(|| {
    tokio::runtime::Builder::new_multi_thread()
        .worker_threads(4)
        .enable_all()
        .build()
        .expect("Failed to start MovieBox Rust runtime")
});

fn jstr(env: &mut JNIEnv, input: &JString) -> String {
    env.get_string(input)
        .map(|s| s.into())
        .unwrap_or_default()
}

fn out_jstr(env: &JNIEnv, s: String) -> jstring {
    env.new_string(s)
        .map(|js| js.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeRefreshToken(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let res = RT.block_on(async { auth::get_or_refresh_bearer(api::http_client(), true).await });
    out_jstr(&env, ApiEnvelope::success(res))
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeFetchHome(
    mut env: JNIEnv,
    _class: JClass,
    tab: JString,
) -> jstring {
    let tab_s = jstr(&mut env, &tab);
    let json = RT.block_on(async {
        match api::fetch_home_feed(&tab_s).await {
            Ok(feed) => ApiEnvelope::success(feed),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeFetchCollection(
    mut env: JNIEnv,
    _class: JClass,
    tag: JString,
    sub_tag: JString,
    op_id: JString,
    page: jint,
) -> jstring {
    let tag_s = jstr(&mut env, &tag);
    let sub_s = jstr(&mut env, &sub_tag);
    let op_s = jstr(&mut env, &op_id);
    let json = RT.block_on(async {
        match api::fetch_recommend(&tag_s, &sub_s, &op_s, page, 30).await {
            Ok(items) => ApiEnvelope::success(items),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeSearch(
    mut env: JNIEnv,
    _class: JClass,
    keyword: JString,
    page: jint,
) -> jstring {
    let kw = jstr(&mut env, &keyword);
    let json = RT.block_on(async {
        match api::search_movies(&kw, page, 24).await {
            Ok(items) => ApiEnvelope::success(items),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeFetchDetail(
    mut env: JNIEnv,
    _class: JClass,
    subject_id: JString,
) -> jstring {
    let sid = jstr(&mut env, &subject_id);
    let json = RT.block_on(async {
        match api::fetch_subject_detail(&sid).await {
            Ok(detail) => ApiEnvelope::success(detail),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeFetchStreams(
    mut env: JNIEnv,
    _class: JClass,
    subject_id: JString,
    season: jint,
    episode: jint,
) -> jstring {
    let sid = jstr(&mut env, &subject_id);
    let json = RT.block_on(async {
        match api::fetch_streams(&sid, season, episode).await {
            Ok(res) => ApiEnvelope::success(res),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeFetchActor(
    mut env: JNIEnv,
    _class: JClass,
    staff_id: JString,
    name: JString,
    avatar_url: JString,
    role: JString,
) -> jstring {
    let sid = jstr(&mut env, &staff_id);
    let nm = jstr(&mut env, &name);
    let av = jstr(&mut env, &avatar_url);
    let rl = jstr(&mut env, &role);
    let json = RT.block_on(async {
        match api::fetch_actor_profile(&sid, &nm, &av, &rl).await {
            Ok(profile) => ApiEnvelope::success(profile),
            Err(e) => ApiEnvelope::<serde_json::Value>::err(e),
        }
    });
    out_jstr(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeStartDownload(
    mut env: JNIEnv,
    _class: JClass,
    id: JString,
    url: JString,
    dest_path: JString,
    headers_json: JString,
) {
    let id_s = jstr(&mut env, &id);
    let url_s = jstr(&mut env, &url);
    let dest_s = jstr(&mut env, &dest_path);
    let hdr_s = jstr(&mut env, &headers_json);
    let headers: HashMap<String, String> = serde_json::from_str(&hdr_s).unwrap_or_default();
    RT.block_on(async {
        downloader::start_download(id_s, url_s, dest_s, headers).await;
    });
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativePauseDownload(
    mut env: JNIEnv,
    _class: JClass,
    id: JString,
) {
    let id_s = jstr(&mut env, &id);
    RT.block_on(async {
        downloader::pause_download(&id_s).await;
    });
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeCancelDownload(
    mut env: JNIEnv,
    _class: JClass,
    id: JString,
) {
    let id_s = jstr(&mut env, &id);
    RT.block_on(async {
        downloader::cancel_download(&id_s).await;
    });
}

#[no_mangle]
pub extern "system" fn Java_com_aistudio_moviebox_rust_RustBridge_nativeDownloadsJson(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let list = RT.block_on(async { downloader::snapshot_all().await });
    out_jstr(&env, ApiEnvelope::success(list))
}
