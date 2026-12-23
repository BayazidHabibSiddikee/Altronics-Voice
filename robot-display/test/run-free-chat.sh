#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/../.."
: "${RELAY_JARS:?Set RELAY_JARS to pinned JVM JSON jar directory}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cp="$RELAY_JARS/json-20240303.jar"
src=robot-display/src/main/java/com/altronics/browser/FreeChatClient.java
test=robot-display/test/FreeChatClientTest.java
if command -v javac >/dev/null 2>&1; then
  javac -cp "$cp" -d "$tmp" "$src" "$test"
else
  java -m jdk.compiler/com.sun.tools.javac.Main -cp "$cp" -d "$tmp" "$src" "$test"
fi
java -cp "$tmp:$cp" com.altronics.browser.FreeChatClientTest
