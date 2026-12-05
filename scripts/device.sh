# Helpers for checking the app on the tablet over adb from Git Bash.
# Usage: source scripts/device.sh, then e.g. `install_app; launch; tap_text "Import PDF"; has_text "Scales"`.

export MSYS_NO_PATHCONV=1 # Git Bash would otherwise rewrite device paths like /sdcard
ADB="${ANDROID_HOME:-$HOME/scoop/apps/android-clt/current}/platform-tools/adb.exe"
APP=com.violinsheet.debug
KT_PKG=com.violinsheet.android

export UI_CACHE="${UI_CACHE:-${TMPDIR:-/tmp}/violinsheet-ui-$$.xml}"
rm -f "$UI_CACHE"

adb() { rm -f "$UI_CACHE"; "$ADB" "$@"; }

source "$(dirname "${BASH_SOURCE[0]}")/device-run.sh"

source "$(dirname "${BASH_SOURCE[0]}")/device-install.sh"

install_app() { install_if_changed app; }

# The user's screen settings, saved on the tablet by the first `dim` so any agent or session can `undim`.
SCREEN_SAVED=/data/local/tmp/violinsheet-screen.txt

# Keeps the screen on (so it doesn't time out mid-check) at minimum brightness. Saves the
# user's stay-awake, auto-brightness and brightness once; later calls keep that first saved copy.
dim() {
    # A brightness of 1 is our own dimming (the saved copy was lost): don't save it as the user's.
    local fresh=0
    if ! adb shell "test -f $SCREEN_SAVED"; then
        fresh=1
        if [ "$(adb shell settings get system screen_brightness | tr -d '\r')" = 1 ]; then
            echo "dim: brightness is already 1, so the user's screen settings are not saved; undim will do nothing" >&2
        else
            adb shell "echo \$(settings get global stay_on_while_plugged_in) \$(settings get system screen_brightness_mode) \$(settings get system screen_brightness) > $SCREEN_SAVED"
        fi
    fi
    adb shell settings put global stay_on_while_plugged_in 3
    # A saved copy plus a brightness other than 1 means the user brightened the screen this round: leave it.
    if [ $fresh = 0 ] && [ "$(adb shell settings get system screen_brightness | tr -d '\r')" != 1 ]; then
        echo "dim: the user raised the brightness; leaving it" >&2
        return 0
    fi
    adb shell settings put system screen_brightness_mode 0
    adb shell settings put system screen_brightness 1
}

# The debug app's red blinking "Hands off: testing" label (a broadcast; a relaunch or a device test restarts the app and loses it, so both resend it).
testing_label() { adb shell am broadcast -a com.violinsheet.debug.TESTING --ez on "$1" -p $APP >/dev/null; }

# Puts back what the first `dim` saved, then forgets it, then turns the screen off (also if nothing is saved). A saved copy that isn't
# three values, each an integer or `null` (never set: deleted again), is left alone and reported.
undim() {
    testing_label false
    local saved
    saved=$(adb shell "cat $SCREEN_SAVED 2>/dev/null" | tr -d '\r')
    if [ -z "$saved" ]; then adb shell input keyevent KEYCODE_SLEEP; return 0; fi
    if ! [[ "$saved" =~ ^(-?[0-9]+|null)\ (-?[0-9]+|null)\ (-?[0-9]+|null)$ ]]; then
        echo "undim: unexpected saved screen settings '$saved' in $SCREEN_SAVED; restore them by hand" >&2
        adb shell input keyevent KEYCODE_SLEEP
        return 1
    fi
    set -- $saved
    put_back_screen_value() { if [ "$3" = null ]; then adb shell settings delete "$1" "$2" >/dev/null; else adb shell settings put "$1" "$2" "$3"; fi; }
    put_back_screen_value global stay_on_while_plugged_in "$1"
    put_back_screen_value system screen_brightness_mode "$2"
    put_back_screen_value system screen_brightness "$3"
    adb shell rm -f "$SCREEN_SAVED"
    adb shell input keyevent KEYCODE_SLEEP
}

launch() {
    PROVED_SHEET=
    dim # stay awake on AC/USB power while testing, dimmed
    adb shell am force-stop $APP
    adb logcat -c
    adb shell am start -W -n $APP/$KT_PKG.MainActivity >/dev/null
    sleep 2
    testing_label true
}

