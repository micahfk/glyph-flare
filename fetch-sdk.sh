#!/usr/bin/env bash
# Downloads Nothing's Glyph Developer Kit and extracts its classes into libs/glyph-sdk.jar.
# The SDK isn't included in this repository because Nothing hasn't published a license for it.
set -euo pipefail
cd "$(dirname "$0")"
COMMIT=8ee807a
URL="https://raw.githubusercontent.com/Nothing-Developer-Programme/Glyph-Developer-Kit/$COMMIT/sdk/glyph-matrix-sdk-2.0.aar"
SHA256=329393019db5f0f987c6245855d13fa273d06756c68829ca0f6ae686ba336da1
mkdir -p libs build/sdk
curl -fsSL -o build/sdk/glyph-sdk.aar "$URL"
echo "$SHA256  build/sdk/glyph-sdk.aar" | sha256sum -c - >/dev/null || {
  echo "Checksum mismatch for the downloaded SDK. Check $URL" >&2; exit 1; }
(cd build/sdk && unzip -oq glyph-sdk.aar classes.jar)
mv build/sdk/classes.jar libs/glyph-sdk.jar
echo "Saved libs/glyph-sdk.jar"
