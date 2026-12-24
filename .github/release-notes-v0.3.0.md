Version 0.3.0 · build 3

# Story Forge v0.3.0 (versionCode 3)

Story Forge is an offline-first Android novel-writing app. This debug APK (version 0.3.0, versionCode 3) was built from `main` only after the JVM unit tests and the API 36 emulator journey passed.

## Install

- Download the release asset **`story-forge-0.3.0-debug.apk`**.
- Requirements: Android 8.0 or newer (minSdk 26). Built for Android 16 / API 36.
- Debug build, signed with the project's committed debug key. It installs over earlier Story Forge debug builds (0.1.0 and 0.2.0) and keeps your stories on the phone.
- You can also update from the app: Settings → App updates → Check for updates.

## What is new in 0.3.0

### What's new screen and CHANGELOG.md

- Settings now has a **What's new** screen. It lists every version, newest first, with the current build's version marked.
- The screen reads only text bundled with the app, so it works offline.
- The repository root has `CHANGELOG.md`. Both the screen and the file come from one bundled source, and a unit test fails if they drift apart.
- Release notes keep the marker line the updater reads: `Version 0.3.0 · build 3`.

### Scene and sequel planner

- Plan a chapter or a named scene with the six-part scene and sequel template: scene goal, conflict, and setback, then sequel reaction, dilemma, and decision.
- Every plan belongs to a chapter. You can add, edit, or delete plans for any chapter.
- The plan for a chapter is sent in that chapter's AI prompt.

### Try-fail cycles

- Track each goal with its tries in order and an outcome for each try: Fail, Partial, or Win.
- The goal card shows how many fails sit before the win and how many tries have been made.
- The app flags a goal that is won too easily: won after fewer than two failed tries.
- Goals and tries are sent in the chapter AI prompt.

### Promise and payoff register

- Register a promise set up in a chapter, then tie it to the later chapter that pays it off. Leave the payoff untied if it is not planned yet.
- The continuity check lists registered promises that are not tied to a payoff chapter and says "Nothing found" plainly when every registered promise is tied.
- The existing chapter-text promise check stays alongside the register.
- Registered promises are sent in the chapter AI prompt.

### Continuity check

- Existing checks are unchanged: story bible notes, open threads in the rolling summary, untied chapter purposes, and promise sentences in chapter text.
- The check still uses only your own text: no AI, no network, no invented facts.
- Empty sections still say "Nothing found" plainly.

## Database upgrade from 0.2.0

The app adds four new tables (`scene_plans`, `try_fail_goals`, `try_fail_attempts`, and `story_promises`) with a Room migration 2 → 3. Existing stories, chapters, drafts, versions, beats, and story bible data are kept. Existing stories start with no scene plans, try-fail goals, or registered promises.

## What this release did not test

- No live AI provider was called: CI uses a local MockWebServer and a fake key only. Anthropic and Gemini formats are covered by JVM unit tests only.
- The update check and download are tested on the API 36 emulator against a local MockWebServer that serves the release JSON and the app's own debug APK. The real GitHub update check, the real Android package installer completing an update, and the "install unknown apps" settings grant were not completed end to end in CI.
- No physical phone was used. The SM-S918B on Android 17 was not available to CI.
- The 0.2.0 → 0.3.0 database migration was not run on a real 0.2.0 install.
- A release (non-debug) build was not built or tested; this is a debug APK.
