# Sheet helpers for the tablet checks, sourced by device.sh (so `source scripts/device.sh` gives all of them).
# They use db_col, pull_db, ui, tap_text, device_test_ok, ok and fail from device.sh.

# The test Sheets: every other Sheet is the user's and is guarded by guard_start/guard_end. The same names are in
# androidApp/src/androidTest/.../DeleteStrokesDeviceTest.kt, DeleteCoversDeviceTest.kt, DeleteTextBoxesDeviceTest.kt,
# TextZoomDeviceTest.kt (`testSheets`) and scripts/test_compare_user_rows.py (`TESTS`): change all together.
TEST_SHEETS=("Test Etude" "Test Spread" "Test Music" "Test Paper")

# Guards the user's own Ink: `ids_same <file> <sheet id>`. The first call saves the Sheet's stroke ids to the
# file; later calls compare and print "same N ids" or the ids added (+) and gone (-), returning 1 on any change.
ids_same() {
    [ -n "$2" ] || { echo "usage: ids_same <file> <sheet id>" >&2; return 2; }
    local dir now rc; dir=$(pull_db)
    now=$(python -I scripts/check_db.py "$dir/violinsheet.db" ids "$2"); rc=$?; rm -rf "$dir"
    [ $rc -eq 0 ] || { echo "ids_same: reading the database failed" >&2; return 2; }
    [ -f "$1" ] || { echo "$now" >"$1"; echo "saved $(grep -c . "$1") ids"; return 0; }
    if [ "$now" = "$(cat "$1")" ]; then echo "same $(grep -c . "$1") ids"; else diff <(cat "$1") <(echo "$now") | grep -E '^[<>] .' | sed 's/^</-/;s/^>/+/'; return 1; fi
}

# Prints the id of the one Sheet named exactly $1; fails (message on stderr) if there is none or more than one.
sheet_id() {
    local ids n
    ids=$(db_col "select id from Sheet where name = '${1//\'/\'\'}'") || { echo "sheet_id: reading the database failed" >&2; return 2; }
    n=$(grep -c . <<<"$ids")
    [ "$n" -eq 1 ] || { echo "sheet_id: $n Sheets named '$1'" >&2; return 1; }
    echo "$ids"
}

# `delete_strokes "<test Sheet name>" [id,id,...]`: deletes that test Sheet's strokes (or only the given ids). The
# androidTest refuses any Sheet that isn't a test Sheet or whose name differs, and any id not on the Sheet; a refusal
# or error returns non-zero. adb shell re-splits on spaces, so the name gets inner single quotes and ids lose spaces.
delete_strokes() {
    local id; id=$(sheet_id "$1") || return 1
    device_test_ok DeleteStrokesDeviceTest -e sheet "$id" -e expectName "'$1'" ${2:+-e ids "${2// /}"}
}

# `delete_covers "<test Sheet name>" [id,id,...]`: deletes that test Sheet's Covers (or only the given ids), with the
# same refusals and return code as delete_strokes.
delete_covers() {
    local id; id=$(sheet_id "$1") || return 1
    device_test_ok DeleteCoversDeviceTest -e sheet "$id" -e expectName "'$1'" ${2:+-e ids "${2// /}"}
}

# `delete_text_boxes "<test Sheet name>" [id,id,...]`: deletes that test Sheet's Text boxes (or only the given ids),
# with the same refusals and return code as delete_strokes.
delete_text_boxes() {
    local id; id=$(sheet_id "$1") || return 1
    device_test_ok DeleteTextBoxesDeviceTest -e sheet "$id" -e expectName "'$1'" ${2:+-e ids "${2// /}"}
}

# `clear_staff_spaces "<Sheet name>"`: drops the Sheet's cached staff spaces so its Pages are detected again.
# Returns non-zero unless the test passed.
clear_staff_spaces() {
    local id; id=$(sheet_id "$1") || return 1
    device_test_ok ClearStaffSpacesDeviceTest -e sheet "$id"
}

is_test_sheet() { local n; for n in "${TEST_SHEETS[@]}"; do [ "$n" = "$1" ] && return 0; done; return 1; }

