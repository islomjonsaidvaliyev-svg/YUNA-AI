# YUNA AI

YUNA AI is a Kotlin + Jetpack Compose Android voice-assistant starter project.

## Included in this version

- Dark, mobile-first chat interface.
- First-run setup for an OpenAI-compatible HTTPS endpoint, API key, and model.
- API key stored with AndroidX EncryptedSharedPreferences.
- Text chat using the OpenAI-compatible Chat Completions format.
- Android speech-to-text input and TextToSpeech output (available voices depend on the device).
- User-controlled `Hey YUNA` listening service with a foreground notification.
- GitHub Actions workflow to build and upload a debug APK.

## Setup

1. Install the APK from the GitHub Actions artifact.
2. Open YUNA and grant microphone permission; allow notifications so the listening status is visible.
3. Enter an HTTPS Chat Completions endpoint, API key, and model name.
4. Save the settings and start chatting.
5. Turn on **Hey YUNA tinglash** while YUNA is open to start the foreground listening service.

The endpoint must support the OpenAI-compatible `POST /v1/chat/completions` request format.

## Android voice limitations

Wake-word listening is best-effort, not a hardware-level always-on hotword engine. It uses Android's SpeechRecognizer and may require network services, battery, and an available recognition language. Android requires the user to start the microphone foreground service while the app is visible and to grant microphone permission. A persistent notification is shown while listening. Android 14+ restricts microphone foreground services started from the background, and Android 15+ does not allow launching them from `BOOT_COMPLETED`. Force-stop, battery management, manufacturer software, or speech-recognition availability can stop or interrupt listening.

YUNA does not have unrestricted phone control. It can only perform actions implemented through public Android APIs and permissions explicitly granted by the user.

## Build

Pushes to `main` run **Android APK** in GitHub Actions. The workflow uploads `YUNA-AI-debug` as a downloadable artifact. The APK is considered ready only after the workflow completes successfully.
