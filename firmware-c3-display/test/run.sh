#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cxx="${CXX:-g++}"
flags=(-std=c++11 -Wall -Wextra -Werror -fsanitize=undefined)
"$cxx" "${flags[@]}" test/host.cpp -o "$tmp/host"
"$tmp/host"
"$cxx" "${flags[@]}" -Itest/stubs -DEXPECT_DISABLED test/entry.cpp -o "$tmp/disabled"
"$tmp/disabled"
"$cxx" "${flags[@]}" -Itest/stubs -DOLED_SDA=4 -DOLED_SCL=5 test/entry.cpp -o "$tmp/panel"
"$tmp/panel"
