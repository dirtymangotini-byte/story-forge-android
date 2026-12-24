# Story Forge

Story Forge is an offline-first Android novel-writing app. Stories live in a Room database on the phone. AI features are bring-your-own-key (BYOK) and support OpenAI-compatible endpoints, Anthropic, and Gemini.

Current version: **0.3.0** (versionCode **3**), minSdk 26, compileSdk/targetSdk 36.

## Download and updates

The debug APK for the latest release is attached to the GitHub Releases page as `story-forge-0.3.0-debug.apk`. It is signed with the committed debug key in `app/story-forge-debug.keystore`, so later debug builds install over it and keep your stories on the phone.

In the app, open **Settings → App updates** to see the installed version and build, check for updates, read what changed, download the APK, and open Android's installer.

- One release per version, tagged `v<version>` (for example `v0.3.0`), with one APK asset named `story-forge-<version>-debug.apk`. An existing tag is never overwritten.
- The `android-latest` release always holds the newest APK so an old install can catch up. The updater prefers the newest versioned release and uses `android-latest` only as a fallback.
- Each release body starts with the marker line `Version <version> · build <versionCode>` (for example `Version 0.3.0 · build 3`). The updater reads the version and build from it. The release notes file for this version starts with that line.
- The updater compares the build number (Android versionCode) with the installed one. A newer version name, or the same version name with a higher build number, is offered as an update.
- One quiet check runs at app start at most once a day. Errors on the automatic check stay quiet. A manual check shows "You are up to date." or the new version and its release notes.
- Before opening the installer, Story Forge checks the downloaded APK for the Story Forge package name, a version code that is not lower than the installed app, and the same signing certificate. If they differ, it does not open the installer and explains that the old app must be uninstalled once (which deletes local stories, so export first).
- Android asks for permission the first time Story Forge opens the installer. Story Forge never installs anything unless you tap **Install update**.

### What the INTERNET permission is used for

Story Forge uses the internet only for two things:

1. Checking its own GitHub Releases (`dirtymangotini-byte/story-forge-android`) for an app update and downloading one when you ask.
2. Sending your story context to the AI provider you choose in Settings when you tap an AI action (Generate, Continue, Regenerate, Rewrite selection, Finish chapter with AI, or an AI suggestion button).

Nothing else uses the network. There is no account, no cloud of ours, and no analytics. Stories, chapter versions, and the story bible stay in the app database on the phone until you export them. API keys are encrypted with the Android Keystore and are sent only to the provider you select.

The `REQUEST_INSTALL_PACKAGES` permission is used only to open Android's package installer for a downloaded Story Forge update after you tap **Install update**.

## What's new and CHANGELOG.md

**Settings → About → What's new** lists every version, newest first, with the current build's version marked. It reads only text bundled with the app, so it works offline. The repository [CHANGELOG.md](CHANGELOG.md) is generated from the same list in `app/src/main/java/com/mangotini/storyforge/core/Changelog.kt`. A unit test fails when the two drift apart.

## What is new in 0.3.0

### Scene and sequel planner

Open **Story → Overview → Plan scene & sequel**.

- Plan a chapter or a named scene with the six-part template: **scene** goal, conflict, and setback, then **sequel** reaction, dilemma, and decision.
- Each plan belongs to a chapter. You can add, edit, or delete plans for any chapter.
- The plan for a chapter is sent in that chapter's AI prompt.

### Try-fail cycles

Open **Story → Overview → Track try-fail cycles**.

- Track each goal with its tries in order and an outcome for each try: Fail, Partial, or Win.
- The goal card shows how many fails sit before the win and how many tries have been made.
- The app flags a goal that is won too easily: won after fewer than two failed tries.
- Goals and tries are sent in the chapter AI prompt.

### Promise and payoff register

Open **Story → Overview → Open promise & payoff register**.

- Register a promise set up in a chapter, then tie it to the later chapter that pays it off. Leave the payoff untied if it is not planned yet.
- The continuity check lists registered promises that are not tied to a payoff chapter and says "Nothing found" plainly when every registered promise is tied.
- The existing chapter-text promise check stays alongside the register.
- Registered promises are sent in the chapter AI prompt.

### Continuity check

Open **Story → Overview → Run continuity check**. Everything on this screen comes from the user's own text only: no AI call, no network, no invented facts. The screen says "Nothing found" plainly when a check finds nothing.

1. **Open threads from your story bible**: lists the continuity notes you entered (Fact, Name, Object, Promise).
2. **Possible open threads in the rolling summary**: quotes summary sentences that end in a question mark, start with a question word, or contain open-thread words such as "still", "not yet", "unknown", "must", "promise", "secret", or "will". Sentences are quoted exactly as written.
3. **Chapter purposes not tied to an arc goal or beat**: flags a chapter when it has no purpose and no active mapped beat, or when its purpose shares no key word with the story's arc goals, sub-arcs, or mapped beats. Key words are compared after removing common words and applying simple word endings, so the check is a plain word comparison, not a judgement of quality.
4. **Promises not yet paid off**: lists registered promises with no payoff chapter tied, then looks for promise sentences in each chapter's latest draft (or latest saved version if there is no draft). A sentence counts as a possible promise when it contains commitment or future-tense words such as "promise", "swear", "vow", "will", "must", "have to", "need to", "one day", or "someday". A promise is paid off when a later chapter repeats at least half of its key words. Otherwise the chapter number, the quoted sentence, and the key words are listed.

