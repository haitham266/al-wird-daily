#!/usr/bin/env bash
# Downloads the speech model bundled with the app (quran-asr-tiny, MIT) and checks its hash.
set -euo pipefail
cd "$(dirname "$0")/.."
dir=app/src/main/assets/asr
base=https://huggingface.co/Abdou/quran-asr-tiny/resolve/main
mkdir -p "$dir"
sha=58de6db034bb4f6516b3bc1c68e7a0ac4e77abffe603a550ee87b39dcd0c7ac6
if ! echo "$sha  $dir/model.int8.onnx" | sha256sum -c --status 2>/dev/null; then
  curl -fL --retry 4 -o "$dir/model.int8.onnx" "$base/model.int8.onnx"
  echo "$sha  $dir/model.int8.onnx" | sha256sum -c
fi
