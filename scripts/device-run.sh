# A re-source in the same shell must keep the exit work already registered; a child bash starts its own.
if [ -z "${DEVICE_EXIT_SET:-}" ]; then
    DEVICE_EXIT_SET=1
    DEVICE_EXIT_CMDS=()
    DEVICE_EXIT_CODE=0
    on_exit() { DEVICE_EXIT_CMDS=("$1" "${DEVICE_EXIT_CMDS[@]}"); }
    mark_exit_failed() { [ "$DEVICE_EXIT_CODE" -ne 0 ] || DEVICE_EXIT_CODE=1; }
    run_on_exit() {
        DEVICE_EXIT_CODE=$?
        set +e
        trap '' INT TERM
        local cmd
        for cmd in "${DEVICE_EXIT_CMDS[@]}"; do eval "$cmd"; done
        exit "$DEVICE_EXIT_CODE"
    }
    trap run_on_exit EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM
fi

DEVICE_LOCK="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/handoffs/.device-lock"
if [ -z "${DEVICE_LOCK_OWNER:-}" ]; then
    mkdir -p "${DEVICE_LOCK%/*}"
    if ! mkdir "$DEVICE_LOCK" 2>/dev/null; then
        echo "FAIL: handoffs/.device-lock exists: another script runs, or one was killed. Stop and report."
        exit 1 # exit, not return: a script that ignores the source's status must not run on
    fi
    # Exported so a child bash or a device test helper that re-sources skips the lock instead of deadlocking on it.
    export DEVICE_LOCK_OWNER=$$
    echo $$ >"$DEVICE_LOCK/pid"
    on_exit '[ "$DEVICE_LOCK_OWNER" = "$$" ] && rm -f "$DEVICE_LOCK/pid" && rmdir "$DEVICE_LOCK"'
fi
DEVICE_ROOT=$(cygpath -m "${DEVICE_LOCK%/handoffs/.device-lock}")

density_override() {
    local out; out=$(adb shell wm density | tr -d '\r')
    grep -q '^Physical density: [0-9]' <<<"$out" || return 1
    grep -oE '^Override density: [0-9]+' <<<"$out" | grep -oE '[0-9]+$' || echo none
}

put_back_density() {
    local now; now=$(density_override) || { fail "put back: could not read the density"; return 1; }
    [ "$now" = "$1" ] && return 0
    if [ "$1" = none ]; then adb shell wm density reset; else adb shell wm density "$1"; fi
}

check_time_line() {
    [ -f "$0" ] || return 0
    printf '%s  %ss  exit %s  %s\n' "$(basename "$0")" $((SECONDS - CHECK_START)) "$DEVICE_EXIT_CODE" "$(date '+%Y-%m-%d %H:%M:%S')" >>"$(dirname "$0")/times.txt"
}

wake_screen() {
    local i
    adb shell input keyevent KEYCODE_WAKEUP
    adb shell wm dismiss-keyguard
    for i in 1 2 3 4 5 6; do
        adb shell dumpsys window | grep -q 'isKeyguardShowing=false' && return 0
        sleep 0.5
    done
    fail "lock screen still showing (a PIN set again?): stop and report"
    return 1
}

begin_check() {
    local acc rot density
    [ "$DEVICE_LOCK_OWNER" = "$$" ] || { echo "FAIL: begin_check in a child shell would overwrite the owner's guard baseline"; exit 1; }
    CHECK_START=$SECONDS
    on_exit check_time_line
    on_exit 'rm -f "$UI_CACHE" "$UI_CACHE.tmp"'
    wake_screen || exit 1
    guard_start || exit 1
    acc=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
    rot=$(adb shell settings get system user_rotation | tr -d '\r')
    [[ "$acc" =~ ^[01]$ && "$rot" =~ ^[0-3]$ ]] || { fail "begin_check: rotation settings unreadable ('$acc' '$rot')"; exit 1; }
    density=$(density_override) || { fail "begin_check: could not read the density"; exit 1; }
    on_exit 'guard_end || mark_exit_failed'
    on_exit 'testing_label false'
    on_exit "put_back_density $density"
    on_exit "adb shell settings put system user_rotation $rot; adb shell settings put system accelerometer_rotation $acc"
}