The check uses word matching, so it can miss a payoff written with different words and can flag harmless sentences. The screen tells the reader to check each flag.

## What 0.2.0 added

### In-app updater (same behaviour as Willow)

- Checks GitHub Releases for a newer version, compares the build number (versionCode) with the installed app, shows the installed version and build, and offers the new version with what changed.
- Downloads the APK to the app cache, checks its package name, version code, and signing key, then opens Android's installer.
- One quiet check a day at app start. A manual **Check for updates** button is always available.
- Versioned releases tagged `v<version>` with `story-forge-<version>-debug.apk`, never overwriting a tag; `android-latest` keeps the newest APK.
- Same committed debug key for every build.

### Structure templates (beat sheets)

Open **Story → Overview → Open beat sheet**.

- Pick a beat sheet for each story. The chosen template and its beats are stored with the story in Room (`story_beats`). Stories created from the wizard start with the template that matches the chosen structure.
- Built-in templates: Three-Act, Four-Part (Four-Act), Seven-Point, Save the Cat, Hero's Journey, Romance Beat Sheet, Mystery / Thriller, Slice of Life, and Freeform.
- Every beat has a plain-English purpose. You can rename a beat, edit its purpose, move it up or down, skip or include it, add your own beats, remove beats, or change the whole template (with a confirmation before replacing).
- Map a beat to a chapter. The beat sheet screen shows which chapter each beat is mapped to; the Chapters tab and the chapter editor show which beats the current chapter covers.
- The chapter-purpose check uses beat purposes: if a chapter's own purpose is blank and an active (not skipped) beat with a purpose is mapped to it, generation unlocks using the beat's purpose. Skipped beats never unlock generation. The effective purpose is sent in the chapter prompt along with the mapped beat's title and purpose. A chapter with no purpose and no active mapped beat still blocks generation with a plain warning.
- Changing the structure in Edit story details loads that structure's template, with the same replacement rule.

## What P1 (0.1.0) does

- **Settings**: add a provider (OpenAI-compatible, Anthropic, or Gemini) with base URL, model, API key, token budget, and an "Allow local HTTP" switch for local models such as Ollama or LM Studio. Test the connection with one minimal request; activate a provider; remove a provider and its key.
- **New story wizard**: optional four-step premise wizard (title and premise, chapter targets, AI arc/target suggestions, review and create) plus a blank start.
- **Story workspace**: Overview, Bible (characters, places, continuity notes), Arcs (arc goals, sub-arcs), and Chapters.
- **Chapter editor**: generate, stream, Stop (keeps the partial draft), Continue, Steer, Regenerate, Rewrite selection (preview before apply), manual edit with autosave, and Finish chapter with an optional AI rolling-summary update.
- **Versions**: every saved, generated, stopped, regenerated, rewritten, edited, or restored draft is an immutable version. Restore adds a new version and keeps all older versions.
- **Markdown export**: preview the chapter Markdown in the chapter screen.

## Sources for the story-craft tools

The beat titles and plain-English purposes in `app/src/main/java/com/mangotini/storyforge/core/StructureTemplates.kt` are paraphrases written for Story Forge from this published story-craft practice:

- **Three-Act**: Syd Field, *Screenplay: The Foundations of Screenwriting* (1979; revised 2005) — three-act paradigm, Plot Point 1, midpoint, Plot Point 2.
- **Four-Part (Four-Act)**: Larry Brooks, *Story Engineering* (2011) — four parts: Setup, Response, Attack, Resolution, with the inciting incident, plot points, and midpoint.
- **Seven-Point**: Dan Wells, 7-Point Story Structure (his writing lectures and the *Writing Excuses* podcast) — Hook, Plot Turn 1, Pinch Point 1, Midpoint, Pinch Point 2, Plot Turn 2, Resolution.
- **Save the Cat**: Blake Snyder, *Save the Cat! The Last Book on Screenwriting You'll Ever Need* (2005) — the 15-beat Blake Snyder Beat Sheet.
- **Hero's Journey**: Christopher Vogler, *The Writer's Journey: Mythic Structure for Writers* (1992; 3rd ed. 2007), after Joseph Campbell, *The Hero with a Thousand Faces* (1949) — the 12 stages.
- **Romance Beat Sheet**: Gwen Hayes, *Romancing the Beat: Story Structure for Romance Novels* (2016) — Setup, Falling in Love, Retreating, Happily Ever After.
- **Mystery / Thriller**: Hallie Ephron, *Writing and Selling Your Mystery Novel* (2005; revised 2017) — crime, sleuth, investigation, twists, and reveal.
- **Slice of Life** and **Freeform**: open templates with plain prompts. No single published beat sheet is claimed for them.

The round-2 craft tools are written for Story Forge from this published practice:

