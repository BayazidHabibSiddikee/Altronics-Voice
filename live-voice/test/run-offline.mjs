import { mkdtempSync, mkdirSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { spawnSync } from "node:child_process";

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const work = mkdtempSync(join(tmpdir(), "altronics-local-"));
const home = join(work, "config"), cache = join(work, "cache");
mkdirSync(home);
mkdirSync(cache);
const env = {
  ...process.env,
  XDG_CONFIG_HOME: home, XDG_CACHE_HOME: cache,
  WRANGLER_SEND_METRICS: "false", WRANGLER_HIDE_BANNER: "true",
  // The local fixture never inherits Cloudflare account credentials.
};
for (const key of Object.keys(env)) {
  if (key.startsWith("CLOUDFLARE_") || key.startsWith("CF_API_")) delete env[key];
}
function run(label, args) {
  console.log("\n" + label);
  const child = spawnSync(process.execPath, args, { cwd: root, env, stdio: "inherit", timeout: 120000 });
  if (child.error || child.status !== 0) throw Error(label + " failed" + (child.error ? ": " + child.error.message : ""));
}
try {
  console.log("No deployment, microphones, credentials, or model API calls. All audio frames are synthetic.");
  run("Run provider and traffic-policy checks", ["--test", "test/policy.test.mjs"]);
  run("Bundle the disabled-by-default pilot (dry run)", ["node_modules/wrangler/bin/wrangler.js", "deploy", "--dry-run", "--outdir", join(work, "pilot")]);
  run("Bundle the local-only fixture (dry run)", ["node_modules/wrangler/bin/wrangler.js", "deploy", "--dry-run", "--config", "test/wrangler.fixture.jsonc", "--outdir", join(work, "fixture")]);
  run("Exercise the SDK WebSocket with synthetic frames", ["test/socket-smoke.mjs", join(work, "fixture", "fixture-worker.js")]);
} catch(error) {
  console.error(error.message);
  process.exitCode = 1;
} finally {
  rmSync(work, { recursive: true, force: true });
}
