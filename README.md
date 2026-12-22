# Altronics Voice 0.3.0 | Android account test
This standalone Android 8+ test client is for local use. It uses OpenAI's direct client registration for locally hosted tools. It has no API key, developer account secret, paid API fallback, robot control or embedded login page. BrowserCore is shared with the earlier prototype. Talk and Send use only ChatSession.ask. The sample buttons play fixed greetings locally.

## Try it
1. Install the signed APK and tap a persona to preview. Install English or Bangla offline voices in Android settings if needed. Device voice saves one preference per persona per language. Pitch and speed vary even if the same base voice is used.
2. Tap Continue with ChatGPT. Use the system browser on this phone, select the intended workspace if offered and review the requested plan permissions. Keep the app running. After the browser reports a callback, switch back to Altronics. The callback uses 127.0.0.1 with a temporary random port. Do not share the URL.
3. If access is granted, check the selected model and tap Test account. A completed text response verifies a request on this registration. The app cannot independently confirm the workspace name. Test account consumes one request. Eligible requests count toward plan limits or available credits. Check Manage usage before testing.
4. Tap Talk and ask a new question. Try all six profiles. The Android speech recognizer may send audio to its own service. Text goes directly to OpenAI, including the last six exchanges in this session. Reply playback requires an installed offline Android TTS voice. Use Replay if Altronics was backgrounded. Changing language, persona or model clears conversational context.
5. Sign out ends the local session and requests refresh token revocation. Tokens are held in process memory only. Installation ID, registration ID, subject ID, and voice preferences remain locally for return visits. Use Other workspace while disconnected for a new registration. Clear app data to remove local identifiers. To revoke access separately, review ChatGPT settings.

## Limits
OpenAI lists eligible Plus and Pro accounts. Team access is unconfirmed. Rejection, a missing permission, or inability to list models does not independently identify the reason. Browser handoff, OS process lifetime, speech recognition, actual plan access and voice playback require a physical test. This is turn-based, not continuous audio. No sign-in is required to hear persona samples.

## Build
Open the folder with Android Studio, SDK 35, JDK 17 and Gradle 8.9. Run gradle :app:assembleDebug. The supplied APK was built directly with Android 35 build tools, javac 17 source level and D8, then aligned and signed with a local test key. Rebuilds have a different signature. Never distribute a signing key.
Run sh test-core.sh for shared core logic. VoiceTest.java exercises fixture-based token validation and streaming with the compiled app classes, Android SDK android.jar and org.json:json:20240303 on the JVM classpath (place org.json before android.jar). No fixture contacts an account.
https://developers.openai.com/siwc/token-sharing-open-source
