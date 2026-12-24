# Story Forge v0.2.0 (versionCode 2)

Story Forge is an offline-first Android novel-writing app. This debug APK (version 0.2.0, versionCode 2) was built from `main` only after the JVM unit tests and the API 36 emulator journey passed.

## Install

- Download the release asset **`story-forge-0.2.0-debug.apk`**.
- Requirements: Android 8.0 or newer (minSdk 26). Built for Android 16 / API 36.
- Debug build, signed with the project's committed debug key. It installs over earlier Story Forge debug builds (0.1.0, versionCode 1) and keeps your stories on the phone.
- You can also update from the app: Settings → App updates → Check for updates.

## What is new in 0.2.0

### In-app updates (same behaviour as Willow)

- Story Forge checks its own GitHub Releases for a newer version and compares the build number (versionCode) with the installed one. The version and build are shown on the App updates screen in Settings.
- One quiet check runs at app start at most once a day. If a newer version exists, Home shows an "Update available" card.
- The update screen shows the new version, its build number, and what changed, then downloads `story-forge-<version>-debug.apk`.
- Before the Android installer opens, the downloaded APK is checked for the Story Forge package name, a version that is not lower, and the same signing key. Android asks for permission the first time.
- Each version gets one release tagged `v<version>` with one asset named `story-forge-<version>-debug.apk`. An existing tag is never overwritten. An `android-latest` release always points at the newest APK.
- Every build uses the same committed debug key, so a new APK installs over the old one.
- The INTERNET permission is used only for the update check and download, and for the model provider calls the app already makes. Nothing else uses the network.

### Story-craft tools

- **Beat sheets**: pick a structure template for a story (Three-Act, Four-Part, Seven-Point, Save the Cat, Hero's Journey, Romance Beat Sheet, Mystery / Thriller, Slice of Life, or Freeform). The chosen beat sheet is stored with the story. Every beat has a plain-English purpose. You can rename, reorder, skip, add, or remove beats and map beats to chapters.
- A chapter shows which beat it covers. If a chapter's purpose is blank and a beat with a purpose is mapped to it, the beat's purpose is used in the chapter-purpose check, in the chapter editor, and in the AI prompt. Skipped beats never unlock generation.
- **Continuity check** screen (Story → Overview → Run continuity check): lists open continuity notes from the story bible and possible open threads quoted from the rolling summary; flags chapters whose purpose is not tied to any arc goal, sub-arc, or beat; flags promise sentences in chapter text that no later chapter seems to pay off. It says "Nothing found" plainly when a check finds nothing.
- All continuity checks use only the user's own text. No AI, no network, no invented facts. Word checks can miss a payoff written with different words; the screen says so.

## Database upgrade from 0.1.0

The app adds one new table (`story_beats`) with a Room migration 1 → 2. Existing stories, chapters, drafts, versions, and story bible data are kept. Stories created in 0.1.0 start with no beats; pick a beat sheet from the Beat sheet screen.

## What this release did not test

- No live AI provider was called: CI uses a local MockWebServer and a fake key only. Anthropic and Gemini formats are covered by JVM unit tests only.
- The update check and download are tested on the API 36 emulator against a local MockWebServer that serves the release JSON and the app's own debug APK. The real GitHub update check, the real Android package installer completing an update, and the "install unknown apps" settings grant were not completed end to end in CI.
- No physical phone was used. The SM-S918B on Android 17 was not available to CI.
- The 0.1.0 → 0.2.0 database migration was not run on a real 0.1.0 install.
- A release (non-debug) build was not built or tested; this is a debug APK.
