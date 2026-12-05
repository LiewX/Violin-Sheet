# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Cross-platform violin sheet music app. V1.0 ships on **Samsung Galaxy Tab S9+ (Android 13+)** with the S Pen; iPad with Apple Pencil follows after V1.0. The pen is the main input.

- **What to build:** [`docs/SPECS.md`](docs/SPECS.md). V1.0 is Feature 1 (annotation editing); Features 2–4 (sheet fixing, automatic page flipping, metronome) are Post-V1.0; Nice-to-have items come after a stable deployment.
- **Vocabulary:** [`GLOSSARY.md`](GLOSSARY.md). Use its terms (Sheet, Page, Printed marking, Ink, Symbol, Cover, Text box, Link, Ink mode, Edit mode, Text mode, Target, Layer) in code, issues and docs.
- **Decisions:** [`docs/adr/`](docs/adr/).
- **Status:** [`PROGRESS.md`](PROGRESS.md).

## Working Style

- **The main session** (the orchestrator) loads the `orchestrate` skill at session start, before any issue work, grilling or cleanup. It holds the working style, the issue loop and progress tracking. The cleanup with its token review is the `cleanup` skill, run automatically after each issue (or after a set of related small issues run together) and whenever the user asks (`orchestrate` → Cleanup).
- **Subagents** follow their agent file (`.claude/agents/implementer.md`, `reviewer.md`) and the plan.
- **For everyone:** don't implement Post-V1.0 or Nice-to-have features, even if asked in passing; don't commit unless you are the orchestrator.
- **No searches across the home folder:** never search recursively (`grep -r`, `rg`, `find`, `ls -R`, the Grep or Glob tools) in the home folder (`~`, `$HOME`) or any folder above the repo: the home folder holds OneDrive folders, and reading their cloud-only files makes OneDrive download them. Searching is fine in the repo, `~/.gradle/caches`, `~/.claude`, `$ANDROID_HOME` and folders you name exactly (e.g. sources extracted into the scratchpad), never one inside a OneDrive folder; opening a file at an exact path anywhere (the JDK and SDK under `~/scoop`, the scratchpad) stays allowed. If what you need isn't found there, don't widen the search: a subagent says so in its report or reply, and the orchestrator asks the user for the path.

## Tech Stack

| Area | Choice | Why |
|---|---|---|
| Language / UI | Kotlin Multiplatform + Compose Multiplatform | One codebase for Android and iPad; native ink per platform. See [ADR 0002](docs/adr/0002-kotlin-multiplatform-with-native-ink.md). |
| Stylus input | Android: Android Ink API (Jetpack). iOS (after V1.0): PencilKit or Metal canvas | Native low-latency inking (~4ms on Samsung) and palm rejection. Do not build from scratch. Strokes are stored in a shared format, not Ink API types. |
| Sheet rendering | PDF pages as images, Annotations as overlay layers | Sheets are scans; vector notation would need unreliable OMR. See [ADR 0001](docs/adr/0001-pdf-pages-with-overlay-annotations.md). |
| Storage | Room (KMP) in `:core:data` | Typed queries, migrations and `Flow` on Android and iOS. See [ADR 0003](docs/adr/0003-room-for-local-storage.md). |
| Symbols | Palette placement, no handwriting recognition in V1.0 | On-device notation recognition is a research effort of its own; a palette gives the printed look right away. |

## Build & run

**Toolchain (Windows):** JDK 17 and the Android SDK, both installed with scoop (`java/temurin17-jdk`, `main/android-clt`, SDK platform 36). At session start, check `java -version` and `"$ANDROID_HOME/platform-tools/adb.exe" version`. If `java` is missing in Git Bash, run `export JAVA_HOME=~/scoop/apps/temurin17-jdk/current`. A fresh clone needs `ANDROID_HOME` set, or a `local.properties` with `sdk.dir`.

