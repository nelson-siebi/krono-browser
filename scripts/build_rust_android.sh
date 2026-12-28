#!/usr/bin/env bash
set -euo pipefail

# Compiles core-rust/downloader into Android shared libraries (.so) for all supported ABIs
# Requires: rustup targets (aarch64-linux-android, armv7-linux-androideabi, x86_64-linux-android)
#           and `cargo install cargo-ndk` + Android NDK.

OUT_DIR="$(cd "$(dirname "$0")/.." && pwd)/android/core/downloader/src/main/jniLibs"
RUST_DIR="$(cd "$(dirname "$0")/.." && pwd)/core-rust"

echo "Building libkrono_downloader.so -> ${OUT_DIR}"
cd "${RUST_DIR}"

cargo ndk \
  -t arm64-v8a \
  -t armeabi-v7a \
  -t x86_64 \
  -o "${OUT_DIR}" \
  build --release -p krono-downloader

echo "Done! Native libraries generated:"
find "${OUT_DIR}" -name "*.so" -exec ls -lh {} +
