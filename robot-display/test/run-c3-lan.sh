#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
"${CXX:-g++}" -std=c++11 -Wall -Wextra -Werror firmware-c3-display/test/lan_host.cpp -lcrypto -o "$tmp/server"
src=robot-display/src/main/java/com/altronics/browser
if command -v javac >/dev/null 2>&1; then
  javac -d "$tmp" "$src/C3LanClient.java" robot-display/test/C3LanClientTest.java
else
  java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$src/C3LanClient.java" robot-display/test/C3LanClientTest.java
fi
java -cp "$tmp" com.altronics.browser.C3LanClientTest "$tmp/server"
