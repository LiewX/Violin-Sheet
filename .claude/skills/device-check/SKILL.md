---
name: device-check
description: How to check the app on the Galaxy Tab S9+ over adb from Git Bash. Helpers in scripts/device.sh (lock, begin_check, install, launch, tap, open_test_sheet, db, check_db, sheet_id, guard_start/guard_end, stroke, pixels, shot, shot_still, enabled_of, device_test, delete_strokes, delete_covers, delete_text_boxes, clear_staff_spaces, diffbox), running one script at a time in the background, one script per tablet step, screenshots without reading them, and the traps found so far. Load when a plan has tablet steps.
---

# Device checks

The tablet holds the user's own data (Sheets, Ink). The test Sheets are "Test Etude" (1 Page), "Test Spread" (4 blank staff Pages; a landscape spread shows Pages 1–2 with no gap between them), "Test Music" (a short public-domain part with real printed staves, for size checks and staff detection), and "Test Paper" (a scan on off-white paper, for Cover colour sampling checks, where Test Music's pure white paper can't tell a sampled colour from the fallback): draw and place only there, always restore them (0 strokes, their starting Symbols, 0 Covers), and leave them otherwise as found. Every other Sheet is the user's (today "Scales", which may only be viewed, and "Adagio v2", the user's manual-test Sheet, never opened); new ones the user imports are the user's too. The dev copy holds the four test Sheets and a copy of "Scales" as its view-only stand-in user Sheet, because the guard refuses a database with no user Sheet ("no user Sheets to guard"); a fresh dev copy needs "Scales" imported from the tablet's Download folder before the first check, by the orchestrator with the user's OK; a script that hits "no user Sheets to guard" stops and its agent reports it (workflow idea 352). No helper call names a user Sheet, not even one read from the database to prove a refusal: a refusal is proved with a name that matches no Sheet and the device test's own check against its test-Sheet list (auto mode denies such a script, workflow idea 297). Name Sheets by name, never by number, in scripts, plans, reports and to the user: a script resolves each test Sheet with `sheet_id "<name>"` at its start and stops if one is missing or doubled (a re-imported Sheet gets a new id). The rules in `CLAUDE.md` → Build & run apply (never `connectedAndroidTest`; no `pm clear` or uninstall; never change an installed database version).

Checks run against the dev copy `com.violinsheet.debug`; the user's copy `com.violinsheet` is never launched, read, installed over or cleared by a check.

## Helpers

`source scripts/device.sh` takes the tablet lock `handoffs/.device-lock` (a `mkdir`; it stops with "another script runs, or one was killed: stop and report" when the lock is already there) and removes it when the shell exits, so every shell that sources it, the orchestrator's included, runs alone (a child `bash` or a re-source inherits the lock through `DEVICE_LOCK_OWNER`). The lock, the single `EXIT` trap and `begin_check` live in `scripts/device-run.sh`, which device.sh sources first: scripts set no `EXIT` trap of their own and add exit work with `on_exit '<command>'` (run in reverse order; `$DEVICE_EXIT_CODE` holds the exit code). It gives (the Sheet helpers `ids_same`, `sheet_id`, `guard_*`, `delete_strokes`, `delete_covers`, `clear_staff_spaces` and the test-Sheet name list live in `scripts/device-sheets.sh`, which device.sh sources):

| Helper | Does |
|---|---|
| `install_app`, `launch` | Install the debug build; dim, force-stop and start the app. `install_app`, `device_test` and `restore_settings` skip an APK whose hash and the tablet's `lastUpdateTime` match `handoffs/.install-stamp` (prints `install: app skipped (unchanged)` or `installed`); a failed install leaves no stamp; `rm handoffs/.install-stamp` forces an install |
| `seed_text_box "<test Sheet>" x y text [page]`, `delete_symbols "<test Sheet>" [ids]` | Insert one Text box at Page coordinates (spaces in text become `_`; prints its id; `track_new_text_boxes` cleans it up); delete a test Sheet's Symbols like `delete_covers`. Both refuse non-test Sheets |
| `dim`, `undim` | Screen on at minimum brightness, saving the user's screen settings once; put them back, then turn the screen off (also when nothing was saved) |
| `slot_swipe <left\|right>` | One 100 ms finger swipe across the current tool's slot (the lowest `HorizontalScrollView` with `scrollable="true"`), from its centre, 40% of its width; `left` moves the content left. Returns 1 with no slot node, 2 for another argument |
| `pick_symbol_group <name>` | `Fingering Articulation Bowing Dynamic Slur Hairpin` only (2 and no tap otherwise): opens `Choose Symbol group`, taps `<name> group`, waits for the panel to close (the slot shows the group only as an icon). 1 on any miss |
| `wait_for_desc <content-desc regex> [timeout s]` | Polls fresh dumps (default 5 s) until a node matches; 0 at once, 1 with a stderr message at the timeout. New scripts use it instead of fixed sleeps. `wait_gone_desc <regex>` is the same until no node matches (5 s, 1 at the timeout) |
| `begin_check` | First line of every check script after `source`: wakes the screen (`KEYCODE_WAKEUP`, `wm dismiss-keyguard`, polls `isKeyguardShowing=false` for ~3 s; still showing: fails and exits 1), runs `guard_start`, saves the rotation and density, and registers exit work (`on_exit`) that runs `guard_end` (a fail makes the exit code 1 if it was 0), puts them back, hides the testing label and appends `<script>  <s>s  exit <code>  <date time>` to `times.txt` next to the script. Stops the script if the guard can't start |
| `tap_text <label regex> [sleep]` | Tap the first matching node; **stops the script** (exit 1, `EXIT` trap runs) when nothing matches |
| `try_tap_text <label regex> [sleep]` | The same, but returns 1 instead of stopping, for a tap that may miss on purpose |
| `open_test_sheet "<test Sheet>"` | From the Sheet list, open that test Sheet and prove it is the one on screen (the Sheet screen's `Sheet <name>` content-desc, plus a `Page n of m` node); stops the script otherwise. Refuses any name that isn't a test Sheet |
| `expect_empty "<test Sheet>"` | Stops the script unless that test Sheet has no rows in any table with a `sheetId` |
| `type_into <field regex> <text>`, `has_text <regex>`, `ui` | Type into a field; find nodes through a uiautomator dump |
| `db <sql>` | Run SQL against a copy of the app's database and print rows |
| `check_db [sheet] [mode]` | Strokes per Sheet; with a Sheet id, one decoded line per stroke (id, page, tool, size, n, first/last point, centroid, box); with a mode (`symbols`, `covers`, `texts`), that kind's rows for the Sheet instead (`texts` ends with `N text boxes`) |
| `ids_same <file> <sheet id>` (sheet required) | Guard the user's Ink: the first call saves the Sheet's stroke ids, later calls print `same N ids` or the `+`/`-` ids and return 1 |
| `stroke x1 y1 x2 y2 …` | One pen stroke through the points (screen pixels); also draws lassos. Refuses (stops the script) unless a test Sheet is proved open: the proof `open_test_sheet` records, or, when `launch`, `restore_settings`, `device_test`, `rotate` or a label tap has cleared it, one `ui` dump showing a test Sheet's `Sheet <name>` content-desc. Coordinate taps don't clear it |
| `shot <path>` | Save a screenshot as `<path>.png` plus a 1000 px wide `<path>-small.png` |
| `pixels <png> x,y …` | Print the RGB at each point (full-size screenshot coordinates), one line per point: `x,y (r, g, b)` |
| `sheet_id "<name>"` | Id of the one Sheet with that exact name (fails on none or several); find Sheets by name, not number |
| `delete_strokes "<test Sheet>" [ids]`, `delete_covers "<test Sheet>" [ids]`, `delete_text_boxes "<test Sheet>" [ids]`, `clear_staff_spaces "<Sheet>"` | Delete a test Sheet's strokes, Covers or Text boxes (all or the given comma-separated ids); drop a Sheet's cached staff spaces. Non-zero unless the test printed `OK (1 test)` |
| `select_tool <Pen\|Highlighter\|Symbol\|Cover\|Text\|Eraser\|Lasso>` | Tap that tool button (labels from `ToolbarIcons.kt`), then dump fresh; returns 0 only when `selected` lists it, 1 if the tap missed or it stayed unselected, 2 (no tap) for any other name; the script decides whether to stop |
| `track_new_text_boxes "<test Sheet>"` | After `begin_check`: stops unless a test Sheet; records its Text box ids and, at exit before `guard_end`, deletes only those added since through `delete_text_boxes` (none new: no device test). A failed read or delete prints a `FAIL:` line and makes the exit code 1 if it was 0 (`mark_exit_failed`). One Sheet per script: a second call stops it |
| `diffbox <a.png> <b.png> x0 y0 x1 y1` | Size and corners of the pixels that differ between two screenshots inside a rectangle, or `none` (local, no device) |
| `device_test <Class> [-e key value …]` | Run an androidTest class from `androidApp/src/androidTest`, keeping the app's data; extras without spaces (Traps). `SideButtonEraseDeviceTest` takes `-e runs 'Symbol/All/x1,y1,x2,y2+Cover/All/…'` for several tool runs in one launch |
| `crashes` | The crash log |
| `bounds_of <regex>`, `selected` | `x1 y1 x2 y2` of the first matching node (empty if none); content-desc of every `checked="true"` node. Cached like `has_text` (below) |
| `ui_cached`, `ui_clear` | `ui_cached` prints the last dump if it is under ~1 s old and no `adb` call came since, else dumps. `bounds_of`, `has_text`, `selected`, `enabled_of` (so `tap_text`, `center_of`) read it; `ui` always dumps fresh. Every `adb` call clears the cache; `ui_clear` clears it by hand. `UI_DEBUG=1` prints `ui dump` to stderr per real dump |
| `enabled_of <desc regex>` | The real `enabled` (`true`/`false`) of the first node with that content-desc when it is itself clickable (a Choice such as a Lasso `Recolour <colour>` swatch), else of the IconButton above it (a checkable node that isn't clickable, such as the ringed current Recolour swatch, prints nothing: read another colour); prints nothing and returns 1 if there is no match or it isn't clickable |
| `shot_still <path>` | Like `shot`, with the Hands off label hidden for the shot and shown again |
| `python -I scripts/test-counts.py [module path …]` | Test totals (`tests failures errors skipped`) per module and Gradle test task from `build/test-results`, then a total; for the report's Verification |
| `hold_drag x1 y1 x2 y2` | Pen long press (1 s), then a drag. Like `stroke`, refuses unless a test Sheet is proved open |
| `rotate landscape\|portrait` | Turn the screen (auto-rotate off) and check it really turned; stops the script otherwise. Clears the open-Sheet proof; `begin_check` puts the rotation back |
| `setting <key>`, `save_settings <file>`, `restore_settings <file>` | One stored Setting value; dump all Settings; put them back via `RestoreSettingsDeviceTest`, relaunch, diff. No rows = empty file = all defaults: `save_settings` writes it, `restore_settings` of an empty file deletes every row (no instrumentation when both are empty); a missing or malformed file still fails |
| `ok`, `fail`, `finish`, `expect <label> <actual> <expected>` | PASS/FAIL tally in the calling shell (not in a subshell or pipe); `finish` prints `PASS` or `FAIL: n failed` and returns non-zero on a fail; `expect` fails on an empty actual |
| `guard_start`, `guard_end` | Save a copy of the database, then compare every row of every table with a `sheetId` (strokes, Symbols, Covers, Text boxes, any later one; cache tables such as `PageStaffSpace` are exempt by name in the script), plus the `Sheet` rows, on every Sheet that is not a test Sheet with `scripts/compare_user_rows.py`, with ok/fail. A user Sheet that appears or goes during a run fails it. Run by `begin_check`; don't call them yourself |

The tablet's screen is off between checks (its lock is Swipe, no PIN): `begin_check` wakes it and `undim` turns it off again, the round's last tablet command. `launch` also runs `dim`: the tablet stays awake (`stay_on_while_plugged_in 3`) during a check at minimum brightness. The first `dim` saves the user's stay-awake, auto-brightness and brightness on the tablet (`/data/local/tmp/violinsheet-screen.txt`); `undim` puts them back and deletes the file. If a saved copy exists and the brightness isn't 1, the user brightened the screen this round: `dim` leaves brightness alone (stay-awake stays on). Screenshots and `pixels` are unaffected (they read the rendered frame).

`launch` also shows the debug app's red blinking **Hands off: testing** label in the status-bar strip (`testing_label true`, a broadcast sent after the app starts); `device_test` resends it after the instrumentation restarts the app; `finish` and `undim` hide it. It is invisible to `ui` dumps.

- **Pen strokes:** `stroke` (built on `input stylus motionevent DOWN|MOVE|UP x y`) draws any polyline with tool type STYLUS; `input stylus swipe` only draws straight lines. Fingers: `adb shell input touchscreen tap|swipe`.
- **Gestures `adb shell input` can't do** (pinch, multi-finger, the S Pen side button) go in a UiAutomator test under `androidApp/src/androidTest`, run with `device_test`. `sendevent` is blocked by SELinux.
- **Each dump takes about 2 s:** lookups on one screen share one dump (`ui_cached`). A cache older than ~1 s (counted from when the dump was saved) is ignored, so a lookup after a `sleep 1` or longer dumps again; a shorter wait with no `adb` call between still reads the old dump: `ui_clear` before such a lookup. A child script that sources `device.sh` shares the cache (`UI_CACHE` is exported). For timed checks (an Undo window), read every position first and tap by coordinates without dumping in between, and read positions again after the screen changes.

## Running a script

Workflow ideas 196, 210, 211; the same rule is in `implementer.md` → Tablet.

1. One script per Bash call, started with `run_in_background: true` (a foreground call is moved to the background after 180 s whatever its `timeout`; that is not a failure).
2. Until its completion notice comes, nothing else touches adb, Gradle or the tablet: no second script, no build, no `adb` command.
3. Read its result, then start the next one.
4. If it stops on the lock, stop and report: only the orchestrator removes a lock, after checking that its owner process is gone (`orchestrate` → A lock left behind).
5. A script over 3 minutes (its line in `times.txt`) gets a friction row in the report naming what made it slow (fixed `sleep`s, repeated `ui` dumps, relaunches).
6. After installing a build with a schema change, `launch` once outside any script before the first one: the migration runs on the first launch, and a guard baseline taken before it shows every migrated row as changed.

## One script per tablet step

Each tablet step in the plan's Verify section becomes one script, `handoffs/<N>-evidence/check-<step>.sh`, written once with Write and rerun after every fix. The plan tags each script with the parts and source files it covers; a part runs only its own scripts, and all of them run once after the last part (`orchestrate` → Full script run; skipped for a one-part issue whose own last runs passed after its last source edit). A script starts with `source scripts/device.sh` and `begin_check || exit 1` (a fresh baseline of every user Sheet's rows, since the user may have drawn since the last run; its `EXIT` trap runs `guard_end`, which alone decides PASS/FAIL for the user's data, also when the script stops early). It then sets up the state it needs (`restore_settings handoffs/<N>-evidence/settings-baseline.txt`, which relaunches the app, then `open_test_sheet "<test Sheet>"`, and `expect_empty` when the step needs an empty Sheet), so the scripts run in any order and rerun cleanly; it never touches the user's data. It resolves its test Sheet id when it needs one (`TE=$(sheet_id "Test Etude") || exit 1`), does the input, appends `check_db <test sheet id>` under a `== <step> <time>` heading to `db.txt`, and prints one `PASS`/`FAIL <why>` line plus the summary. On FAIL, read the last section for that step in `db.txt`, not the screen. `stroke` runs one `input` process per point (~100–300 ms each), so don't check anything that depends on stroke speed or pressure with it. Record the user's Sheets' stroke counts at the start of the run: the user draws between rounds, so a plan never gives them as numbers. Only the implementer writes the Settings baseline file: `save_settings` into it once at the start of each round (fresh each round, so Settings the user changed in between are kept), and `restore_settings` from it once more at the end of the round, followed by `undim` (the round's last tablet command: it puts back the user's screen settings and turns the screen off); a script never saves it and never runs `undim`. New scripts wait with `wait_for_desc` (and `wait_gone_desc` where a node must go) instead of fixed sleeps after taps that open or change UI.

## Checking without reading images

Implementers check with text: `db` rows, the `ui` dump, and `pixels` for colours (e.g. "glyph under the highlighter is (0,0,0), paper is yellow"). Take screenshots with `shot` and save them as evidence in `handoffs/<N>-evidence/`, but **don't open them**: each one costs thousands of tokens. The orchestrator looks at the `-small.png` copies when a check is visual (layout, look, misplaced Ink).

## Traps found so far

- The Sheet list purges Sheets deleted earlier (past their Undo window) when it starts. If the user deleted a Sheet and the app was killed before the purge, a script's first `launch` purges it and the guard reports it `gone`: a false FAIL. Check `Sheet` rows before and after with the user before treating it as data loss.
- Snackbar text doesn't show in uiautomator dumps: check the message with `pixels`, or leave it to the orchestrator's screenshot look.
- A node's `stateDescription` (a tool button's "Target: All") doesn't show in uiautomator dumps either: only `checked`, `enabled` and content-desc do. Read the target from the target control's checked segment.
- A selection frame is never smaller than `FRAME_MIN_SIDE`: for a seeded item smaller than that, a pixel probe a few dp outside the item's edge lands inside the frame. Measure the frame's size instead, or seed a bigger item.
- Compose reports a `selectable` choice as **checked** (`checked="true"`), not selected, to UiAutomator.
- `device_test` ends by killing the app, which clears the undo history. Run undo/redo checks, and clean up test Ink by undo, **before** any `device_test` run, and before closing the Sheet. For an Undo after a device-test gesture, give the test an `undoAfterMs` extra (as `SideButtonEraseDeviceTest` has) and read the db while the test runs in the background.
- The eraser's Stroke/Area mode chips both report `checked="false"`: tap the mode you need instead of reading it.
- The `ui` dump reports `enabled="true"` on an Icon node always; the `IconButton` node one line above holds the real value: use `enabled_of`.
- Clean up test Ink on the test Sheet before closing it (`begin_check` guards the user's Sheets). Clean up with `delete_strokes "<test Sheet name>" [id,id]` (refuses non-test Sheets and ids not on the Sheet).
- A pattern for `tap_text`/`center_of`/`has_text` is already anchored inside `text="…"`: don't add `^`/`$`.
- Samsung's S Pen Air command icon floats over every app (bottom left): check `ui` before calling a floating control the app's.
- For `selectable` choices use `clearAndSetSemantics { contentDescription }` after `selectable`, so `checked` and the description sit on one node; otherwise a one-line grep misses it.
- Material's drag slop eats the first pixels of a slider drag: extend the drag past the end. A long press needs `hold_drag`.
- UiAutomator `pinchOpen(p)`/`pinchClose(p)` move between the object's corners and points `p`·half-size in from them.
- Compose drops a repeated hover Enter and sends no Move for a hover that doesn't move: a hover test sends Exit, Enter, then several Moves at different points.
- Tapping a size preset that is already selected opens its panel; a second tap closes it again. Tap once.
- Placing a Symbol selects it, so picking a swatch in the Symbol tool recolours that Symbol: finger-tap empty paper to clear the selection between placements.
- A script that places Symbols ends with Undo back to where it started, in the same app run: the undo history dies with a relaunch, so leftovers can't be undone later.
- A device test can't write files into the repo: write into the app's external files dir and `adb pull` from there.
- `tap_text`/`bounds_of` match the first node with that content-desc: give a panel control a content-desc distinct from the toolbar button that opens it.
- A swipe that starts in a slider's last ~25 px is ignored: start a slider drag on its thumb (found by a tap scan), not at the node's edge.
- The `ui` dump's `checked` is not proof that a ring or highlight is drawn: check a selected-state ring with `pixels`.
- A Symbol selection (frame and dots) is drawn only on the canvas, with no `ui` node ("Delete selection" exists only with the Lasso): check it with a screenshot, `pixels` or a unit test.
- Symbols left on a test Sheet after a relaunch can't be undone: remove them with the Edit Eraser over them.
- Never run a Gradle build while a check script runs (Running a script): the script's `restore_settings` (an androidTest install) waits on it.
- A script that changes the screen brightness or `dim` itself backs up `/data/local/tmp/violinsheet-screen.txt` and the brightness first and restores both at its end, so it never overwrites the user's saved screen settings.
- The tablet's density is 2.125 (340 dpi), not 2: plans give sizes in dp, and scripts convert with 2.125, unless the script itself changes the density (workflow idea 192).
- A `ui` dump gives a small control's 48 dp touch bounds, not its drawn size, and a scrolled neighbour's touch area can shrink a fixed button's bounds: measure drawn edges from the node's centre or with `pixels`, and compare fixed buttons by `diffbox` or by left/top/bottom, not exact bounds (ideas 203, 245).
- The **Hands off: testing** label blinks at y 81–161 (portrait) and lands in screenshots: take screenshots for `diffbox` with `shot_still` (ideas 222, 230, 232). Its red shifts as it blinks: detect it with r − g > 40, not a fixed colour (idea 271).
- Slot swipes are 100 ms from the slot's centre: a 300 ms swipe did not scroll, and a start within ~40 px of the Layers button hit the button. Use `slot_swipe`.
- Group names come from `SymbolGroup` (`Dynamic`, not `Dynamics`): use `pick_symbol_group`, which refuses any other name.
- Portrait scrolls the Symbol and Text slots: controls past ~220 dp are off screen, so run slot-tap checks in landscape (idea 239).
- With the keyboard up in landscape it covers the lower half: finger input goes in the top ~40% of the screen (idea 231).
- After `rotate`, the Sheet stays open and `open_test_sheet` (which expects the Sheet list) fails: use `has_text 'Sheet X' || open_test_sheet "<test Sheet>"` (idea 241).
- Compose popups (text handles, toolbars) are separate windows, invisible to `ui` dumps: find them with `dumpsys window windows` (title `Pop-Up Window`, `frame=`), and touch their frame to prove a hidden one lets touches through (idea 243).
- The Text box field is not found as `android.widget.EditText` by UiAutomator: check typing by typing a letter and reading the saved row (idea 236).
- `db_col` on an aggregate over no rows prints `None`: wrap it in `ifnull(…, '')` or use a count (idea 237).
- `device_test` extras must not contain spaces (`adb shell` re-splits them: `Invalid userId -2`): pass a Sheet id, or rely on the test's default (idea 255).
- `stroke`'s last point gets no MOVE, only the UP: a gesture that ignores the lift's position ends at the second-to-last point, so a check that depends on where the lift lands says so (ideas 80, 91).
- A migration check can't start with `restore_settings` (it installs the current build): it saves the Settings and diffs them instead (idea 71).
- Adding a test Sheet takes it out of the guard: only a Sheet the user imported and named for it, confirmed by the user, with exactly one Sheet of that name on the tablet. Grep the repo for `Test Spread` (`grep -rn --exclude-dir={.git,.gradle,build,graphify-out,handoffs} "Test Spread" .`) and add the name to every list, then run `./gradlew build` and `python -I scripts/test_compare_user_rows.py` (idea 262).
- Test Music's Pages are 720 pt wide (not Letter's 612): an edge handle in a spread lands on the next Page (idea 172).
- Clear an Edit selection with a pen tap on empty paper before a Lasso loop that starts within ~50 px of its frame, or the loop becomes a resize (idea 174).
- **Real pen vs. injected input** (ideas 250, 252, 256): `adb shell input stylus tap` has no hover and skips Android's stylus-handwriting path, so a check that opens a text field injects stylus hover, then down and up, through a device test and asserts `mInputShown=true` (`dumpsys input_method`); rerun it after any change to the field or its pen layer. Send hover only before the down, never after the up (that made a phantom tap). Aim taps a few px off the centre of small targets, as a hand does, and go Back with the edge swipe (`device.swipe(1, h/2, w/4, h/2, 20)`), not `pressBack()`.

## Raw commands (debug build)

- Launch: `adb shell am start -n com.violinsheet.debug/com.violinsheet.android.MainActivity`
- Screenshot: `adb exec-out screencap -p > shot.png`
- Crashes: `adb logcat -d -b crash`
- Database: copy `violinsheet.db`, `-wal` and `-shm` with `adb exec-out run-as com.violinsheet.debug cat databases/<file>` and open them with Python's `sqlite3`.
- From Git Bash, prefix adb with `MSYS_NO_PATHCONV=1` (device.sh does), or `/sdcard/...` becomes `C:/Program Files/Git/sdcard/...`. Pass local files as Windows paths (`C:/...`).
