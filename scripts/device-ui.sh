# Split out of device.sh to keep it under 300 lines; uses its adb, ui and testing_label.

# A cache older than ~1 s is ignored: a lookup after a wait with no adb call must see the new screen.
ui_cached() { if [ -n "$(find "$UI_CACHE" -newermt '-1 second' 2>/dev/null)" ]; then cat "$UI_CACHE"; else ui; fi; }

ui_clear() { rm -f "$UI_CACHE"; }

# The Icon node always reports enabled="true"; the IconButton line above holds the real value.
enabled_of() {
    local out
    out=$(ui_cached | re="content-desc=\"$1\"" awk '
        $0 ~ ENVIRON["re"] {
            line = ($0 ~ / clickable="true"/) ? $0 : (($0 ~ / checkable="true"/) ? "" : prev)
            if (line ~ / clickable="true"/ && match(line, / enabled="[a-z]+"/)) print substr(line, RSTART + 10, RLENGTH - 11)
            exit
        }
        { prev = $0 }')
    [ -n "$out" ] && echo "$out"
}

select_tool() {
    case "$1" in Pen|Highlighter|Symbol|Cover|Text|Eraser|Lasso) ;; *) echo "usage: select_tool Pen|Highlighter|Symbol|Cover|Text|Eraser|Lasso" >&2; return 2 ;; esac
    try_tap_text "$1" 1 || return 1
    ui_clear
    selected | grep -qxF "$1" || { echo "select_tool: $1 not selected" >&2; return 1; }
}

slot_swipe() {
    case "$1" in left|right) ;; *) echo "usage: slot_swipe left|right" >&2; return 2 ;; esac
    local b x1 y1 x2 y2 cx cy d
    # the toolbar is the lowest scrollable row; a size-preset row or pager sits higher
    b=$(ui | grep 'scrollable="true"' | grep 'class="android.widget.HorizontalScrollView"' |
        while read -r l; do echo "$l" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | paste -sd' '; done |
        awk 'NF==4' | sort -k2,2n | tail -1)
    [ -n "$b" ] || { echo "slot_swipe: no slot node found" >&2; return 1; }
    read -r x1 y1 x2 y2 <<<"$b"
    cx=$(((x1 + x2) / 2)); cy=$(((y1 + y2) / 2)); d=$(((x2 - x1) * 2 / 5))
    if [ "$1" = left ]; then adb shell input touchscreen swipe $cx $cy $((cx - d)) $cy 100
    else adb shell input touchscreen swipe $cx $cy $((cx + d)) $cy 100; fi
}

wait_for_desc() {
    local end=$((SECONDS + ${2:-5}))
    while :; do
        ui >/dev/null 2>&1 && grep -qE "content-desc=\"$1\"" "$UI_CACHE" && return 0
        [ $SECONDS -lt $end ] || break
        sleep 0.2
    done
    echo "wait_for_desc: no node '$1' within ${2:-5}s" >&2
    return 1
}

wait_gone_desc() {
    local end=$((SECONDS + 5))
    while :; do
        ui >/dev/null 2>&1 && ! grep -qE "content-desc=\"$1\"" "$UI_CACHE" && return 0
        [ $SECONDS -lt $end ] || return 1
        sleep 0.2
    done
}

pick_symbol_group() {
    case "$1" in Fingering|Articulation|Bowing|Dynamic|Slur|Hairpin) ;; *) echo "usage: pick_symbol_group Fingering|Articulation|Bowing|Dynamic|Slur|Hairpin" >&2; return 2 ;; esac
    try_tap_text "Choose Symbol group" 0 || return 1
    wait_for_desc "$1 group" || return 1
    try_tap_text "$1 group" 0 || return 1
    # the slot shows the group only as an icon: the closed panel is the only proof
    wait_gone_desc "$1 group" || { echo "pick_symbol_group: panel did not close" >&2; return 1; }
}

shot_still() {
    testing_label false
    sleep 1
    shot "$1"
    local rc=$?
    testing_label true
    return $rc
}
