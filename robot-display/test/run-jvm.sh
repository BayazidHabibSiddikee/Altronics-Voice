#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/../.."
: "${RELAY_JARS:?Set RELAY_JARS to the pinned jar directory}"
cp="$(printf "%s:" "$RELAY_JARS"/*.jar)"; cp="${cp%:}"
tmp="$(mktemp -d)";trap 'rm -rf "$tmp"' EXIT
src=robot-display/src/main/java/com/altronics/browser
core=app/src/main/java/com/altronics/browser/VoiceFaceState.java
if command -v javac >/dev/null 2>&1; then
  javac -cp "$cp" -d "$tmp" "$core" "$src/CupCakeFaceWire.java" "$src/CupCakeLoopback.java" robot-display/test/CupCakeLoopbackTest.java
else
  java -m jdk.compiler/com.sun.tools.javac.Main -cp "$cp" -d "$tmp" "$core" "$src/CupCakeFaceWire.java" "$src/CupCakeLoopback.java" robot-display/test/CupCakeLoopbackTest.java
fi
java -cp "$tmp:$cp" com.altronics.browser.CupCakeLoopbackTest
