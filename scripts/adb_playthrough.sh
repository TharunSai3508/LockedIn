#!/usr/bin/env bash
# Plays a whole room with nothing but adb, following the solver's solution, and checks the app's answers on the way.
#
#   scripts/adb_playthrough.sh <seed> [lab|manor|spaceship] [easy|medium|hard] [--tap-allow]
#   scripts/adb_playthrough.sh classic [--tap-allow]
#
# Needs a debug build of the demo branch on a device with API 36.1 or newer. With more than one device connected, name
# one in ANDROID_SERIAL. The final escape waits until you tap Allow on the phone. --tap-allow taps it for you, on an
# emulator only.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2
export MSYS_NO_PATHCONV=1 # Keeps Git Bash from rewriting content:// and /sdcard paths.

APP="com.tharunsaiputta.lockedin"
SERVICE="$APP.appfunctions.BaseGameAppFunctionService"
APPROVAL_SECONDS=90
CALL_SECONDS=40 # Just above the 30 s after which the command itself gives up.

usage() { sed -n '4,5s/^# *//p' "$0" >&2; exit 2; }
fail() { echo "FAIL  $1" >&2; exit 1; }

tap_allow=false
words=()
for argument in "$@"; do
    case "$argument" in
        --tap-allow) tap_allow=true ;;
        -*) usage ;;
        *) words+=("$argument") ;;
    esac
done
[ "${#words[@]}" -ge 1 ] || usage
seed="${words[0]}"
venue="${words[1]:-lab}"
difficulty="${words[2]:-medium}"

ADB=$(command -v adb || ls "${ANDROID_HOME:-${LOCALAPPDATA:-}/Android/Sdk}"/platform-tools/adb{,.exe} 2>/dev/null | head -1)
[ -n "$ADB" ] || fail "adb not found: add platform-tools to PATH or set ANDROID_HOME"

# Runs one command line on the device. Input is closed, so that adb can't swallow this script's own.
device() { timeout "$CALL_SECONDS" "$ADB" shell "$1" < /dev/null | tr -d '\r'; }

# Quotes $1 for the shell on the device.
quoted() { printf "'%s'" "${1//\'/\'\\\'\'}"; }

# hook <action> [<extra> <value>]...: sends a command to the receiver and prints its answer.
hook() {
    local line reply
    line="am broadcast --include-stopped-packages -n $APP/.demo.BridgeReceiver -a $1"
    shift
    while [ $# -gt 0 ]; do line+=" --es $1 $(quoted "$2")"; shift 2; done
    reply=$(device "$line")
    grep -q 'result=-1' <<< "$reply" || fail "hook refused: $(tail -1 <<< "$reply")"
    sed -n 's/.*data="\(.*\)"$/\1/p' <<< "$reply"
}

status() { device "content query --uri content://$APP.demo/status" | sed -n 's/^Row: 0 json=//p'; }

# expect_status <text in the JSON>...
expect_status() {
    local json text
    json=$(status)
    for text in "$@"; do
        case "$json" in *"$text"*) ;; *) fail "status should contain $text but is: $json" ;; esac
    done
}

# Calls function $1 with the JSON $2. Prints the answer, and fails if the call did.
call() {
    device "cmd app_function execute-app-function --package $APP --function '$SERVICE#$1' --parameters $(quoted "$2") --brief-yaml"
}

is_enabled() { [ "$(device "cmd app_function is-enabled --package $APP --function '$SERVICE#$1'")" = true ]; }

# The names of a function's parameters, in order.
parameters_of() {
    case "$1" in
        inspect) echo "target" ;;
        pickUp) echo "item" ;;
        useItem) echo "item target" ;;
        combineItems) echo "first second" ;;
        operate) echo "target value" ;;
        enterCode) echo "code" ;;
        moveTo) echo "room" ;;
        answerRiddle) echo "answer" ;;
    esac
}

