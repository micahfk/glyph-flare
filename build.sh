#!/usr/bin/env bash
# Builds build/GlyphFlare.apk with plain SDK tools (aapt, javac, dx, zipalign, apksigner). No Gradle.
#
# Needs:
#   ANDROID_JAR    platforms/android-36/android.jar (used by javac)
#   AAPT_JAR       platforms/android-34/android.jar (optional; the Debian/Ubuntu aapt can't read
#                  the API 36 resource table, so use 34 for aapt. targetSdk is still 36.)
#   KEYSTORE_PASS  password for your signing keystore
#   KEYSTORE       path to the keystore (default: glow.keystore; created on first build if missing)
#   KEY_ALIAS      key alias (default: glow)
#
# Keep the same keystore for every build, or Android won't install updates over the old app.
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR=${ANDROID_JAR:?set ANDROID_JAR to platforms/android-36/android.jar}
AAPT_JAR=${AAPT_JAR:-$ANDROID_JAR}
KEYSTORE=${KEYSTORE:-glow.keystore}
KEY_ALIAS=${KEY_ALIAS:-glow}
KEYSTORE_PASS=${KEYSTORE_PASS:?set KEYSTORE_PASS to your keystore password}
[ -f libs/glyph-sdk.jar ] || ./fetch-sdk.sh

rm -rf build/gen build/classes build/dex build/*.apk && mkdir -p build/gen build/classes build/dex
aapt package -f -m -J build/gen -M src/main/AndroidManifest.xml -S src/main/res -I "$AAPT_JAR" \
  --min-sdk-version 34 --target-sdk-version 36 -F build/unsigned.apk
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR" -cp libs/glyph-sdk.jar \
  -d build/classes $(find src/main/java build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/dex/classes.dex build/classes libs/glyph-sdk.jar
(cd build/dex && zip -q ../unsigned.apk classes.dex)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
if [ ! -f "$KEYSTORE" ]; then
  echo "Creating a new signing key in $KEYSTORE"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -keypass "$KEYSTORE_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Glyph Flare" >/dev/null 2>&1
fi
KS_PASS="$KEYSTORE_PASS" apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KS_PASS --key-pass env:KS_PASS --out build/GlyphFlare.apk build/aligned.apk
apksigner verify build/GlyphFlare.apk && echo "Built build/GlyphFlare.apk"
