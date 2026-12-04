# Split out of device.sh to keep it under 300 lines; uses its adb, ui and testing_label.

# A cache older than ~1 s is ignored: a lookup after a wait with no adb call must see the new screen.
ui_cached() { if [ -n "$(find "$UI_CACHE" -newermt '-1 second' 2>/dev/null)" ]; then cat "$UI_CACHE"; else ui; fi; }

ui_clear() { rm -f "$UI_CACHE"; }

# The Icon node always reports enabled="true"; the IconButton line above holds the real value.
enabled_of() {
    local out
    out=$(ui_cached | re="content-desc=\"$1\"" awk '
        $0 ~ ENVIRON["re"] { if (prev ~ / clickable="true"/ && match(prev, / enabled="[a-z]+"/)) print substr(prev, RSTART + 10, RLENGTH - 11); exit }
        { prev = $0 }')
    [ -n "$out" ] && echo "$out"
}

shot_still() {
    testing_label false
    sleep 1
    shot "$1"
    local rc=$?
    testing_label true
    return $rc
}
