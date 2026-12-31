#!/usr/bin/env bash
# Downloads the model and the public test voices, then writes eval-data/.
set -euo pipefail
cd "$(dirname "$0")/../.."
command -v ffmpeg >/dev/null || sudo apt-get install -y -q ffmpeg >/dev/null
pip install -q sherpa-onnx==1.13.0 numpy
./scripts/fetch-model.sh
w=$(mktemp -d); mkdir -p "$w/voices"
for v in kareem-medium SA_miro-high SA_dii-high; do
  curl -sfL "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ar_JO-$v.tar.bz2" | tar xj -C "$w/voices"
done
git clone -q --depth 1 https://github.com/yasinULLAH/islamic-audio-library "$w/lib"
git clone -q --depth 1 https://github.com/rn0x/Adhkar-json "$w/human"
python tools/voice-eval/make_eval.py "$w" eval-data
