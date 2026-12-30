#!/usr/bin/env bash
# Build/sign a candidate locally and replace the public APK only after certificate/version checks.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
TOOLS="$SDK/build-tools/36.0.0"
KEY_DIR="${LOWFREQ_SIGNING_DIR:-$HOME/.android/lowfreq-release}"
KEYSTORE="$KEY_DIR/lowfreq.p12"
PASS_FILE="$KEY_DIR/signing.pass"
VERSION="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts)"
CODE="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)"

[[ -n "$VERSION" && -n "$CODE" && -f "$KEYSTORE" && -f "$PASS_FILE" ]]
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT

if [[ $# -eq 0 ]]; then
  bash gradlew testDebugUnitTest assembleRelease
  UNSIGNED="$ROOT/app/build/outputs/apk/release/app-release-unsigned.apk"
elif [[ $# -eq 1 ]]; then
  UNSIGNED="$1"
else
  echo "Usage: $0 [verified CI unsigned APK]" >&2
  exit 1
fi
[[ -f "$UNSIGNED" ]]

"$TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass "file:$PASS_FILE" \
  --key-pass "file:$PASS_FILE" --v4-signing-enabled true \
  --out "$STAGE/lowfreq.apk" "$UNSIGNED"

old_cert="$("$TOOLS/apksigner" verify --print-certs docs/lowfreq.apk | grep '^Signer #1 certificate SHA-256 digest:')"
new_cert="$("$TOOLS/apksigner" verify --print-certs "$STAGE/lowfreq.apk" | grep '^Signer #1 certificate SHA-256 digest:')"
[[ -n "$old_cert" && "$old_cert" == "$new_cert" ]] || { echo "Release signer differs; refusing update." >&2; exit 1; }
badging="$("$TOOLS/aapt" dump badging "$STAGE/lowfreq.apk" | sed -n '1p')"
[[ "$badging" == *"name='dev.ziankyle.lowfreq'"* && "$badging" == *"versionCode='$CODE'"* && "$badging" == *"versionName='$VERSION'"* ]] || {
  echo "APK identity/version mismatch; refusing update." >&2
  exit 1
}
[[ -f "$STAGE/lowfreq.apk.idsig" ]]

# Prepare website markup in the same staging directory before touching published assets.
python3 - "$VERSION" "$STAGE/index.html" <<'PY'
import pathlib, re, sys
version, target = sys.argv[1:]
source = pathlib.Path("docs/index.html").read_text()
source, n = re.subn(r'lowfreq\.apk\?v=[0-9.]+', f'lowfreq.apk?v={version}', source)
source, m = re.subn(r'download="lowfreq-[0-9.]+\.apk"', f'download="lowfreq-{version}.apk"', source)
if (n, m) != (1, 1):
    raise SystemExit("Unexpected website link; refusing update.")
pathlib.Path(target).write_text(source)
PY

cp "$STAGE/lowfreq.apk" docs/lowfreq.apk
cp "$STAGE/lowfreq.apk.idsig" docs/lowfreq.apk.idsig
cp "$STAGE/index.html" docs/index.html
echo "Verified Lowfreq $VERSION staged in docs/. Commit the APK, signature and website together, then publish the GitHub release."
