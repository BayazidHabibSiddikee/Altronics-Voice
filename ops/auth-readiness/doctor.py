#!/usr/bin/env python3
"""Credential-safe checks for the Altronics 0.4.2 test Worker."""
import argparse
import getpass
import json
import re
import sys
import subprocess

ORIGIN = "https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev"
PROVIDERS = ("cloudflare", "openai", "gemini", "claude")
MAX_RESPONSE = 32_768

class PilotHTTPError(Exception):
    def __init__(self, code):
        self.code = code

def request(path, session=None, body=None):
    # Supply credentials over stdin, not as command-line arguments.
    configuration = ['header = "Accept: application/json"']
    if session:
        if not re.fullmatch(r"[0-9a-f]{64}", session):
            raise ValueError("Invalid session")
        configuration.append('header = "Authorization: Bearer ' + session + '"')
    if body is not None:
        configuration.extend(['header = "Content-Type: application/json"',
                              "data-binary = " + json.dumps(json.dumps(body))])
    call = subprocess.run(["curl", "--disable", "--silent", "--show-error",
                           "--proto", "=https", "--max-redirs", "0", "--max-time", "35",
                           "--max-filesize", str(MAX_RESPONSE), "--config", "-",
                           "--write-out", "\\n%{http_code}", ORIGIN + path],
                          input=("\n".join(configuration)+"\n").encode(),
                          capture_output=True, timeout=40, check=True)
    raw, _, status = call.stdout.rpartition(b"\n")
    if len(raw) > MAX_RESPONSE or not status.isdigit():
        raise ValueError("Invalid response")
    if status != b"200":
        raise PilotHTTPError(int(status))
    decoded = json.loads(raw)
    if not isinstance(decoded, dict):
        raise ValueError("Expected JSON object")
    return decoded

def run(args, fetch=request, prompt=getpass.getpass, out=print):
    health = fetch("/health")
    if health.get("service") != "Altronics Voice" or not isinstance(health.get("google"), bool):
        raise ValueError("Unexpected health response")
    google = health["google"]
    out("Google OAuth: " + ("configured; physical login not verified" if google else "not configured"))
    if not args.check_providers and not args.live_provider:
        out("No provider requests sent.")
        return 0 if google else 2
    session = prompt("Paste an existing pilot session in your private terminal (hidden): ").strip()
    if not re.fullmatch(r"[0-9a-f]{64}", session):
        raise ValueError("Invalid session format; this is not an invitation code")
    result = fetch("/providers", session).get("providers")
    if not isinstance(result, dict):
        raise ValueError("Provider list unavailable")
    enabled = {p: isinstance(result.get(p), str) and bool(result[p]) for p in PROVIDERS}
    for provider, ready in enabled.items():
        out(f"{provider}: {'configured' if ready else 'not configured'}")
    if not args.live_provider:
        out("No model requests sent.")
        return 0
    provider = args.live_provider
    if not enabled[provider]:
        out("Selected provider is not configured. No model request sent.")
        return 2
    response = fetch("/chat", session, {"persona": 2, "language": "en",
                    "text": "Say hello in three words or fewer.", "providers": [provider]})
    rows = response.get("results")
    if not isinstance(rows, list) or len(rows) != 1 or not isinstance(rows[0], dict):
        raise ValueError("Unexpected live provider response")
    row = rows[0]
    if row.get("provider") != provider or not isinstance(row.get("answer"), str) or not row["answer"].strip():
        raise ValueError("Selected provider did not return a reply")
    out(f"{provider}: authenticated live reply verified (response not printed).")
    return 0

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--check-providers", action="store_true", help="list availability; no model requests")
    group.add_argument("--live-provider", choices=PROVIDERS, help="send exactly one synthetic model request; may incur provider charges")
    args = parser.parse_args()
    try:
        return run(args)
    except PilotHTTPError as error:
        print(f"Pilot returned HTTP {error.code}; no retry performed.", file=sys.stderr)
        return 1
    except (OSError, subprocess.SubprocessError, TimeoutError, ValueError, EOFError):
        print("Could not complete the check. Check the network, session or pilot configuration.", file=sys.stderr)
        return 1

if __name__ == "__main__":
    raise SystemExit(main())
