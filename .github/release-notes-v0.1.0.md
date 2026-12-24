# Story Forge v0.1.0 (P1)

Story Forge is an offline-first Android novel-writing app. This is the first debug APK (version 0.1.0, versionCode 1), built from `main` only after the JVM unit tests and the API 36 emulator journey passed.

## Install

- Download **`story-forge-0.1.0-debug-apk`**: `story-forge-0.1.0-debug.apk`.
- Requirements: Android 8.0 or newer (minSdk 26). Built for Android 16 / API 36.
- Debug build, signed with the project's committed debug key. Allow installing from your browser or file manager when Android asks.

## What you can do

- Add your own API key for an OpenAI-compatible endpoint, Anthropic, or Gemini in Settings. Keys are encrypted with the Android Keystore and are sent only to the provider you select.
- Test the connection, see which provider and model are active, and set a token budget.
- Start from a four-step optional premise wizard, or start blank. The wizard can suggest arc goals and chapter targets with AI.
- Manage your story bible (characters, places), arc goals, sub-arcs, chapter targets, a rolling summary, and a continuity list.
- Generate a chapter, stop mid-stream to keep the partial draft as version 1, continue, steer, rewrite a selection, regenerate, or edit by hand.
- Every saved or generated draft is an immutable version. Restore an older version by adding a new version; older versions stay in the list.
- Export the story as Markdown.

## Plain warnings

- No AI provider is configured on a fresh install. The app says so on screen and disables AI actions until you add and activate a provider.
- A chapter with a blank purpose cannot be generated. The app shows a warning and requires a purpose first.
- Local HTTP providers (for example Ollama or LM Studio on your network or phone) need the "Allow local HTTP" switch in Settings. Non-local HTTP endpoints are refused.
- AI output can be wrong or incomplete. It is saved only when a version is saved; check the result before relying on it.
- P1 has no cloud sync, no accounts, and no Firebase. Stories stay in the app's database on the phone until you export them.

## What this release did not test

- No live provider API was called: CI uses a local MockWebServer and a fake key only.
- The OpenAI-compatible path is covered end to end on an API 36 emulator. Anthropic and Gemini request/response formats are covered by JVM unit tests only, not by live calls.
- No physical phone was used. The SM-S918B on Android 17 was not available to CI.
- A release (non-debug) build was not built or tested; this is a debug APK.
