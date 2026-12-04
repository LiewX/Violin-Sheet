INSTALL_STAMP="${DEVICE_LOCK%/.device-lock}/.install-stamp"
GRADLE_QUIET='^\[=|^$|SDK XML|strip the following'

package_update_time() { adb shell dumpsys package "$1" | tr -d '\r' | grep -m1 lastUpdateTime | sed 's/^ *lastUpdateTime=//'; }

install_if_changed() {
    local which=$1 names=() assemble=() n pkg task apk hash stamp now install=()
    case "$which" in app) names=(app) ;; test) names=(test) ;; both) names=(app test) ;; *) echo "usage: install_if_changed app|test|both" >&2; return 2 ;; esac
    for n in "${names[@]}"; do
        if [ "$n" = app ]; then assemble+=(:androidApp:assembleDebug); else assemble+=(:androidApp:assembleDebugAndroidTest); fi
    done
    ./gradlew "${assemble[@]}" -q --console=plain 2>&1 | grep -vE "$GRADLE_QUIET"
    [ "${PIPESTATUS[0]}" -eq 0 ] || { echo "build failed" >&2; return 1; }
    for n in "${names[@]}"; do
        if [ "$n" = app ]; then pkg=$APP; apk=androidApp/build/outputs/apk/debug/androidApp-debug.apk; task=:androidApp:installDebug
        else pkg=$APP.test; apk=androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk; task=:androidApp:installDebugAndroidTest; fi
        hash=$(sha256sum "$apk" | cut -d' ' -f1) || return 1
        now=$(package_update_time "$pkg")
        stamp=$(grep -m1 "^$n " "$INSTALL_STAMP" 2>/dev/null)
        if [ -n "$now" ] && [ "$stamp" = "$n $hash $now" ]; then echo "install: $n skipped (unchanged)"; continue; fi
        [ -f "$INSTALL_STAMP" ] && { grep -v "^$n " "$INSTALL_STAMP" >"$INSTALL_STAMP.tmp"; mv "$INSTALL_STAMP.tmp" "$INSTALL_STAMP"; }
        install+=("$n|$task|$hash|$pkg")
    done
    local item
    for item in "${install[@]}"; do
        IFS='|' read -r n task hash pkg <<<"$item"
        ./gradlew "$task" -q --console=plain 2>&1 | grep -vE "$GRADLE_QUIET"
        [ "${PIPESTATUS[0]}" -eq 0 ] || { echo "install: $n failed" >&2; return 1; }
        now=$(package_update_time "$pkg")
        [ -n "$now" ] || { echo "install: $n installed, but its update time is unreadable; no stamp" >&2; continue; }
        echo "$n $hash $now" >>"$INSTALL_STAMP"
        echo "install: $n installed"
    done
    return 0
}
