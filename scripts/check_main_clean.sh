#!/usr/bin/env bash
# Checks that `main` contains no demo, adb or test-only code (plan.md section 0.2).
# Run it before every commit on main. It is expected to fail on demo/adb-bridge.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2

APP_ID="com.tharunsaiputta.lockedin"
MANIFEST="app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
DEBUG_MANIFEST="app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml"
KSP_OUT="app/build/generated/ksp/release"

failures=0
pass() { echo "ok    $1"; }
fail() {
    echo "FAIL  $1"
    [ -n "${2:-}" ] && printf '%s\n' "$2" | sed 's/^/        /'
    failures=$((failures + 1))
}
# check <description> <offending lines>: passes when there are none.
check() { if [ -z "$2" ]; then pass "$1"; else fail "$1" "$2"; fi; }

# --- Source tree -----------------------------------------------------------

gradle_files=$(find . \( -name build -o -name .git -o -name .gradle \) -prune -o -type f \
    \( -name '*.gradle' -o -name '*.gradle.kts' -o -name 'gradle.properties' -o -name '*.versions.toml' \) -print)

demo_dirs=""
for dir in bridge demo-hooks; do
    [ -e "$dir" ] && demo_dirs+="$dir/ exists"$'\n'
done
check "no bridge/ or demo-hooks/ directory" "${demo_dirs%$'\n'}"

# shellcheck disable=SC2086
check "no demo-hooks in Gradle files" "$(grep -nH 'demo-hooks' $gradle_files)"

# shellcheck disable=SC2086
check "no adb or bridge strings in sources" "$(grep -rnHIE --exclude-dir=build \
    'BridgeReceiver|StatusProvider|lockedin_bridge|am broadcast|content query' app core game $gradle_files)"

# --- Build output ----------------------------------------------------------

# Prints "<tag> <name> <permission>" for every exported component in the manifest $1.
exported_components() {
    awk '
        function attr(key,    m) {
            if (match($0, "android:" key "=\"[^\"]*\"")) {
                m = substr($0, RSTART, RLENGTH); gsub(/^[^"]*"|"$/, "", m); return m
            }
            return "-"
        }
        BEGIN { RS = ">" }
        /<(activity|activity-alias|service|receiver|provider)[ \t\r\n]/ && attr("exported") == "true" {
            match($0, /<(activity-alias|activity|service|receiver|provider)/)
            print substr($0, RSTART + 1, RLENGTH - 1), attr("name"), attr("permission")
        }' "$1"
}

# check_one_service <build type> <exported components>. Android allows one AppFunction service per app before API 37.
check_one_service() {
    local services
    services=$(grep 'android\.permission\.BIND_APP_FUNCTION_SERVICE$' <<< "$2")
    if [ "$services" = "service $APP_ID.appfunctions.GameAppFunctionService android.permission.BIND_APP_FUNCTION_SERVICE" ]; then
        pass "GameAppFunctionService is the only AppFunction service in $1"
    else
        fail "GameAppFunctionService is the only AppFunction service in $1" "${services:-found none}"
    fi
}

# Remove old outputs' influence: Gradle must succeed, or the checks below would read stale files.
if ! gradle_log=$(./gradlew --console=plain -q :app:processReleaseMainManifest :app:processDebugMainManifest \
    :app:kspReleaseKotlin 2>&1); then
    fail "manifests and AppFunction schema build" "$gradle_log"
elif [ ! -f "$MANIFEST" ] || [ ! -f "$DEBUG_MANIFEST" ]; then
    fail "merged manifests found" "missing: $MANIFEST or $DEBUG_MANIFEST"
else
    exported=$(exported_components "$MANIFEST")

    if ! grep -q "^activity $APP_ID.MainActivity " <<< "$exported"; then
        fail "launcher activity found in merged release manifest" "the manifest parser may be broken"
    fi

    check "only allowed components are exported in release" "$(grep -vE \
        -e "^activity ${APP_ID//./\\.}\.MainActivity -$" \
        -e '^service [^ ]+ android\.permission\.BIND_APP_FUNCTION_SERVICE$' \
        -e '^receiver androidx\.profileinstaller\.ProfileInstallReceiver android\.permission\.DUMP$' \
        <<< "$exported")"

    check_one_service release "$exported"
    check_one_service debug "$(exported_components "$DEBUG_MANIFEST")"

    # Function ids look like <package>.<Class>#<function>.
    ids=""
    [ -d "$KSP_OUT" ] && ids=$(grep -rhoE "[A-Za-z0-9_.]+#[A-Za-z0-9_]+" "$KSP_OUT" | sort -u)
    [ -n "$ids" ] || fail "AppFunctions found in release" "the search in $KSP_OUT may be broken"
    check "no test or debug AppFunctions in release" "$(grep -iE 'ping|test|debug' <<< "$ids")"
fi

echo
if [ "$failures" -eq 0 ]; then
    echo "main is clean"
else
    echo "$failures check(s) failed"
    exit 1
fi
