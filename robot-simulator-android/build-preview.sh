#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to Android SDK 35 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS to the SDK build-tools directory}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to your local test keystore path}"
: "${APK_KEYSTORE_PASSWORD:?Set APK_KEYSTORE_PASSWORD in your local environment}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS to the existing test signing key alias}"
dst="${1:-$PWD/Altronics-Robot-Simulator-0.4.4.apk}"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
tools="$ANDROID_BUILD_TOOLS"
"$tools/aapt2" compile --dir app/src/main/res -o "$tmp/res.zip"
"$tools/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml -A app/src/main/assets -o "$tmp/base.apk" "$tmp/res.zip"
if command -v javac >/dev/null 2>&1; then
  javac -source 17 -target 17 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp/classes" $(find app/src/main/java -name '*.java')
else
  java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp/classes" $(find app/src/main/java -name '*.java')
fi
"$tools/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$tmp/dex" $(find "$tmp/classes" -name '*.class')
python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1],"a"); z.write(sys.argv[2],"classes.dex"); z.close()' "$tmp/base.apk" "$tmp/dex/classes.dex"
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" --ks-pass env:APK_KEYSTORE_PASSWORD --out "$dst" "$tmp/aligned.apk"
"$tools/apksigner" verify "$dst"
