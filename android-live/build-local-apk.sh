#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to Android SDK 35 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS}"
: "${RELAY_JARS:?Set RELAY_JARS to the pinned jar directory}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to a test keystore}"
: "${APK_KEYSTORE_PASSWORD:?Set APK_KEYSTORE_PASSWORD in your environment}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS}"
out="${1:-$PWD/Altronics-Local-Voice-Relay-0.4.6.apk}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/assets/licenses"
ws="$RELAY_JARS/Java-WebSocket-1.6.0.jar"
logging="$RELAY_JARS/slf4j-api-2.0.16.jar"
nop="$RELAY_JARS/slf4j-nop-2.0.16.jar"
cp="$ANDROID_JAR:$ws:$logging:$nop"
tools="$ANDROID_BUILD_TOOLS"
"$tools/aapt2" compile --dir src/main/res -o "$tmp/res.zip"
"$tools/aapt2" link -I "$ANDROID_JAR" --manifest src/main/AndroidManifest.xml -A src/main/assets -o "$tmp/base.apk" "$tmp/res.zip"
if command -v javac >/dev/null 2>&1; then
  javac -source 17 -target 17 -encoding UTF-8 -cp "$cp" -d "$tmp/classes" $(find src/main/java -name '*.java')
else
  java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -encoding UTF-8 -cp "$cp" -d "$tmp/classes" $(find src/main/java -name '*.java')
fi
"$tools/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$tmp/dex" "$ws" "$logging" "$nop" $(find "$tmp/classes" -name '*.class')
python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1],"a"); z.write(sys.argv[2],"classes.dex"); z.close()' "$tmp/base.apk" "$tmp/dex/classes.dex"
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" --ks-pass env:APK_KEYSTORE_PASSWORD --out "$out" "$tmp/aligned.apk"
"$tools/apksigner" verify "$out"
