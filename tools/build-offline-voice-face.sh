#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to Android SDK 35 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS to the build-tools directory}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to a test keystore}"
: "${APK_KEYSTORE_PASSWORD:?Set APK_KEYSTORE_PASSWORD in your environment}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS}"
out="${1:-$PWD/Altronics-Voice-Face-0.4.5.apk}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/java"
cp -R app/src/main/java/. "$tmp/java/"
sed -i 's/ONLINE = true/ONLINE = false/' "$tmp/java/com/altronics/browser/VoiceBuild.java"
python3 - "$tmp/AndroidManifest.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
ns='http://schemas.android.com/apk/res/android'
ET.register_namespace('android',ns)
def attr(name): return f'{{{ns}}}{name}'
xml=ET.parse('app/src/main/AndroidManifest.xml')
root=xml.getroot()
for child in list(root):
    if child.tag.startswith('uses-permission'):
        root.remove(child)
root.set('package','com.altronics.voicefacepreview')
root.set(attr('versionCode'),'45')
root.set(attr('versionName'),'0.4.5-face-offline')
root.find('application').set(attr('label'),'Altronics Voice Face Preview')
ET.SubElement(root,'uses-sdk',{attr('minSdkVersion'):'26',attr('targetSdkVersion'):'35'})
xml.write(sys.argv[1],encoding='utf-8',xml_declaration=True)
PY
tools="$ANDROID_BUILD_TOOLS"
"$tools/aapt2" compile --dir app/src/main/res -o "$tmp/res.zip"
"$tools/aapt2" link -I "$ANDROID_JAR" --manifest "$tmp/AndroidManifest.xml" -A app/src/main/assets -o "$tmp/base.apk" "$tmp/res.zip"
if command -v javac >/dev/null 2>&1; then
  javac -source 17 -target 17 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp/classes" $(find "$tmp/java" -name '*.java')
else
  java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp/classes" $(find "$tmp/java" -name '*.java')
fi
"$tools/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$tmp/dex" $(find "$tmp/classes" -name '*.class')
python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1],"a"); z.write(sys.argv[2],"classes.dex"); z.close()' "$tmp/base.apk" "$tmp/dex/classes.dex"
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" --ks-pass env:APK_KEYSTORE_PASSWORD --out "$out" "$tmp/aligned.apk"
"$tools/apksigner" verify "$out"
if "$tools/aapt2" dump permissions "$out" | grep -q 'uses-permission'; then
  echo 'Offline preview unexpectedly requests permissions' >&2
  exit 1
fi
