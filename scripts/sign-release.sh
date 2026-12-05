#!/usr/bin/env bash
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
PROPS="${VIOLINSHEET_RELEASE_PROPS:-$HOME/.gradle/gradle.properties}"
DEBUG_KS="${VIOLINSHEET_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
TOOLS="$ANDROID_HOME/build-tools/36.0.0"
APKSIGNER=(java -jar "$TOOLS/lib/apksigner.jar")
OUT_DIR="$REPO/androidApp/build/outputs/apk/release"
UNSIGNED="$OUT_DIR/androidApp-release-unsigned.apk"
ALIGNED="$OUT_DIR/androidApp-release-aligned.apk"
SIGNED="$OUT_DIR/androidApp-release.apk"
INSTALLED_CERT=0f95e1965b17da327f62821b34787e1ce78be086a6157642a57dc43226f23a98

prop() {
    [ -f "$PROPS" ] || return 0
    { grep -E "^[[:space:]]*$1[[:space:]]*[=:]" "$PROPS" || true; } | tail -n 1 | tr -d '\r' \
        | sed -E 's/^[^=:]*[=:][[:space:]]*//; s/[[:space:]]+$//; s/\\\\/\\/g'
}

STORE_FILE="$(prop violinsheet.release.storeFile)"
KEY_ALIAS="$(prop violinsheet.release.keyAlias)"
LINEAGE="$(prop violinsheet.release.lineage)"
STORE_PASS="$(prop violinsheet.release.storePassword)"
KEY_PASS="$(prop violinsheet.release.keyPassword)"

missing=()
[ -n "$STORE_FILE" ] || missing+=(violinsheet.release.storeFile)
[ -n "$STORE_PASS" ] || missing+=(violinsheet.release.storePassword)
[ -n "$KEY_ALIAS" ] || missing+=(violinsheet.release.keyAlias)
[ -n "$KEY_PASS" ] || missing+=(violinsheet.release.keyPassword)
[ -n "$LINEAGE" ] || missing+=(violinsheet.release.lineage)
if [ ${#missing[@]} -gt 0 ]; then
    echo "Missing in $PROPS: ${missing[*]}" >&2
    exit 1
fi
for f in "$STORE_FILE" "$LINEAGE" "$DEBUG_KS"; do
    [ -f "$f" ] || { echo "Not found: $f" >&2; exit 1; }
done

cd "$REPO"
./gradlew :androidApp:assembleRelease --console=plain 2>&1 | grep -vE "^> Task|^\[=|^$"
[ -f "$UNSIGNED" ] || { echo "Not found: $UNSIGNED" >&2; exit 1; }

rm -f "$ALIGNED" "$SIGNED"
if "$TOOLS/zipalign.exe" -c -p 4 "$UNSIGNED" > /dev/null; then
    cp "$UNSIGNED" "$ALIGNED"
else
    "$TOOLS/zipalign.exe" -p 4 "$UNSIGNED" "$ALIGNED"
fi

VIOLINSHEET_STORE_PASS="$STORE_PASS" VIOLINSHEET_KEY_PASS="$KEY_PASS" "${APKSIGNER[@]}" sign \
    --ks "$DEBUG_KS" --ks-pass pass:android --ks-key-alias androiddebugkey --key-pass pass:android \
    --next-signer \
    --ks "$STORE_FILE" --ks-pass env:VIOLINSHEET_STORE_PASS --ks-key-alias "$KEY_ALIAS" --key-pass env:VIOLINSHEET_KEY_PASS \
    --lineage "$LINEAGE" --rotation-min-sdk-version 28 \
    --out "$SIGNED" "$ALIGNED"
rm -f "$ALIGNED" "$SIGNED.idsig"

verify="$("${APKSIGNER[@]}" verify --verbose --print-certs "$SIGNED" | tr -d '\r')"
lineage="$("${APKSIGNER[@]}" lineage --in "$SIGNED" --print-certs | tr -d '\r')"
printf '%s\n' "$verify" | grep -E "^Verifies|^Verified using v3 "
printf '%s\n' "$lineage" | grep -E "^Signer #[0-9]+ in lineage certificate (DN|SHA-256)"

digest() { printf '%s\n' "$1" | grep -m1 "^$2 SHA-256 digest: " | sed 's/.*: //' || true; }
signer="$(digest "$verify" "Signer #1 certificate")"
first="$(digest "$lineage" "Signer #1 in lineage certificate")"
second="$(digest "$lineage" "Signer #2 in lineage certificate")"
if [ "$first" != "$INSTALLED_CERT" ] || [ -z "$signer" ] || [ "$second" != "$signer" ]; then
    rm -f "$SIGNED"
    echo "Lineage check failed: signer #1 must be the installed copy's key $INSTALLED_CERT and signer #2 the release key; APK removed" >&2
    exit 1
fi
echo "Signed APK: $SIGNED"
