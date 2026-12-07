#!/usr/bin/env bash
# Full build: HTML + machine-readable files, then share images & icons.
set -euo pipefail
cd "$(dirname "$0")"
python3 tools/build.py
node tools/og.js
echo "Done. Upload the contents of ./public to your hosting (public_html on Hostinger)."