- **Scene and sequel**: Dwight V. Swain, *Techniques of the Selling Writer* (1965) — scene goal, conflict, and setback (Swain uses "disaster"), then sequel reaction, dilemma, and decision. Also K.M. Weiland, *Structuring Your Novel* (2013), and her Helping Writers Become Authors series on scene structure.
- **Try-fail cycles**: Brandon Sanderson's 2025 story structure lecture (Lecture 3), *Writing Excuses* episodes on try-fail cycles, and K.M. Weiland's scene-structure advice — a character usually fails at least twice before winning a goal. Story Forge uses two failed tries as its plain warning threshold.
- **Promise and payoff**: Brandon Sanderson's 2025 plot lecture (Lecture 2) — promise, progress, payoff.

The continuity checks are simple, transparent word checks written for Story Forge. They do not follow a published algorithm and do not call an AI model.

## Plain warnings shown in the app

- No provider configured: AI actions are disabled and the screen says so.
- Blank chapter purpose with no mapped beat purpose: Generate is disabled and a warning explains why.
- Local HTTP is off by default; non-local `http://` endpoints are refused.
- Errors from providers or the network are shown in plain language; failed calls leave drafts and versions unchanged unless a partial stopped draft was requested.
- Update check errors are shown on a manual check; the daily start check stays quiet.
- A try-fail goal won after fewer than two failed tries gets a plain "Won too easily" warning.
- A payoff chapter must come after the chapter where the promise is set up.

## Build and test

Requirements: JDK 17 and an Android SDK with platform 36 and build-tools 36.0.0.

```bash
./gradlew testDebugUnitTest          # JVM unit tests
./gradlew assembleDebug              # app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest  # emulator/device journey test (API 26+)
```

JVM unit tests cover update parsing and version comparison, beat sheet templates and beat operations, the chapter-purpose check, the continuity audit, the scene and sequel template, try-fail cycle counts and warnings, the changelog source and CHANGELOG.md, the context builder, prompts, and AI client formats. The Room migrations are 1 → 2 (`story_beats`) and 2 → 3 (`scene_plans`, `try_fail_goals`, `try_fail_attempts`, `story_promises`).

The instrumented journey (`app/src/androidTest/.../StoryForgeJourneyTest.kt`) runs against local `MockWebServer` servers on the device with a fake key and no real network. It covers:

- provider setup and connection test;
- Settings showing the installed version and build, a manual update check against mock release JSON, release notes, and downloading the app's own debug APK served by the mock server (package check passes);
- the offline What's new screen listing 0.3.0 (marked current), 0.2.0, and 0.1.0;
- the wizard and story creation;
- the beat sheet screen: changing template to Seven-Point, renaming a beat, reordering it, skipping a beat, and mapping a beat to Chapter 2;
- the scene and sequel planner: adding a Chapter 1 plan with all six template parts;
- try-fail cycles: a goal with two fails then a win (no warning) and a goal won on the first try (flagged as won too easily);
- the promise and payoff register: adding an unpaid promise, seeing it in the continuity check, tying it to Chapter 2, and seeing the check report every registered promise tied;
- Chapters showing the mapped beat and Chapter 2 unlocking generation from the beat's purpose;
- blank-purpose blocking on Chapter 1, stream plus Stop, Regenerate with version 1 kept, manual edit and version save, export preview, restore with a new version;
- the continuity check screen: an open story bible note, "Nothing found" for an empty rolling summary, Chapter 1 flagged as not tied to an arc goal or beat, the promise "I will find the silver key." flagged as unpaid (with Chapter 2 tied by its mapped beat), and the registered promise warning before its payoff is tied;
- the chapter 1 generation prompt sent to the mock provider containing the scene and sequel plan, try-fail cycles, and the promise register.

## CI and release

`.github/workflows/android.yml` runs on pushes to `main`, pull requests, and manual dispatch:

1. `build`: checks that `app/build.gradle.kts` says `versionName = "0.3.0"` and `versionCode = 3`, runs JVM unit tests, builds the debug APK, verifies the APK signature and metadata with `apksigner` and `aapt2`, stages `story-forge-0.3.0-debug.apk`, and uploads it as an artifact.
2. `emulator`: API 36 `google_apis` x86_64 emulator (`pixel_6` profile) runs the instrumented journey.
3. `publish` (main only, after both jobs pass): creates tag `v0.3.0` and a GitHub Release with `story-forge-0.3.0-debug.apk` and `.github/release-notes-v0.3.0.md`, only if tag `v0.3.0` does not already exist. An existing tag is never overwritten. It then creates or updates the `android-latest` release with the newest APK (removing older APK assets from that release).

## Not tested in CI

- No live provider endpoint or real API key. Anthropic and Gemini are covered by JVM unit tests only, not end-to-end on the emulator.
- The update check and APK download are tested on the API 36 emulator against a local MockWebServer (release JSON plus the app's own debug APK). The real GitHub endpoint, the Android installer completing an update, and granting "install unknown apps" were not completed end to end in CI.
- No physical device was used; the SM-S918B on Android 17 is the intended reference phone for manual checking.
- The 0.2.0 → 0.3.0 database migration was not run on a real 0.2.0 install.
- Only the debug build type is produced.
