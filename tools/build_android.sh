#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --manifest-path rust/Cargo.toml --release
if [[ -f app/libs/lovense.aar ]]; then python3 tools/prepare_sdk.py; fi
gradle :app:assembleDebug
echo "APK: app/build/outputs/apk/debug/app-debug.apk"