# Current screen as uiautomator XML, one node per line.
ui() {
    [ -z "${UI_DEBUG:-}" ] || echo "ui dump" >&2
    rm -f "$UI_CACHE"
    "$ADB" shell uiautomator dump /sdcard/ui.xml >/dev/null || return 1
    "$ADB" exec-out cat /sdcard/ui.xml | sed 's/<node/\n<node/g' >"$UI_CACHE.tmp"
    [ -s "$UI_CACHE.tmp" ] || { rm -f "$UI_CACHE.tmp"; return 1; }
    cat "$UI_CACHE.tmp"
    mv "$UI_CACHE.tmp" "$UI_CACHE"
}

# "x1 y1 x2 y2" of the first node whose text or content-desc matches the regex $1 (empty if none or no full bounds).
# The regex sits inside text="..." so it is already anchored: no ^ or $.
bounds_of() {
    ui_cached | grep -E "(text|content-desc)=\"$1\"" | head -1 | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' |
        grep -oE '[0-9]+' | paste -sd' ' | awk 'NF==4'
}

# Centre of the first node matching regex $1 (empty unless all four bounds were found, so tap_text fails cleanly).
center_of() { bounds_of "$1" | awk '{ print int(($1+$3)/2), int(($2+$4)/2) }'; }

# Taps the node matching regex $1 with a finger; returns 1 if there is none. Drops the proof: a label tap may leave the Sheet.
try_tap_text() {
    PROVED_SHEET=
    local xy
    xy=$(center_of "$1")
    [ -n "$xy" ] || { echo "not on screen: $1" >&2; return 1; }
    adb shell input touchscreen tap $xy
    sleep "${2:-1}"
}

# Like try_tap_text, but a miss stops the script. Never call it inside $( ): exit would only leave the subshell.
tap_text() { try_tap_text "$@" || { echo "FAIL: aborted, nothing to tap: $1"; exit 1; }; }

# Replaces the text of the field matching regex $1 with $2: taps it first (keys sent before focus are lost),
# then clears it with MOVE_END plus DELs, since ctrl+A doesn't select over adb.
type_into() {
    try_tap_text "$1" || return 1
    adb shell input keyevent KEYCODE_MOVE_END
    adb shell input keyevent $(printf 'KEYCODE_DEL %.0s' $(seq 80))
    adb shell input text "${2// /%s}" # input text takes %s for a space
}

# Pattern is anchored like center_of's.
has_text() { ui_cached | grep -qE "(text|content-desc)=\"$1\""; }

# Copies the app's database (debug build) into folder $1 (made fresh), or a temp folder, and prints the folder.
pull_db() {
    local dir
    # Windows Python needs a Windows path
    if [ -n "$1" ]; then
        rm -rf "$1"; mkdir -p "$1" || return 1; dir=$(cygpath -m "$1")
    else
        dir=$(cygpath -m "$(mktemp -d)")
    fi
    for f in violinsheet.db violinsheet.db-wal violinsheet.db-shm; do adb exec-out run-as $APP cat databases/$f >"$dir/$f" 2>/dev/null; done
    echo "$dir"
}

# Runs SQL against the app's database and prints the rows.
db() {
    local dir; dir=$(pull_db)
    python -I -c 'import sqlite3, sys; [print(r) for r in sqlite3.connect(sys.argv[1]).execute(sys.argv[2])]' "$dir/violinsheet.db" "$1" | tr -d '\r'
    rm -rf "$dir"
}

# Prints the first column of each row of SQL $1, plain (no Python repr), LF only. Fails if the database can't be read.
db_col() {
    local dir rc; dir=$(pull_db)
    python -I -c 'import sqlite3, sys; [sys.stdout.write(str(r[0]) + "\n") for r in sqlite3.connect(sys.argv[1]).execute(sys.argv[2])]' "$dir/violinsheet.db" "$1" | tr -d '\r'; rc=${PIPESTATUS[0]}
    rm -rf "$dir"; return $rc
}

# Prints one Setting's stored value (empty if it holds the default).
setting() { db_col "select value from SettingValue where key='$1'"; }

