#!/usr/bin/env bash
# Builds libuneboard_jni.so for the Android ABIs the app ships and copies it into jniLibs.
# Needs: rustup targets (aarch64-linux-android, armv7-linux-androideabi, x86_64-linux-android),
# cargo-ndk, and the Android NDK (ANDROID_NDK_HOME or the default SDK location).
set -euo pipefail
cd "$(dirname "$0")"
export PATH="$HOME/.cargo/bin:$PATH"
if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  for dir in "$LOCALAPPDATA/Android/Sdk/ndk"/* "$HOME/Android/Sdk/ndk"/*; do
    [ -d "$dir" ] && ANDROID_NDK_HOME="$dir"
  done
  export ANDROID_NDK_HOME
fi
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release -p runeboard-jni
find ../app/src/main/jniLibs -name '*.so' -exec ls -l {} +
