#!/usr/bin/env bash
set -e

APK="$1"
[ -f "$APK" ] || { echo "Usage: ./sign-apk.sh app.apk"; exit 1; }

# Find the newest Android build-tools
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)

KS="$HOME/.android-keys/release.jks"
ALIAS="mykey"
read -rsp "Keystore password (min 6 chars): " PASS; echo

# Create keystore on first run
if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$KS" -alias "$ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PASS" -keypass "$PASS" \
    -dname "CN=GP, O=MyApp, C=IN"
  echo "Keystore created at $KS. Back it up."
fi

OUT="${APK%.apk}-signed.apk"
"$BT/zipalign" -f -p 4 "$APK" /tmp/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$ALIAS" \
  --ks-pass "pass:$PASS" --key-pass "pass:$PASS" \
  --out "$OUT" /tmp/aligned.apk
"$BT/apksigner" verify --verbose "$OUT"
echo "Done: $OUT"