# Saves all SettingValue rows as key=value lines to file $1. Fails (leaving $1 untouched) if the read fails or the dump is malformed; no rows writes an empty file.
save_settings() {
    local tmp="$1.tmp"
    db_col "select key || '=' || value from SettingValue order by key" >"$tmp" || { rm -f "$tmp"; echo "save_settings: reading the database failed" >&2; return 1; }
    settings_file_ok "$tmp" || { rm -f "$tmp"; return 1; }
    mv "$tmp" "$1"
}

# Succeeds if file $1 exists (empty = all defaults), every line is key=value, and no value holds ' ~ or a backslash.
settings_file_ok() {
    [ -f "$1" ] || { echo "settings file $1 is missing" >&2; return 1; }
    grep -qvE '^[A-Za-z0-9._]+=' "$1" && { echo "settings file $1 has a malformed line" >&2; return 1; }
    grep -qE "['~\\]" "$1" && { echo "settings file $1: a value holds ' ~ or a backslash" >&2; return 1; }
    return 0
}

# Puts the rows saved in $1 back through RestoreSettingsDeviceTest (deletes the current keys, stores the saved ones),
# relaunches, and diffs a fresh dump against the file. Refuses a missing or malformed file before touching the tablet; an empty file means all defaults.
restore_settings() {
    PROVED_SHEET=
    settings_file_ok "$1" || return 1
    local keys put out
    keys=$(db_col "select key from SettingValue" | paste -sd,)
    put=$(paste -sd'~' "$1")
    if [ -n "$keys$put" ]; then
        install_if_changed test || { echo "restore_settings: install failed" >&2; return 1; }
        out=$(adb shell "am instrument -w -e class $KT_PKG.RestoreSettingsDeviceTest -e keys '$keys' -e put '$put' $APP.test/androidx.test.runner.AndroidJUnitRunner")
        echo "$out" | tail -3
        echo "$out" | grep -q '^OK (' || { echo "restore_settings: instrumentation failed" >&2; return 1; }
    fi
    launch; sleep 2
    save_settings "$1.now" || return 1
    diff --strip-trailing-cr "$1" "$1.now" && echo "settings restored: no diff"; local rc=$?; rm -f "$1.now"; return $rc
}

# Strokes per Sheet; with a Sheet id, also one decoded line per stroke (id, size, points, first/last, centroid, box).
# `check_db <sheet id> <mode>` shows another check_db.py mode for that Sheet instead (symbols, covers, texts).
check_db() {
    local dir; dir=$(pull_db)
    python -I scripts/check_db.py "$dir/violinsheet.db" counts
    [ -n "$1" ] && python -I scripts/check_db.py "$dir/violinsheet.db" "${2:-strokes}" "$1"
    rm -rf "$dir"
}

