# Story Forge

Story Forge is an offline-first Android novel-writing app. Stories live in a Room database on the phone. AI features are bring-your-own-key (BYOK) and support OpenAI-compatible endpoints, Anthropic, and Gemini.

Current version: **0.1.0** (versionCode **1**), minSdk 26, compileSdk/targetSdk 36.

## Download

The debug APK for the latest release is attached to the GitHub Releases page as `story-forge-0.1.0-debug.apk`. It is signed with the committed debug key in `app/story-forge-debug.keystore`, so later debug builds install over it.

## What P1 does

- **Settings**: add a provider (OpenAI-compatible, Anthropic, or Gemini) with base URL, model, API key, token budget, and an "Allow local HTTP" switch for local models such as Ollama or LM Studio. Test the connection with one minimal request; activate a provider; remove a provider and its key. Keys are encrypted with the Android Keystore and are sent only to the selected provider.
- **New story wizard**: optional four-step premise wizard (title and premise, chapter targets, AI arc/target suggestions, review and create) plus a blank start.
- **Story workspace**: Overview, Bible (characters and places), Arcs (arc goals, sub-arcs, chapter targets), and Chapters.
- **Chapter editor**: generate, stream, Stop (keeps the partial draft), Continue, Steer, Regenerate, Rewrite selection (preview before apply), manual edit with autosave, and Finish chapter with an optional AI rolling-summary update.
- **Versions**: every saved, generated, stopped, regenerated, rewritten, edited, or restored draft is an immutable version. Restore adds a new version and keeps all older versions.
- **Context and continuity**: editable rolling summary, continuity list, and a context builder that trims optional material to fit the token budget while keeping the task, chapter purpose/targets, and instructions.
- **Markdown export**: export the whole story as Markdown from the story screen, or preview the chapter Markdown in the chapter screen.

## Plain warnings shown in the app

- No provider configured: AI actions are disabled and the screen says so.
- Blank chapter purpose: Generate is disabled and a warning explains why.
- Local HTTP is off by default; non-local `http://` endpoints are refused.
- Errors from providers or the network are shown in plain language; failed calls leave drafts and versions unchanged unless a partial stopped draft was requested.

## Build and test

Requirements: JDK 17 and an Android SDK with platform 36 and build-tools 36.0.0.

```bash
./gradlew testDebugUnitTest          # JVM unit tests
./gradlew assembleDebug              # app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest  # emulator/device journey test (API 26+)
```

The instrumented journey (`app/src/androidTest/.../StoryForgeJourneyTest.kt`) runs against a local `MockWebServer` with a fake key. It covers provider setup and connection test, the wizard, blank-purpose blocking, stream plus Stop, Regenerate with version 1 kept, manual version save, export preview, and restore with a new version. CI uses no real keys.

## CI and release

`.github/workflows/android.yml` runs on pushes to `main`, pull requests, and manual dispatch:

1. `build`: JVM unit tests, debug APK build, APK signature/metadata check, artifact upload.
2. `emulator`: API 36 `google_apis` x86_64 emulator (`pixel_6` profile) runs the instrumented journey.
3. `publish` (main only, after both jobs pass): creates tag `v0.1.0` and a GitHub Release with `story-forge-0.1.0-debug.apk`, only if tag `v0.1.0` does not already exist. An existing tag is never overwritten.

## Not tested in CI

- No live provider endpoint or real API key.
- Anthropic and Gemini are covered by JVM unit tests only, not end-to-end on the emulator.
- No physical device was used; the SM-S918B on Android 17 is the intended reference phone for manual checking.
- Only the debug build type is produced by P1.
