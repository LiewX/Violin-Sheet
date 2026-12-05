#!/usr/bin/env bash
set -euo pipefail

if [ $# -ne 1 ]; then
    echo "Usage: bash scripts/make-release-key.sh <folder outside the repo>" >&2
    exit 1
fi

REPO="$(cd "$(dirname "$0")/.." && pwd -P)"
DEBUG_KS="${VIOLINSHEET_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
APKSIGNER=(java -jar "$ANDROID_HOME/build-tools/36.0.0/lib/apksigner.jar")
KEYTOOL=keytool
command -v keytool > /dev/null || KEYTOOL="$JAVA_HOME/bin/keytool"
ALIAS=violinsheet

parent="$(dirname "$1")"
[ -d "$parent" ] || { echo "Parent folder not found: $parent" >&2; exit 1; }
DIR="$(cd "$parent" && pwd -P)/$(basename "$1")"
dir_lc="$(printf '%s' "$DIR" | tr '[:upper:]' '[:lower:]')"
repo_lc="$(printf '%s' "$REPO" | tr '[:upper:]' '[:lower:]')"
case "$dir_lc/" in
    "$repo_lc"/*) echo "Refusing a folder inside the repo: $DIR" >&2; exit 1 ;;
    *onedrive*) echo "Refusing a OneDrive folder: $DIR" >&2; exit 1 ;;
esac

KS="$DIR/release.jks"
LINEAGE="$DIR/lineage.bin"
for f in "$KS" "$LINEAGE"; do
    [ ! -e "$f" ] || { echo "Already exists, not overwriting: $f" >&2; exit 1; }
done
[ -f "$DEBUG_KS" ] || { echo "Debug keystore not found: $DEBUG_KS" >&2; exit 1; }

read -rp "Your name for the certificate: " name
read -rsp "New release key password (6+ characters): " VIOLINSHEET_NEW_PASS; echo
read -rsp "Repeat the password: " again; echo
[ "$VIOLINSHEET_NEW_PASS" = "$again" ] || { echo "Passwords differ" >&2; exit 1; }
[ ${#VIOLINSHEET_NEW_PASS} -ge 6 ] || { echo "Password too short" >&2; exit 1; }
export VIOLINSHEET_NEW_PASS

mkdir -p "$DIR"
"$KEYTOOL" -genkeypair -keystore "$KS" -storetype PKCS12 -alias "$ALIAS" \
    -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=$name" \
    -storepass:env VIOLINSHEET_NEW_PASS -keypass:env VIOLINSHEET_NEW_PASS

if ! "${APKSIGNER[@]}" rotate --out "$LINEAGE" \
    --old-signer --ks "$DEBUG_KS" --ks-pass pass:android --ks-key-alias androiddebugkey --key-pass pass:android \
    --new-signer --ks "$KS" --ks-pass env:VIOLINSHEET_NEW_PASS --ks-key-alias "$ALIAS" --key-pass env:VIOLINSHEET_NEW_PASS; then
    rm -f "$KS" "$LINEAGE"
    echo "Creating the lineage failed; removed the new $KS so the script can be rerun" >&2
    exit 1
fi

win() { command -v cygpath > /dev/null && cygpath -m "$1" || printf '%s' "$1"; }
cat <<EOF

Created $KS and $LINEAGE.
Add these lines to ~/.gradle/gradle.properties and fill in the password on both password lines:

violinsheet.release.storeFile=$(win "$KS")
violinsheet.release.storePassword=
violinsheet.release.keyAlias=$ALIAS
violinsheet.release.keyPassword=
violinsheet.release.lineage=$(win "$LINEAGE")

Back up the whole folder $DIR and $DEBUG_KS somewhere safe (not in the repo).
Every update is signed with all three files; without them the app would have to be uninstalled, losing its data.
EOF
