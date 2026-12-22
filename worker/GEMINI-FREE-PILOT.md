# Altronics: Gemini-only no-card pilot
This branch is a staging candidate based on Android pilot 0.4.2. Main, existing APKs and deployed Workers are unchanged. It does not use Google sign-in or turn on billing. Cloudflare authenticates the tester and relays a text request to the official Gemini API. The current Android app can display the ordinary reply inside Altronics and play it using device TTS.

## Before enabling
1. In [Google AI Studio projects](https://aistudio.google.com/projects), use a dedicated project confirmed to remain on Free Tier with no linked billing account. If a card or billing upgrade is required, stop. If the account cannot create a Free Tier project, stay off.
2. Set `ALTRONICS_PROVIDER_POLICY=gemini-free`, `GEMINI_MODEL=gemini-3.5-flash-lite` and `GEMINI_FREE_PROJECT_CONFIRMED=yes` only after verifying the project's billing status and the model's current eligibility. Set `GEMINI_API_KEY` as a Worker secret. Never put it in Android, Git, or chat. The owner is responsible for keeping that project unbilled; the flag is not a programmatic billing check.
3. Use an isolated test Worker whose own plan/usage is verified compatible with zero cost. Do not apply the settings to the current shared pilot until there is a safe test setup.
4. Use only synthetic/non-sensitive prompts: [Google's pricing and terms](https://ai.google.dev/gemini-api/docs/pricing#gemini-3.5-flash-lite) describe how Free Tier data may be used. Confirm provider availability first, then one prompt and one phone playback. If quota is exhausted, stay stopped; do not attach billing or use a fallback.

Gemini-only mode disables GPT, Claude and Workers AI inference. OpenAI [documents plan usage for eligible Plus and Pro accounts](https://developers.openai.com/siwc/quickstart), not reuse of a ChatGPT Free plan for this hosted app. This text-reply pilot does not claim real-time Gemini voice.

## Tested
Run `node --test worker/providers.test.mjs`. Seven tests cover configured/unconfirmed behavior, single-provider selection, and stopping on 429 without retry or provider fallback. Upstream responses were simulated. No credentials or real model requests were used.
