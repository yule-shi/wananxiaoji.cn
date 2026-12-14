#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set path to Android 35 android.jar}"
: "${BUILD_TOOLS:?Set Android build tools directory}"
: "${ECJ_JAR:?Set Eclipse compiler jar}"
: "${SIGNING_KEYSTORE:?Set signing store}"
: "${SIGNING_PASSWORD_FILE:?Set private password file}"
out="${1:?Absolute output APK path}"
python3 assemble.py
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/generated"
"$BUILD_TOOLS/aapt2" compile --dir res -o "$tmp/resources.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets --java "$tmp/generated" -o "$tmp/base.apk" "$tmp/resources.zip"
python3 - "$ANDROID_JAR" "$tmp/android-stubs.jar" <<'PYANDROID'
import zipfile, sys
with zipfile.ZipFile(sys.argv[1]) as source, zipfile.ZipFile(sys.argv[2],"w",zipfile.ZIP_DEFLATED) as target:
    for name in source.namelist():
        if name.endswith(".class") and not name.startswith(("java/","javax/","org/w3c/","org/xml/")):
            target.writestr(name,source.read(name))
PYANDROID
java -jar "$ECJ_JAR" -17 -encoding UTF-8 -proc:none -classpath "$tmp/android-stubs.jar"   -d "$tmp/classes" java/*.java "$tmp/generated/cn/wananxiaoji/campus/R.java"
(cd "$tmp/classes"; zip -q -r "$tmp/classes.jar" .)
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
zip -q -j "$tmp/base.apk" "$tmp/dex/classes.dex"
"$BUILD_TOOLS/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
export WANAN_BUILD_PASSWORD="$(cat "$SIGNING_PASSWORD_FILE")"
"$BUILD_TOOLS/apksigner" sign --v4-signing-enabled false --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-studio-release}"   --ks-pass env:WANAN_BUILD_PASSWORD --key-pass env:WANAN_BUILD_PASSWORD --out "$out" "$tmp/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose "$out"
"$BUILD_TOOLS/zipalign" -c 4 "$out"
