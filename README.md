# YUNA AI — Android

YUNA is the YUNA-branded copy of the original Android project from JARVIS-AI.

## Current project
- Native Android application built with Kotlin and Jetpack Compose.
- Original dark-blue holographic HUD and animated assistant core.
- First-launch API endpoint, model and API-key setup.
- API key protected with AndroidX EncryptedSharedPreferences.
- OpenAI-compatible chat completions.
- Uzbek-first assistant prompt.
- Android speech-to-text input and text-to-speech responses.
- Local conversation history.
- GitHub Actions workflow for building a debug APK.

## Build
Requires JDK 17 and Gradle 8.9:
`gradle testDebugUnitTest assembleDebug`

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## API setup
Configure an HTTPS OpenAI-compatible Chat Completions endpoint, model ID and API key in the app. Never commit a real API key to GitHub.

## Important limitations
The current original JARVIS-AI main-branch app does not yet connect its wake-word service to the chat screen. Therefore the `Hey YUNA` always-listening experience is not yet active in this copy. Background microphone behavior also depends on Android permissions, the speech-recognition service and device battery settings.