| Purpose | Command | Time |
|---|---|---|
| Check after each edit | `./gradlew :core:data:testDebugUnitTest :androidApp:assembleDebug` | ~15 s warm |
| Before committing | `./gradlew build` (all tests, lint, release variants) | ~5–7 min |
| Install on the tablet | `./gradlew :androidApp:installDebug` | ~15 s |
| Release APK (R8, signed with the rotated release key) | `bash scripts/sign-release.sh` | ~2 min |

- **Release key:** created once by the user with `bash scripts/make-release-key.sh <folder outside the repo>` (ADR 0004).
- **Dev copy:** `installDebug` installs the dev copy `com.violinsheet.debug` ("Violin Sheet (dev)"), which tablet checks use; it sits beside the user's copy `com.violinsheet`.
- **Edits and new files:** new files with the Write tool, small changes with the Edit tool. An edit script, only for a mechanical change across many files, is written with the Write tool into the scratchpad (never the repo, so the tree stays clean), then run with `python -I <file>`; it must pass `newline="\n"` to `write_text`/`open` (Windows Python otherwise writes CRLF; Git Bash can't source a CRLF `device.sh`). A project hook (`.claude/hooks/block_inline_edits.py`) blocks inline edits for every agent: `python -c` that writes, Python heredocs, heredocs into files and `sed -i`. These silently miss (no match, CRLF), repeat when run twice, and mangle `\` and `$` through several quoting layers. The Edit tool fails loudly on a missing or ambiguous match instead. Read-only heredocs (commit messages, `gh` bodies) stay allowed. Long multi-line heredocs passed to the Bash tool fail to parse (`unexpected EOF while looking for matching '`), and then nothing runs.
- **Read build output** with `--console=plain 2>&1 | grep -vE "^> Task|^\[=|^$"`. It drops the task lines but keeps every warning and error. Don't pipe Gradle into `head`, which cuts off the error. If a build fails with "The process cannot access the file because it is being used by another process" (a daemon holds a jar), run `./gradlew --stop` and rebuild. After moving or deleting a `composeResources` file, run `./gradlew :<module>:clean`: an incremental build keeps the old copy in the APK.
- **Tests:** `advanceUntilIdle()` skips coroutines in `backgroundScope`; when a writer runs there, use `advanceTimeBy` + `runCurrent` (the `settle()` helper in `AnnotationViewModelTest`).
- **Hook tests:** write the event JSON with the Write tool into the scratchpad and redirect it to the hook's stdin; a `printf` JSON in Git Bash comes out malformed.
- **Tablet checks:** load the `device-check` skill (helpers in `scripts/device.sh`, pen strokes, screenshots, traps). `adb` lives at `$ANDROID_HOME/platform-tools/adb.exe`.
- **The tablet holds the user's own data** (Sheets, Ink). Never run `connectedAndroidTest` (it uninstalls the app). Never `pm clear` or uninstall the dev copy: subagents never, the orchestrator only after asking the user. Never change a database version that has already been installed on the tablet, even before it is committed: add the next version with a migration instead.
- **The user's copy** `com.violinsheet` is never cleared or uninstalled, and only the orchestrator installs over it: the signed release from `scripts/sign-release.sh`, with the user present and after asking. Subagents and tablet checks use the dev copy `com.violinsheet.debug` only.
- **Versions** live only in `gradle/libs.versions.toml`. Its header lists which versions must move together.

## Architecture

- **Modules:** listed in `settings.gradle.kts`. Platform code (ink canvas, PDF rendering, file picker, pen hardware mapping) goes in `androidMain`/`iosMain`; everything else in `commonMain`.
- **State:** MVVM with Kotlin `StateFlow`. A derived flag (an enabled state) is derived in the Composable, as `hasEditSelection` is in `AnnotationBar`, not with `stateIn` in the ViewModel, which lags under the tests' dispatcher.
- **Settings:** each feature module declares its own Settings; the settings page is generated from those declarations. Never hard-code a feature's Setting in the page.
- **Undo/redo:** command-pattern undo stack from day one, covering Ink (including lasso actions), Symbols, Covers and Text boxes. Annotation editing without solid undo is unusable, and adding it later is costly.
- **Layers:** Ink, Edit mode content (Covers under Symbols) and Text boxes live on three separate layers, each with its own visibility toggle.
- **Coordinates:** Annotations and stroke sizes are stored in Page coordinates, never screen pixels, so they stay put across zoom, rotation and layout.
- **Comments:** the user doesn't read code comments, so new and changed source code (Kotlin, shell and Python alike) gets none: no KDoc, no docstring, no comment saying what code does. The one exception is a one-line *why* where the code would otherwise look wrong and be undone (e.g. why a derived state can't use `stateIn`). Existing comments stay; remove one only when you rewrite the code it describes or it goes stale. Plans, reports, reviews, commit messages and docs are not code and are unaffected.

## Directory layout

- `androidApp/` is the Android shell (Application, MainActivity, manifest, wiring) and holds no feature logic.
- `iosApp/` will be the Xcode project (after V1.0).
- `feature/settings/` controls (colour picker, step slider) are shared with the toolbars.
- `handoffs/` holds the orchestrator ↔ implementer plan and report files; it is git-ignored, and an issue's files in it are deleted after its push (the resume file and the next issue's design stay).
- Inside a module: `src/{commonMain,androidMain,iosMain,commonTest}/kotlin/com/violinsheet/<module>/`, where the package matches the Gradle path (`:core:data` → `com.violinsheet.core.data`).
- One main class per file, named after it. A platform file that is the counterpart of a common file of the same name takes a `.android.kt`/`.ios.kt` suffix (`AppDatabase.android.kt` builds the `AppDatabase` from `AppDatabase.kt`).
- Keep packages flat until a module has around ten files, then split by feature area (`viewer/home`, `viewer/page`), not by layer.
- A new shared module needs an entry in `settings.gradle.kts` and the `violinsheet.kmp-library` plugin.

## UI/UX

UI/UX rules live in [`feature/annotation/CLAUDE.md`](feature/annotation/CLAUDE.md) (toolbar, input split, Symbol placement) and [`feature/viewer/CLAUDE.md`](feature/viewer/CLAUDE.md) (input split, page transitions, surround). Read both before planning, writing or reviewing UI or input work, in any module. The input split is in both files on purpose; change both together.

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

Rules:
- When graphify-out/graph.json exists, run `graphify query "<question>" --budget 1500` in Bash before your first grep, search or source-file read for a codebase question. Read raw files only for lines the graph or an earlier read already located. Use `graphify path "<A>" "<B>"` for relationships and `graphify explain "<concept>"` for focused concepts. These return a scoped subgraph, usually much smaller than GRAPH_REPORT.md or raw grep output.
- Run these as commands, not through the `/graphify` skill, whose instructions cost about 6k tokens (workflow idea 269); load the skill only for a build or `--update`, or when the `graphify` command is missing or errors.
- Search order: graphify always comes first. After it, use Grep.
- graphify only partly reads some Kotlin files (its parser hits syntax errors in them): if its answer lacks a symbol you expected in a file, Grep that file (workflow idea 185).
- If graphify-out/wiki/index.md exists, use it for broad navigation instead of raw source browsing.
- Read graphify-out/GRAPH_REPORT.md only for broad architecture review or when query/path/explain do not surface enough context.
- Only the orchestrator updates the graph, after each commit that changes code (`orchestrate` skill).

## Agent skills

- **Issue tracker:** GitHub Issues via `gh` (`docs/agents/issue-tracker.md`). **Triage labels**, including the `model:opus`/`model:sonnet` label each issue carries: `docs/agents/triage-labels.md`. **Domain docs:** `docs/agents/domain.md`. **Size estimates** (orchestrator only): `docs/agents/size-estimates.md`.
- **Orchestration:** the `orchestrate` and `cleanup` skills (main session); agent types in `.claude/agents/`; tablet checks in the `device-check` skill.
