# Altronics Voice 0.4 — commercial backend pilot

Standalone Android 8+ client with six fictional voice styles, English/Bangla speech, and authenticated Google Gemma 4 inference through Altronics' Cloudflare Worker. This is a limited pilot, not a production billing launch.

## Test
1. Install the signed APK from downloads. Activate a tester account using a one-time code issued by the admin dashboard. Google sign-in is implemented but requires setup below.
2. Tap Test AI reply, then Talk. Android's speech recognition service may process audio online; the transcript is sent to Cloudflare. Replies use installed offline Android voices. Voices depend on installed voice packs, with different pitch and speed for six profiles.
3. Account usage displays today's reservations. Sessions are encrypted with Android Keystore and expire after seven days. Sign out revokes the session. Latest reply is displayed; this release makes independent single-turn requests.
4. The pilot does not implement robot motor control, conversation history, or paid subscriptions.

## Backend
- Worker: https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev
- Admin dashboard: /admin (administrator credential required; never store credentials in source).
- D1: altronics-voice-v04-test; schema in backend/schema.sql.
- Bindings: DB (D1), AI (Workers AI), PUBLIC_ORIGIN (the exact HTTPS origin), ADMIN_HASH (SHA-256 of a securely generated 32-byte hex administrator credential, stored as a Worker secret).
- Deployment uses the Cloudflare API with multipart metadata, main_module worker.mjs and the bindings above. No paid services activated.
- One-time invites expire after 24 hours. D1 stores hashes of invites and session tokens. Server-side admission atomically reserves a request before inference; failed requests also consume quota. 10 reservations per account per UTC day, maximum 50 globally per day, admin may lower or pause. Prompts limited to 2048 UTF-8 bytes, completion tokens capped at 512. Limits apply to this Worker, not to all Cloudflare account usage. Review Cloudflare billing separately.
- Subscriptions schema is inactive preparation only. No checkout, Paddle integration, paid entitlements, or collection of money.

## Google OAuth setup
Create a Google Cloud OAuth **web application** client with authorized redirect URI:
https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev/auth/callback
Configure consent screen and test users in Google Cloud. Configure GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET as Worker secrets. The flow uses external browser, server-side PKCE, single-use state, Google userinfo verified identity, and a separate polling proof. It only requests basic identity scopes. Do not embed the secret in Android. Until credentials are configured the server explicitly declines Google login; one-time invites provide the pilot path. Live Google sign-in still requires verification.

## Tests/build
Run python3 backend/test_quota.py, node --check backend/worker.mjs, sh test-core.sh. VoiceTest.java exercises earlier OAuth and stream fixtures and HTTP loopback. Android app requires SDK 35, min SDK 26, Java 17. The pilot APK is signed by the existing local test certificate. Never distribute a private signing key. Physical-device speech/Google login testing remains outstanding.