proved_in() {
    grep -qF "content-desc=\"Sheet $2\"" <<<"$1" && grep -qE 'content-desc="Page [0-9]+ of [0-9]+' <<<"$1" &&
        ! grep -q 'content-desc="Options for ' <<<"$1"
}

open_test_sheet() {
    is_test_sheet "$1" || { echo "FAIL: aborted, not a test Sheet: $1"; exit 1; }
    grep -qF "content-desc=\"Options for $1\"" <<<"$(ui)" || { echo "FAIL: aborted, the Sheet list with $1 is not on screen"; exit 1; }
    tap_text "$1" 2
    local try dump
    for try in 1 2 3; do
        dump=$(ui)
        if proved_in "$dump" "$1"; then PROVED_SHEET=$1; echo "proved: $1 is open"; return 0; fi
        sleep 1
    done
    echo "FAIL: aborted, the Sheet on screen is not proved to be $1"; exit 1
}

require_proved_sheet() {
    [ -n "$PROVED_SHEET" ] && return 0
    local dump n; dump=$(ui)
    for n in "${TEST_SHEETS[@]}"; do proved_in "$dump" "$n" && { PROVED_SHEET=$n; return 0; }; done
    echo "FAIL: aborted, no test Sheet proved open"; exit 1
}

expect_empty() {
    is_test_sheet "$1" || { echo "FAIL: aborted, not a test Sheet: $1"; exit 1; }
    local dir rc; dir=$(pull_db)
    python -I "$DEVICE_ROOT/scripts/compare_user_rows.py" --empty "$dir" "$1" | tr -d '\r'; rc=${PIPESTATUS[0]}
    rm -rf "$dir"
    [ "$rc" -eq 0 ] || { echo "FAIL: aborted, $1 is not proved empty (exit $rc)"; exit 1; }
}

rotate() {
    [ "$1" = landscape ] || [ "$1" = portrait ] || { echo "usage: rotate landscape|portrait" >&2; exit 1; }
    PROVED_SHEET=
    local r
    adb shell settings put system accelerometer_rotation 0
    for r in 0 1; do
        adb shell settings put system user_rotation $r
        sleep 3
        SCREEN=$(ui | grep -oE 'bounds="\[0,0\]\[[0-9]+,[0-9]+\]"' | head -1 | grep -oE '[0-9]+' | tail -2 | paste -sd' ')
        [[ "$SCREEN" =~ ^[0-9]+\ [0-9]+$ ]] || continue
        if [ "$1" = landscape ]; then [ "${SCREEN% *}" -gt "${SCREEN#* }" ] && return 0
        else [ "${SCREEN% *}" -lt "${SCREEN#* }" ] && return 0; fi
    done
    echo "FAIL: aborted, the screen is not $1 ('$SCREEN')"
    exit 1
}

# IDS_DIR defaults to the repo's handoffs/ (git-ignored), so the baseline never lands in the tree.
guard_start() {
    local base="${IDS_DIR:-$DEVICE_ROOT/handoffs}/guard-baseline"
    pull_db "$base" >/dev/null || { fail "guard_start: pulling the database failed"; return 1; }
    python -I "$DEVICE_ROOT/scripts/compare_user_rows.py" --baseline "$base" "${TEST_SHEETS[@]}" | tr -d '\r'
    [ "${PIPESTATUS[0]}" -eq 0 ] || { fail "guard_start: the baseline is not usable"; return 1; }
}
guard_end() {
    local base="${IDS_DIR:-$DEVICE_ROOT/handoffs}/guard-baseline" now rc
    [ -f "$base/violinsheet.db" ] || { fail "guard_end: no baseline (guard_start failed?)"; return 1; }
    now=$(pull_db) || { fail "guard_end: pulling the database failed"; return 1; }
    python -I "$DEVICE_ROOT/scripts/compare_user_rows.py" "$base" "$now" "${TEST_SHEETS[@]}" | tr -d '\r'; rc=${PIPESTATUS[0]}
    rm -rf "$now"
    if [ "$rc" -eq 0 ]; then ok "the user's rows are unchanged"; else fail "the user's rows changed or could not be read (exit $rc)"; return 1; fi
}
