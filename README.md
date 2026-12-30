# YUNA AI

YUNA AI is an Android voice assistant built with Kotlin and Jetpack Compose.

## Current status

Initial project scaffold is being added. The app is designed around an OpenAI-compatible API endpoint, secure local credential storage, Uzbek/Russian/English speech input and output, and Android-supported app actions.

## Android limitations

Wake-word listening uses a user-started microphone foreground service. Android requires microphone permission and a visible foreground-service notification. Android 14+ restricts starting microphone services from the background, and Android 15+ does not allow launching microphone foreground services from `BOOT_COMPLETED`. Force-stop and device battery policies can stop listening. YUNA cannot silently control every phone feature; actions remain limited to Android APIs and granted permissions.

## Build

GitHub Actions will build a debug APK when the Android project scaffold is complete.