# Turns useItem("a", "b") into {"item":"a","target":"b"}. No name or answer in the game has a quote or comma in it.
json_of() {
    local function="${1%%(*}" rest names json="" i
    rest="${1#*(}"
    rest="${rest%)}"
    read -ra names <<< "$(parameters_of "$function")"
    local values=()
    [ -n "$rest" ] && IFS='|' read -ra values <<< "$(sed 's/", "/"|"/g' <<< "$rest")"
    [ "${#names[@]}" -eq "${#values[@]}" ] || fail "don't know the parameters of $1"
    for i in "${!names[@]}"; do json+="${json:+,}\"${names[$i]}\":${values[$i]}"; done
    echo "{$json}"
}

# Taps the text $1 on the screen. Fails if it isn't there.
tap_text() {
    local box
    device "uiautomator dump /sdcard/lockedin-ui.xml" > /dev/null
    box=$(device "cat /sdcard/lockedin-ui.xml; rm /sdcard/lockedin-ui.xml" |
        grep -oE "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$box" ] || return 1
    # shellcheck disable=SC2086
    set -- $box
    device "input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))"
}

# --- Get ready -------------------------------------------------------------------------------------------------------

"$ADB" get-state > /dev/null || fail "no device, or more than one (set ANDROID_SERIAL)"
if $tap_allow && [ "$(device 'getprop ro.boot.qemu')" != 1 ]; then
    fail "--tap-allow is for emulators only: on a phone, the person decides"
fi

if [ "$seed" = classic ]; then
    solution='inspect("painting")
pickUp("small key")
useItem("small key", "desk drawer")
pickUp("UV torch")
useItem("UV torch", "wall")
inspect("bookshelf")
enterCode("7419")
openDoor()
moveTo("the vault")
inspect("terminal")
answerRiddle("footsteps")
escape()'
    game=(game classic_lab)
else
    solution=$(./gradlew --console=plain -q :game:printRoom --args="$seed $venue $difficulty" | tr -d '\r' |
        sed -n '/^== Solution ==/,/^== Hints ==/s/^ *[0-9]*\. //p')
    game=(seed "$seed" venue "$venue" difficulty "$difficulty")
fi
[ "$(tail -1 <<< "$solution")" = "escape()" ] || fail "no solution for: ${words[*]}"
mapfile -t moves <<< "$solution"

# --- Play ------------------------------------------------------------------------------------------------------------

# With --tap-allow the app starts afresh, so that it is sure to show Home.
fresh=""
$tap_allow && fresh="-S"
device "am start -W $fresh -n $APP/.MainActivity" > /dev/null
hook HELLO agent "adb playthrough"
hook NEW_GAME "${game[@]}"
expect_status '"state":"playing"' '"mode":"watch"' '"score":100'
if $tap_allow; then
    tap_text "Continue" || fail "the new game isn't on Home"
else
    echo "...   On the phone, tap Continue on Home to watch"
fi

answer=$(call escape '{}') && fail "escape() worked at the very start"
echo "ok    escape() is locked at the start: $answer"
hook SAY text "Following the solver's solution, ${#moves[@]} moves."

for move in "${moves[@]}"; do
    function="${move%%(*}"
    case "$function" in openDoor | moveTo | answerRiddle | escape)
        is_enabled "$function" || fail "$function should be enabled by now"
        expect_status "\"$function\""
        ;;
    esac
    [ "$function" = escape ] && break
    answer=$(call "$function" "$(json_of "$move")") || fail "$move: $answer"
    echo "ok    $move"
done

answer=$(call escape '{}') && fail "escape() worked without the player's approval"
case "$answer" in *"Waiting for the player"*) ;; *) fail "escape(): $answer" ;; esac
expect_status '"state":"playing"'
if $tap_allow; then
    tap_text "Allow" || fail "no Allow button on the screen"
else
    echo "...   On the phone, tap Allow in the game"
fi

deadline=$((SECONDS + APPROVAL_SECONDS))
until answer=$(call escape '{}'); do
    case "$answer" in *"Waiting for the player"*) ;; *) fail "escape(): $answer" ;; esac
    [ "$SECONDS" -lt "$deadline" ] || fail "nobody tapped Allow within $APPROVAL_SECONDS seconds"
    sleep 2
done
echo "ok    escape(), after the player's approval"

expect_status '"state":"over"' '"outcome":"escaped"' '"score":100' '"runFile":"run-'
is_enabled escape && fail "escape should be disabled after the game"
echo "ok    $(status)"
echo "Escaped in $SECONDS seconds"
