#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
: "${RELAY_JARS:?Set RELAY_JARS to the folder with WebSocket, SLF4J and JVM JSON jars}"
cp="$(printf "%s:" "$RELAY_JARS"/*.jar)"; cp="${cp%:}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
p=src/main/java/com/altronics/liverelay
if command -v javac >/dev/null 2>&1; then
  javac -cp "$cp" -d "$tmp" "$p/RelayState.java" "$p/RelaySocket.java" "$p/CallTransport.java" test/RelaySocketTest.java
else
  java -m jdk.compiler/com.sun.tools.javac.Main -cp "$cp" -d "$tmp" "$p/RelayState.java" "$p/RelaySocket.java" "$p/CallTransport.java" test/RelaySocketTest.java
fi
java -cp "$tmp:$cp" com.altronics.liverelay.RelaySocketTest
