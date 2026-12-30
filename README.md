# YUNA AI — Android Voice Assistant

YUNA is a native Android voice-first AI assistant built with Kotlin and Jetpack Compose.

## Implemented in this branch

- Native Android app with animated dark YUNA HUD.
- HTTPS OpenAI-compatible Chat Completions configuration.
- API key stored with AndroidX EncryptedSharedPreferences.
- Uzbek-first AI system instruction and chat history.
- Speech recognition input and Android Text-to-Speech output (voice/language support depends on installed Android speech services).
- Opt-in foreground service for the "Hey YUNA" wake phrase; continuous recognition reliability depends on the device speech provider, microphone permission, Android background limits, and battery management.
- Local Android actions:
  - Open matching installed launcher apps (for example, "YouTube'ni och").
  - List launchable apps.
  - Open Wi-Fi, Bluetooth, and general Android settings pages.
  - Raise/lower/mute device audio where Android permits it.
- Local reminders using AlarmManager and Android notifications. Notification permission must be granted on Android 13+.
- GitHub Actions workflow for unit tests and debug APK artifact.

## Current limitations — do not treat as implemented

- No unrestricted JARVIS-style control of the whole phone. Android permissions and OS security boundaries remain in force.
- No direct Wi-Fi/Bluetooth radio toggling on modern Android; YUNA opens the official settings screen.
- No banking/payment execution, message sending, social publishing, or permanent file deletion integration yet.
- No Accessibility Service automation, Notification Listener, camera vision, or MediaProjection screen analysis yet.
- No web search integration yet.
- The wake phrase is based on Android SpeechRecognizer, not a dedicated always-on low-power wake-word model. It may stop under vendor battery management and is not guaranteed to work with the screen off.
- Reminders currently understand simple Uzbek forms such as "Ertaga soat 8 ga eslatma qo'y". Check notification permission and device alarm/battery settings.

## Build

The GitHub Actions workflow runs:
- `gradle testDebugUnitTest`
- `gradle assembleDebug`

The debug APK is uploaded as the `YUNA-AI-debug-apk` workflow artifact.

## API setup

Configure an HTTPS endpoint compatible with OpenAI Chat Completions, a supported model ID, and your API key inside the app. Never commit API keys to the repository.
