#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to Android SDK 35 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS}"
: "${RELAY_JARS:?Set RELAY_JARS to the pinned jar directory}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to a local test keystore}"
: "${APK_KEYSTORE_PASSWORD:?Set APK_KEYSTORE_PASSWORD in your environment}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS}"
out="${1:-$PWD/Altronics-Free-Voice-Preview-0.5.0.apk}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/java" "$tmp/res" "$tmp/assets"
cp -R app/src/main/java/. "$tmp/java/"
cp -R android-live/src/main/java/. "$tmp/java/"
cp -R robot-display/src/main/java/. "$tmp/java/"
cp -R app/src/main/res/. "$tmp/res/"
cp -R android-live/src/main/res/. "$tmp/res/"
cp -R app/src/main/assets/. "$tmp/assets/"
cp -R android-live/src/main/assets/. "$tmp/assets/"
sed -i 's/ONLINE = true/ONLINE = false/' "$tmp/java/com/altronics/browser/VoiceBuild.java"
grep -q 'ONLINE = false' "$tmp/java/com/altronics/browser/VoiceBuild.java"
python3 - "$tmp/AndroidManifest.xml" <<'PY'
import sys,xml.etree.ElementTree as ET
ns='http://schemas.android.com/apk/res/android'
ET.register_namespace('android',ns)
def a(name): return f'{{{ns}}}{name}'
manifest=ET.parse('app/src/main/AndroidManifest.xml')
root=manifest.getroot()
root.set('package','com.altronics.freevoicepreview')
root.set(a('versionCode'),'50')
root.set(a('versionName'),'0.5.0-free-voice')
app=root.find('application')
app.set(a('label'),'Altronics Free Voice Preview')
app.set(a('networkSecurityConfig'),'@xml/relay_network')
ET.SubElement(app,'activity',{a('name'):'com.altronics.liverelay.MainActivity',a('exported'):'false'})
ET.SubElement(app,'activity',{a('name'):'com.altronics.browser.RobotBridgeActivity',a('exported'):'false'})
ET.SubElement(app,'activity',{a('name'):'com.altronics.browser.C3LanActivity',a('exported'):'false'})
ET.SubElement(app,'activity',{a('name'):'com.altronics.browser.FreeVoiceActivity',a('exported'):'false'})
ET.SubElement(root,'uses-sdk',{a('minSdkVersion'):'26',a('targetSdkVersion'):'35'})
manifest.write(sys.argv[1],encoding='utf-8',xml_declaration=True)
PY
ws="$RELAY_JARS/Java-WebSocket-1.6.0.jar"
logging="$RELAY_JARS/slf4j-api-2.0.16.jar"
nop="$RELAY_JARS/slf4j-nop-2.0.16.jar"
cp="$ANDROID_JAR:$ws:$logging:$nop"
tools="$ANDROID_BUILD_TOOLS"
"$tools/aapt2" compile --dir "$tmp/res" -o "$tmp/res.zip"
"$tools/aapt2" link -I "$ANDROID_JAR" --manifest "$tmp/AndroidManifest.xml" -A "$tmp/assets" -o "$tmp/base.apk" "$tmp/res.zip"
if command -v javac >/dev/null 2>&1; then
  javac -source 17 -target 17 -encoding UTF-8 -cp "$cp" -d "$tmp/classes" $(find "$tmp/java" -name '*.java')
else
  java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -encoding UTF-8 -cp "$cp" -d "$tmp/classes" $(find "$tmp/java" -name '*.java')
fi
"$tools/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$tmp/dex" "$ws" "$logging" "$nop" $(find "$tmp/classes" -name '*.class')
python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1],"a"); z.write(sys.argv[2],"classes.dex"); z.close()' "$tmp/base.apk" "$tmp/dex/classes.dex"
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" --ks-pass env:APK_KEYSTORE_PASSWORD --out "$out" "$tmp/aligned.apk"
"$tools/apksigner" verify "$out"