# One pen stroke through the points: `stroke 100 200 300 200 300 400` (screen pixels). Draws lassos too.
stroke() {
    [ $# -ge 4 ] && [ $(($# % 2)) -eq 0 ] || { echo "usage: stroke x1 y1 x2 y2 ..." >&2; return 2; }
    require_proved_sheet
    local cmd="input stylus motionevent DOWN $1 $2"
    shift 2
    while [ $# -gt 2 ]; do cmd+="; input stylus motionevent MOVE $1 $2"; shift 2; done
    adb shell "$cmd; input stylus motionevent UP $1 $2"
}

# Runs an on-device test class from androidApp/src/androidTest, e.g. `device_test SheetGesturesDeviceTest`. Further
# arguments go to `am instrument` as they are, e.g. `device_test EditSideButtonDeviceTest -e tapX 1000 -e tapY 300`.
# Installs the app and test APKs and runs them with `am instrument`, so the app's data stays
# (connectedAndroidTest would uninstall the app afterwards).
device_test() {
    PROVED_SHEET=
    install_if_changed both || { echo "build or install failed; not running $1" >&2; return 1; }
    # The instrumentation restarts the app process, which loses the label: send it again once the app is up.
    # The receiver exists only once the test has opened the Activity, so send it every second for a while,
    # and stop as soon as the test ends, so a late "on" can't land after the script's `finish`.
    (for _ in 1 2 3 4 5 6 7 8 9 10; do sleep 1; testing_label true; done) &
    local resend=$!
    adb shell am instrument -w -e class "$KT_PKG.$1" "${@:2}" "$APP.test/androidx.test.runner.AndroidJUnitRunner" | tail -15
    kill "$resend" 2>/dev/null; wait "$resend" 2>/dev/null
    return 0
}

# Runs device_test, prints its output, and returns non-zero unless it ended with `OK (1 test)`.
device_test_ok() {
    PROVED_SHEET=
    local out; out=$(device_test "$@")
    echo "$out"
    grep -q '^OK (1 test)' <<<"$out"
}

# `diffbox before.png after.png x0 y0 x1 y1`: prints "W x H at (corners)" of the pixels that differ inside the screen
# rectangle, or "none". Local only.
diffbox() { python -I scripts/diffbox.py "$@"; }

crashes() { adb logcat -d -b crash | tail -20; }

# Saves a screenshot as $1.png plus a 1000 px wide $1-small.png for looking at (a full one costs ~3k tokens to read).
# Uses Windows' System.Drawing through PowerShell, so no Python imaging library is needed. Paths must not contain a '.
shot() {
    adb exec-out screencap -p >"$1.png" || return 1
    powershell.exe -NoProfile -Command "Add-Type -AssemblyName System.Drawing
        \$s = [System.Drawing.Image]::FromFile('$(cygpath -w "$1.png")')
        \$h = [int](\$s.Height * 1000 / \$s.Width)
        \$d = New-Object System.Drawing.Bitmap \$s, 1000, \$h
        \$d.Save('$(cygpath -w "$1-small.png")', [System.Drawing.Imaging.ImageFormat]::Png)
        \$d.Dispose(); \$s.Dispose()"
}

# Prints the RGB at each point of a PNG, in its own pixel coordinates: `pixels shot.png 600,718 760,718`.
pixels() {
    local png
    png=$(cygpath -w "$1")
    shift
    powershell.exe -NoProfile -Command "Add-Type -AssemblyName System.Drawing
        \$b = [System.Drawing.Bitmap]::FromFile('$png')
        foreach (\$p in '$*'.Split(' ')) { \$x, \$y = \$p.Split(','); \$c = \$b.GetPixel([int]\$x, [int]\$y); \"\$p (\$(\$c.R), \$(\$c.G), \$(\$c.B))\" }
        \$b.Dispose()"
}

# Content-desc of every checked node (toolbar choices).
selected() { ui_cached | grep 'checked="true"' | grep -oE 'content-desc="[^"]*"' | sed 's/^content-desc="//;s/"$//'; }

# Long press then drag with the pen: `hold_drag x1 y1 x2 y2`. Repeated `input` calls can't hold (~70 ms per process).
hold_drag() {
    require_proved_sheet
    adb shell "input stylus motionevent DOWN $1 $2; sleep 1; for i in 1 2 3 4 5; do input stylus motionevent MOVE \$(( $1 + ($3 - $1) * i / 5 )) \$(( $2 + ($4 - $2) * i / 5 )); done; input stylus motionevent UP $3 $4"
}

# Result tracking lives in this shell (never call ok/fail in a subshell or a pipe): `ok msg`, `fail msg`, `finish`.
: "${CHECK_FAILS:=0}"
ok() { echo "ok: $1"; }
fail() { echo "FAIL: $1"; CHECK_FAILS=$((CHECK_FAILS + 1)); }
finish() {
    testing_label false
    if [ "$CHECK_FAILS" -eq 0 ]; then echo PASS; else echo "FAIL: $CHECK_FAILS failed"; fi
    local rc=$CHECK_FAILS; CHECK_FAILS=0; [ "$rc" -eq 0 ]
}

# `expect label actual expected`: ok if equal and non-empty, else fail.
expect() {
    if [ -n "$2" ] && [ "$2" = "$3" ]; then ok "$1 = $2"; else fail "$1: got '$2', expected '$3'"; fi
}

# Sheet helpers (ids_same, sheet_id, guard_start/guard_end, delete_strokes, clear_staff_spaces, the test-Sheet names,
# open_test_sheet, expect_empty, rotate).
source "$(dirname "${BASH_SOURCE[0]}")/device-sheets.sh"
source "$(dirname "${BASH_SOURCE[0]}")/device-ui.sh"
