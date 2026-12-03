---
name: device-check
description: How to check the app on the Galaxy Tab S9+ over adb from Git Bash. Helpers in scripts/device.sh (install, launch, tap, db, check_db, sheet_id, guard_start/guard_end, ids_same, stroke, pixels, shot, device_test, delete_strokes, delete_covers, clear_staff_spaces, diffbox), one script per tablet step, screenshots without reading them, and the traps found so far. Load when a plan has tablet steps.
---

# Device checks

The tablet holds the user's own data (Sheets, Ink). The test Sheets are "Test Etude" (1 Page), "Test Spread" (4 blank staff Pages; a landscape spread shows Pages 1–2 with no gap between them) and "Test Music" (a short public-domain part with real printed staves, for size checks and staff detection): draw and place only there, always restore them (0 strokes, their starting Symbols, 0 Covers), and leave them otherwise as found. Every other Sheet is the user's (today "Scales", which may only be viewed, and "Adagio v2", the user's manual-test Sheet, never opened); new ones the user imports are the user's too. Name Sheets by name, never by number, in scripts, plans, reports and to the user: a script resolves each test Sheet with `sheet_id "<name>"` at its start and stops if one is missing or doubled (a re-imported Sheet gets a new id). The rules in `CLAUDE.md` → Build & run apply (never `connectedAndroidTest`; no `pm clear` or uninstall; never change an installed database version).

## Helpers

`source scripts/device.sh` gives (the Sheet helpers `ids_same`, `sheet_id`, `guard_*`, `delete_strokes`, `delete_covers`, `clear_staff_spaces` and the test-Sheet name list live in `scripts/device-sheets.sh`, which device.sh sources):

| Helper | Does |
|---|---|
| `install_app`, `launch` | Install the debug build; dim, force-stop and start the app |
| `dim`, `undim` | Screen on at minimum brightness, saving the user's screen settings once; put them back |
| `tap_text <label regex> [sleep]`, `type_into <field regex> <text>`, `has_text <regex>`, `ui` | Find and tap nodes through a uiautomator dump |
| `db <sql>` | Run SQL against a copy of the app's database and print rows |
| `check_db [sheet]` | Strokes per Sheet; with a Sheet id, one decoded line per stroke (id, page, tool, size, n, first/last point, centroid, box) |
| `ids_same <file> <sheet id>` (sheet required) | Guard the user's Ink: the first call saves the Sheet's stroke ids, later calls print `same N ids` or the `+`/`-` ids and return 1 |
| `stroke x1 y1 x2 y2 …` | One pen stroke through the points (screen pixels); also draws lassos |
| `shot <path>` | Save a screenshot as `<path>.png` plus a 1000 px wide `<path>-small.png` |
| `pixels <png> x,y …` | Print the RGB at each point (full-size screenshot coordinates) |
| `sheet_id "<name>"` | Id of the one Sheet with that exact name (fails on none or several); find Sheets by name, not number |
| `delete_strokes "<test Sheet>" [ids]`, `delete_covers "<test Sheet>" [ids]`, `clear_staff_spaces "<Sheet>"` | Delete a test Sheet's strokes or Covers (all or the given comma-separated ids); drop a Sheet's cached staff spaces. Non-zero unless the test printed `OK (1 test)` |
| `diffbox <a.png> <b.png> x0 y0 x1 y1` | Size and corners of the pixels that differ between two screenshots inside a rectangle, or `none` (local, no device) |
| `device_test <Class>` | Run an androidTest class from `androidApp/src/androidTest`, keeping the app's data |
| `crashes` | The crash log |
| `bounds_of <regex>`, `selected` | `x1 y1 x2 y2` of the first matching node (empty if none); content-desc of every `checked="true"` node |
| `hold_drag x1 y1 x2 y2` | Pen long press (1 s), then a drag |
| `setting <key>`, `save_settings <file>`, `restore_settings <file>` | One stored Setting value; dump all Settings; put them back via `RestoreSettingsDeviceTest`, relaunch, diff |
| `ok`, `fail`, `finish`, `expect <label> <actual> <expected>` | PASS/FAIL tally in the calling shell (not in a subshell or pipe); `finish` prints `PASS` or `FAIL: n failed` and returns non-zero on a fail; `expect` fails on an empty actual |
| `guard_start`, `guard_end` | Save, then check, the stroke ids of every Sheet that is not a test Sheet (looked up by name each time, so new user Sheets are covered), in `$IDS_DIR` (default `handoffs/`), with ok/fail |

`launch` also runs `dim`: the tablet stays awake (`stay_on_while_plugged_in 3`; it has a PIN, so it must never sleep mid-check) at minimum brightness. The first `dim` saves the user's stay-awake, auto-brightness and brightness on the tablet (`/data/local/tmp/violinsheet-screen.txt`); `undim` puts them back and deletes the file. If a saved copy exists and the brightness isn't 1, the user brightened the screen this round: `dim` leaves brightness alone (stay-awake stays on). Screenshots and `pixels` are unaffected (they read the rendered frame).

`launch` also shows the debug app's red blinking **Hands off: testing** label in the status-bar strip (`testing_label true`, a broadcast sent after the app starts); `device_test` resends it after the instrumentation restarts the app; `finish` and `undim` hide it. It is invisible to `ui` dumps.

- **Pen strokes:** `stroke` (built on `input stylus motionevent DOWN|MOVE|UP x y`) draws any polyline with tool type STYLUS; `input stylus swipe` only draws straight lines. Fingers: `adb shell input touchscreen tap|swipe`.
- **Gestures `adb shell input` can't do** (pinch, multi-finger, the S Pen side button) go in a UiAutomator test under `androidApp/src/androidTest`, run with `device_test`. `sendevent` is blocked by SELinux.
- **Each dump takes about 2 s:** for timed checks (an Undo window), read every position first and tap by coordinates without dumping in between, and read positions again after the screen changes.

## One script per tablet step

Each tablet step in the plan's Verify section becomes one script, `handoffs/<N>-evidence/check-<step>.sh`, written once with Write and rerun after every fix. It sources `scripts/device.sh`, first sets up the state it needs (`restore_settings handoffs/<N>-evidence/settings-baseline.txt`, which relaunches the app, then open the step's Sheet), so the scripts run in any order and rerun cleanly; it never touches the user's Ink. The script then resolves its test Sheet and stops if that fails (`TE=$(sheet_id "Test Etude") || exit 1`), runs `guard_start || exit 1` (a fresh baseline of every user Sheet's Ink ids, since the user may have drawn since the last run), does the input, appends `check_db <test sheet id>` under a `== <step> <time>` heading to `db.txt`, ends with `guard_end` (only this decides PASS/FAIL for the user's Ink), and prints one `PASS`/`FAIL <why>` line plus the summary. On FAIL, read the last section for that step in `db.txt`, not the screen. `stroke` runs one `input` process per point (~100–300 ms each), so don't check anything that depends on stroke speed or pressure with it. Record the user's Sheets' stroke counts at the start of the run: the user draws between rounds, so a plan never gives them as numbers. Only the implementer writes the Settings baseline file: `save_settings` into it once at the start of each round (fresh each round, so Settings the user changed in between are kept), and `restore_settings` from it once more at the end of the round, followed by `undim` (the round's last tablet command, so the user gets their screen back); a script never saves it and never runs `undim`.

## Checking without reading images

Implementers check with text: `db` rows, the `ui` dump, and `pixels` for colours (e.g. "glyph under the highlighter is (0,0,0), paper is yellow"). Take screenshots with `shot` and save them as evidence in `handoffs/<N>-evidence/`, but **don't open them**: each one costs thousands of tokens. The orchestrator looks at the `-small.png` copies when a check is visual (layout, look, misplaced Ink).

## Traps found so far

- Snackbar text doesn't show in uiautomator dumps: check the message with `pixels`, or leave it to the orchestrator's screenshot look.
- Compose reports a `selectable` choice as **checked** (`checked="true"`), not selected, to UiAutomator.
- `device_test` ends by killing the app, which clears the undo history. Run undo/redo checks, and clean up test Ink by undo, **before** any `device_test` run, and before closing the Sheet.
- The eraser's Stroke/Area mode chips both report `checked="false"`: tap the mode you need instead of reading it.
- The `ui` dump reports `enabled="true"` on an Icon node always; the `IconButton` node one line above holds the real value.
- Clean up test Ink on the test Sheet before closing it, and guard the user's Sheets with `guard_start` before and `guard_end` after. Clean up with `delete_strokes "<test Sheet name>" [id,id]` (refuses non-test Sheets and ids not on the Sheet).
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
- Never run a Gradle build while a check script runs: the script's `restore_settings` (an androidTest install) waits on it.
- A script that changes the screen brightness or `dim` itself backs up `/data/local/tmp/violinsheet-screen.txt` and the brightness first and restores both at its end, so it never overwrites the user's saved screen settings.

## Raw commands (debug build)

- Launch: `adb shell am start -n com.violinsheet/com.violinsheet.android.MainActivity`
- Screenshot: `adb exec-out screencap -p > shot.png`
- Crashes: `adb logcat -d -b crash`
- Database: copy `violinsheet.db`, `-wal` and `-shm` with `adb exec-out run-as com.violinsheet cat databases/<file>` and open them with Python's `sqlite3`.
- From Git Bash, prefix adb with `MSYS_NO_PATHCONV=1` (device.sh does), or `/sdcard/...` becomes `C:/Program Files/Git/sdcard/...`. Pass local files as Windows paths (`C:/...`).
