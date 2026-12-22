# Altronics authentication and provider readiness
This is a diagnostics-only branch based on Android pilot 0.4.2. It does not modify the APK, the audio patch, live provider settings, or the deployed Worker.

## Turn on Google sign-in for the test Worker
1. In the Altronics-owned Google Cloud project, set up the Google Auth platform consent screen and applicable test users. Create an OAuth client of type **Web application**. The callback belongs to the backend, not the APK.
2. Add `https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev/auth/callback` as the exact authorized redirect URI.
3. On the existing `altronics-voice-v04-test` Worker, set `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, and `GOOGLE_ALLOWED_EMAILS`. Store the secret and allowlist as Worker secrets. Do not send passwords, verification codes, or secrets in chat or commit them. Preserve existing Worker settings.
4. Run `python3 doctor.py` to check the public configuration flag without sending a model request. Then physically sign in on an allowlisted Android account, confirm the provider page is reachable, and verify a non-allowlisted test identity is rejected. The health flag alone does not verify Google login.

## Verify providers separately
Google sign-in establishes Altronics identity. ChatGPT or Gemini app subscriptions do not provide hosted API access. The existing adapters take each approved service's API key and model from Worker settings. Use an isolated provider project with explicit cost and abuse limits. Do not enable billing merely to run this check.
- GPT: `OPENAI_API_KEY`, `OPENAI_MODEL`.
- Gemini: `GEMINI_API_KEY`, `GEMINI_MODEL`.
- Claude: `ANTHROPIC_API_KEY`, `ANTHROPIC_MODEL`.

An operator already holding a disposable pilot session from the official activation flow can run `python3 doctor.py --check-providers` for a read-only availability check. Do not extract sessions from Android or share them. With approval for one potentially billable test request, `python3 doctor.py --live-provider gemini` sends exactly one synthetic sentence to the chosen enabled provider and never prints the credential or response. Run each provider independently before testing comparison. Realtime audio is a different integration; this script does not test microphone capture, spoken interruption, or streaming.

The checker uses Python 3 and curl. Local tests: `python3 -m unittest -v test_doctor.py`.

References: [Google Web Server OAuth](https://developers.google.com/identity/protocols/oauth2/web-server) · [ChatGPT plan sharing](https://developers.openai.com/siwc/token-sharing-open-source) · [Gemini API OAuth](https://ai.google.dev/gemini-api/docs/oauth).
