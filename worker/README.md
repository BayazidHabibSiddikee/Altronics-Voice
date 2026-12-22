# Altronics Voice private pilot 0.4.1
The existing test Worker authenticates testers and charges one daily quota unit per selected provider. Requests may use one provider or run several in parallel; failures are shown separately and there is no automatic paid fallback. Missing configurations are not selectable. The Android app reads one reply aloud using the selected device voice. It is turn-based, not full-duplex audio or a robot controller.

Cloudflare uses the existing Workers AI binding. To enable the other providers, the operator must set the API key as a Worker secret and the model as configuration. App users never get provider keys:
- GPT: `OPENAI_API_KEY` and `OPENAI_MODEL`
- Gemini: `GEMINI_API_KEY` and `GEMINI_MODEL`
- Claude: `ANTHROPIC_API_KEY` and `ANTHROPIC_MODEL`

Consumer ChatGPT, Gemini and Claude subscriptions are not the credentials for these server-side calls. Enable providers only after confirming billing, abuse controls and provider data handling. Pilot activation codes are single-use and expire after 24 hours; create them from the existing private admin page and share privately. The signed pilot uses package `com.altronics.cloudpilot` and installs alongside the earlier account-test APK. This is a test signature, not a production signing identity. No keys are published in this branch.

## Test
- Run `node --test worker/providers.test.mjs` with Node 24 or newer.
- Run `sh test-core.sh`.
- Install the signed APK, activate, send a short question, then test the mic and a local device voice. Use the provider menu to test comparison after the operator configures more than one provider. Confirm disabled providers stay unavailable.
