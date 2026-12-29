# MovieBox Rust Edition (`rust/`)

Third implementation of MovieBox built with a **native Rust core (`libmoviebox_rust.so`)** paired with a **full native Google Media3 / ExoPlayer `1.11.2`** video player and a dark obsidian emerald-cyan Jetpack Compose UI matching the provided theme screenshots and launch logo.

## Architecture
- **Rust Core (`rust/src/`)**:
  - `auth.rs` — Automatic visitor-login JWT refresh with expiration check + MD5 client token signing
  - `api.rs` — Live async `reqwest` (`rustls-tls`) client for Home feeds, Search v3, Ranked Collections, Subject Detail, Seasons, Dubs, Cast Profiles, and **all stream qualities with NO resolution cap** (`360P`, `480P`, `720P`, `1080P`, `1440P`, `2160P / 4K`)
  - `downloader.rs` — Clean, lossless HTTP Range streaming downloader with exact pause/resume (never mutates MP4 bytes or B-frame timestamps)
  - `lib.rs` — Multi-threaded Tokio runtime exposed to Android via JNI (`RustBridge`)
- **Native Media3 / ExoPlayer (`1.11.2`)**:
  - Supports **DASH, HLS, SmoothStreaming, RTSP, MP4, MKV**
  - **Uncapped resolution** (`360P` up to `2160P / 4K` and higher)
  - Async hardware MediaCodec decoding + decoder fallback
  - Fullscreen rotation, `Tap to Lock`, `Fit / Zoom / Fill`, speed (`0.75x–2x`), `±10s` seek, quality selector (`480P / 1080P / 2160P`), and right-side Audio/Subtitle drawer
- **Theme & Logo**:
  - Launch splash logo copied directly into `android/app/src/main/res/drawable/splash_logo.png`
  - Dark obsidian (`#0B0D10`), emerald-cyan gradient (`#22D3EE` → `#2EE6A6`), gold accents (`#F5C451`)

## Build APK
### Option 1: GitHub Actions (Recommended)
Push this repo to GitHub — the `.github/workflows/build-rust-apk.yml` workflow compiles the Rust `.so` libraries (`arm64-v8a`, `armeabi-v7a`), builds the APK with Media3 `1.11.2`, and uploads the artifact **`moviebox-rust-media3-apk`**.

### Option 2: Local Machine
```bash
cd rust
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cargo ndk -t arm64-v8a -t armeabi-v7a -o android/app/src/main/jniLibs build --release
cd android
gradle assembleRelease
```
