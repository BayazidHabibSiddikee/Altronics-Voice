#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
: "${RELAY_JARS:?Set RELAY_JARS to the documented jar directory}"
cp="$RELAY_JARS/json-20240303.jar"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
p=src/main/java/com/altronics/liverelay
if command -v javac >/dev/null 2>&1; then
  javac -cp "$cp" -d "$tmp" "$p/RelayState.java" "$p/CallTransport.java" "$p/OnDeviceRelay.java" test/OnDeviceRelayTest.java
else
  java -m jdk.compiler/com.sun.tools.javac.Main -cp "$cp" -d "$tmp" "$p/RelayState.java" "$p/CallTransport.java" "$p/OnDeviceRelay.java" test/OnDeviceRelayTest.java
fi
java -cp "$tmp:$cp" com.altronics.liverelay.OnDeviceRelayTest
