#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
ndk=${ANDROID_NDK_HOME:-"${ANDROID_HOME:?Set ANDROID_HOME}/ndk/30.0.16248370"}
case "$(uname -s)" in
  Linux) host=linux-x86_64 ;;
  Darwin) host=darwin-x86_64 ;;
  *) echo "Build on Linux or macOS, or use GitHub Actions" >&2; exit 1 ;;
esac
bin="$ndk/toolchains/llvm/prebuilt/$host/bin"
export CARGO_TARGET_DIR="$PWD/core/target"
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
for spec in 'arm64-v8a aarch64-linux-android aarch64-linux-android' \
            'armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi' \
            'x86_64 x86_64-linux-android x86_64-linux-android'; do
  read -r abi target clang <<< "$spec"
  linker="$bin/${clang}26-clang"
  test -x "$linker" || { echo "Missing NDK compiler: $linker" >&2; exit 1; }
  key=$(tr '[:lower:]-' '[:upper:]_' <<< "$target")
  env "CARGO_TARGET_${key}_LINKER=$linker" cargo build --manifest-path core/Cargo.toml --release --locked --target "$target"
  mkdir -p "app/src/main/jniLibs/$abi"
  cp "$CARGO_TARGET_DIR/$target/release/libreo.so" "app/src/main/jniLibs/$abi/libreo.so"
done
