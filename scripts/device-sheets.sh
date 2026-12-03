# Sheet helpers for the tablet checks, sourced by device.sh (so `source scripts/device.sh` gives all of them).
# They use db_col, device_test_ok, ok and fail from device.sh.

# The test Sheets: every other Sheet is the user's and is guarded by guard_start/guard_end. The same three names are in
# androidApp/src/androidTest/.../DeleteStrokesDeviceTest.kt and DeleteCoversDeviceTest.kt (`testSheets`): change all together.
TEST_SHEETS=("Test Etude" "Test Spread" "Test Music")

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

# `clear_staff_spaces "<Sheet name>"`: drops the Sheet's cached staff spaces so its Pages are detected again.
# Returns non-zero unless the test passed.
clear_staff_spaces() {
    local id; id=$(sheet_id "$1") || return 1
    device_test_ok ClearStaffSpacesDeviceTest -e sheet "$id"
}

# Prints "id<TAB>name" for every Sheet that is not a test Sheet (names looked up now, so new user Sheets are included).
user_sheets() {
    local n list=""
    for n in "${TEST_SHEETS[@]}"; do list+="${list:+,}'${n//\'/\'\'}'"; done
    db_col "select id || char(9) || name from Sheet where name not in ($list) order by id"
}

# `guard_start`: saves $IDS_DIR/ids-<id>.txt (stroke ids) for every user Sheet, plus ids-manifest.txt (id TAB name).
# `guard_end` checks each still has the same ids. IDS_DIR defaults to handoffs/ (git-ignored), so nothing lands in the tree.
guard_start() {
    [ $# -eq 0 ] || { fail "guard_start takes no arguments now: it guards every Sheet that is not a test Sheet"; return 1; }
    local dir="${IDS_DIR:-handoffs}" sheets id name n count bad=0
    mkdir -p "$dir"; rm -f "$dir/ids-manifest.txt"
    # A test name on two Sheets would hide a user Sheet from the guard: refuse, as sheet_id does.
    for n in "${TEST_SHEETS[@]}"; do
        count=$(db_col "select count(*) from Sheet where name = '${n//\'/\'\'}'") || { fail "guard_start: reading the Sheets failed"; return 1; }
        [ "$count" -le 1 ] || { fail "guard_start: $count Sheets named '$n' (a test Sheet name): rename or delete the extra one"; return 1; }
    done
    sheets=$(user_sheets) || { fail "guard_start: reading the Sheets failed"; return 1; }
    printf '%s\n' "$sheets" | grep . >"$dir/ids-manifest.txt"
    while IFS=$'\t' read -r id name; do
        [ -n "$id" ] || continue
        rm -f "$dir/ids-$id.txt"
        ids_same "$dir/ids-$id.txt" "$id" >/dev/null || { fail "Sheet '$name': guard_start could not read ids"; bad=1; }
    done <"$dir/ids-manifest.txt"
    n=$(grep -c . "$dir/ids-manifest.txt")
    [ "$n" -gt 0 ] || { fail "guard_start: found no user Sheets to guard"; return 1; }
    echo "guarding $n user Sheets"
    return $bad
}
guard_end() {
    [ $# -eq 0 ] || { fail "guard_end takes no arguments now: it checks every Sheet saved by guard_start"; return 1; }
    local dir="${IDS_DIR:-handoffs}" now id name out
    [ -f "$dir/ids-manifest.txt" ] || { fail "guard_end: no manifest (guard_start failed?)"; return 1; }
    now=$(user_sheets) || { fail "guard_end: reading the Sheets failed"; return 1; }
    while IFS=$'\t' read -r id name; do
        [ -n "$id" ] || continue
        if ! grep -qxF "$id"$'\t'"$name" <<<"$now"; then fail "Sheet '$name': gone or renamed"; continue; fi
        [ -f "$dir/ids-$id.txt" ] || { fail "Sheet '$name': no saved ids (guard_start failed?)"; continue; }
        if out=$(ids_same "$dir/ids-$id.txt" "$id"); then ok "$name: $out"; else fail "$name: $out"; fi
    done <"$dir/ids-manifest.txt"
    while IFS=$'\t' read -r id name; do
        [ -n "$id" ] || continue
        grep -qxF "$id"$'\t'"$name" "$dir/ids-manifest.txt" || echo "note: new Sheet '$name' appeared since guard_start (not checked)"
    done <<<"$now"
}
