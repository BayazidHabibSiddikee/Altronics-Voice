#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
pid=""
trap 'if [ -n "$pid" ]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi; rm -rf "$tmp"' EXIT
trap 'exit 0' INT TERM
mkdir -p "$tmp/home" "$tmp/config"
(
    # Strip all caller credentials, then build locally with no project account binding.
    env -i PATH="$PATH" HOME="$tmp/home" XDG_CONFIG_HOME="$tmp/config" WRANGLER_SEND_METRICS=false WRANGLER_HIDE_BANNER=true \
       node node_modules/wrangler/bin/wrangler.js deploy --dry-run --config test/wrangler.phone-fixture.jsonc --outdir "$tmp/bundle"
)
node test/start-phone-fixture.mjs "$tmp/bundle/phone-fixture-worker.js" &
pid=$!
wait "$pid"
