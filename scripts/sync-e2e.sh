#!/usr/bin/env bash
# End-to-end trials of the synchronisation between the test Pixel 7 and the Linux app (sous-étapes
# 07 and 18). Replayable: a trial data folder for the computer, test notes on the phone.
#
#   scripts/sync-e2e.sh [--build] [--keep] [--usb] [--window] [--big-files] [scenario…]
#
#   --build   builds and installs the debug build on the phone, and the computer's launcher, before
#             the trials
#   --keep    leaves the Linux app running and the phone paired at the end (to look by hand)
#   --usb     the phone reaches the Linux app through the cable (adb reverse) instead of Wi-Fi: the
#             trials no longer depend on the quality of the network (a hotspot can be very slow or
#             drop, see sous-étape 07b). Port 47300 by default: no ufw rule, no conflict with a
#             Linux app already running on 47231. The phone must stay connected to a Wi-Fi network
#             (Notes does not look for the computer without a local network), any one. The devices
#             are separated ("conflit", "coupure" scenarios) by removing the cable's forwarding.
#   --window  the Linux app runs as on the desktop (sous-étape 16): launched with its system tray,
#             its window opened (without taking the keyboard) then closed before the trials; the
#             trials thus check the sync of the app left in the background, window closed. The app
#             is then on a private D-Bus bus, never the session one: a fake Plasma (system tray)
#             and a fake notification server (scripts/e2e-desktop/) stand in for the desktop
#             there; the "rappels" scenario checks the computer's notification there
#   --big-files  on Wi-Fi, also runs the scenarios that send a big file ("app-tuee", "coupure",
#             "document-20-pages"): skipped otherwise, a network that loses packets makes them very
#             long ("document-20-pages" named on the command line is always run)
#   scenarios (all by default, in this order):
#     appairage creation modification suppression listes deplacement conflit simultane etiquettes
#     pieces-jointes fichier audio documents document-retravail corbeille masquees editeur ouverte sauvegarde
#     rappels arriere-plan reouverture periodique app-tuee coupure document-20-pages notifications
#   (documents, archive/document-scanning: a document scanned on the phone and a document imported
#   on the computer, with the files of their pages and the recognised text; a page reworked on the
#   computer, "OCR to redo", read again by the phone; pages changed on both sides, devices
#   separated. document-retravail (sous-étape 19): a phone page redone by the computer from its
#   photo ("Detect", grey, rotated), its text read again by the phone's background OCR, found on
#   both sides; order and deletion on the computer. document-20-pages: the sync time of a 20-page
#   document, in each direction)
#   (audio, sous-étape 12: a recording made by the Linux app, its microphone replaced by a
#   synthetic sound, played by Android's player; a recording made by the phone's encoder, without
#   a microphone either, played by the Linux app's decoder)
#
# The phone is driven by adb, without touching the screen: the SyncDebugReceiver receiver of the
# debug builds does what a user would do in the app (create, edit, delete…). The computer is driven
# through the `--control` commands of the app launched without a window.
#
# Prerequisites: Pixel 7 plugged in (never the Pixel 9a), same Wi-Fi as the laptop, ports 47231/tcp
# and 5353/udp open in ufw (except --usb), Network permission of Notes granted on the phone (the
# script grants it through adb). Exit code: 0 if everything passes, 1 otherwise.
#
# Variables: PIXEL7_SERIAL and PIXEL9A_SERIAL (serial numbers of the test Pixel 7 and of the Pixel 9a, both
# required), ANDROID_SERIAL (the Pixel 7 by default), NOTES_E2E_DIR (the computer's trial data folder),
# NOTES_E2E_PORT (port of the Linux app: 47231 by default, 47300 with --usb), WIFI_IFACE (Wi-Fi interface of
# the laptop: the first wl* one by default).
#
# On a "metered" Wi-Fi (hotspot), the phone's background tasks do not run: the end of the
# "arriere-plan" scenario (edit with the app closed) then fails, this is expected.
#
# The phone keeps its other pairings (the user's one): only the trial computer is paired and then
# forgotten by the script.
set -uo pipefail

# Serial numbers of the phones: environment variables (see CLAUDE.local.md), never written in the repository
if [ -z "${PIXEL7_SERIAL:-}" ] || [ -z "${PIXEL9A_SERIAL:-}" ]; then
    echo "PIXEL7_SERIAL et PIXEL9A_SERIAL doivent être définis (numéros de série du Pixel 7 de test et du Pixel 9a," >&2
    echo "jamais visé ; voir CLAUDE.local.md)." >&2
    exit 2
fi
SERIAL=${ANDROID_SERIAL:-$PIXEL7_SERIAL}
FORBIDDEN=$PIXEL9A_SERIAL # Personal Pixel 9a: never
PACKAGE=com.klaver.notes
RECEIVER=$PACKAGE/.debug.SyncDebugReceiver
DATA=${NOTES_E2E_DIR:-/tmp/notes-sync-e2e}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LAUNCHER=$ROOT/desktop/build/launcher/notes-desktop
export JAVA_HOME=${JAVA_HOME:-$HOME/android-studio/jbr}
WIFI_IFACE=${WIFI_IFACE:-$(ls /sys/class/net 2>/dev/null | grep -m1 '^wl')}

BUILD=0
KEEP=0
USB=0
WINDOW=0
BIG_FILES=0
SCENARIOS=()
for arg in "$@"; do
    case $arg in
    --build) BUILD=1 ;;
    --keep) KEEP=1 ;;
    --usb) USB=1 ;;
    --window) WINDOW=1 ;;
    --big-files) BIG_FILES=1 ;;
    *) SCENARIOS+=("$arg") ;;
    esac
done
# Scenarios named on the command line: run even if they send big files
EXPLICIT=0
[ ${#SCENARIOS[@]} -gt 0 ] && EXPLICIT=1
[ ${#SCENARIOS[@]} -gt 0 ] || SCENARIOS=(appairage creation modification suppression listes
    deplacement conflit simultane etiquettes pieces-jointes fichier audio documents document-retravail corbeille masquees editeur
    ouverte sauvegarde rappels arriere-plan reouverture periodique app-tuee coupure
    document-20-pages notifications)

[ "$SERIAL" != "$FORBIDDEN" ] || { echo "Jamais le Pixel 9a" >&2; exit 2; }
adb -s "$SERIAL" get-state >/dev/null 2>&1 || { echo "Téléphone $SERIAL non branché" >&2; exit 2; }
MODEL=$(adb -s "$SERIAL" shell getprop ro.product.model | tr -d '\r')
[ "$MODEL" = "Pixel 7" ] || { echo "Le téléphone $SERIAL est un « $MODEL », pas le Pixel 7 de test" >&2; exit 2; }

PASSED=0
FAILED=0
pass() { PASSED=$((PASSED + 1)); echo "  ok    $*"; }
fail() { FAILED=$((FAILED + 1)); echo "  ÉCHEC $*"; }
step() { echo; echo "== $* =="; }

# --- Phone ---

# phone <command> [key value]…: runs a command of the debug receiver, returns its JSON reply
phone() {
    local command=$1
    shift
    # One tag per call (the function often runs in a subshell): the reply read is its own
    local tag
    tag="t$$-$(date +%s%N)"
    local extras=""
    while [ $# -gt 0 ]; do
        extras+=" --es $1 '${2//\'/}'"
        shift 2
    done
    adb -s "$SERIAL" shell "am broadcast -n $RECEIVER -a $PACKAGE.debug.SYNC --es do $command --es tag $tag$extras" >/dev/null
    local result=""
    for _ in $(seq 1 600); do
        result=$(adb -s "$SERIAL" shell "run-as $PACKAGE cat files/sync-debug/result.json 2>/dev/null" | tr -d '\r')
        if [ "$(jq -r '.tag // empty' <<<"$result" 2>/dev/null)" = "$tag" ]; then
            echo "$result"
            return 0
        fi
        sleep 0.2
    done
    echo '{"ok":false,"error":"pas de réponse du téléphone"}'
    return 1
}
# The note alone (the receiver's "note"), empty if the phone does not have it: a full dump takes 6 s
# on the test Pixel 7 (26 documents), more than most checks wait for (22b, L4)
phone_note() { phone note id "$1" | jq -c '.note // empty'; }
# Opens Notes on the "Archived" screen (empty during the trials): the touch screen of the test
# Pixel 7 sends ghost taps, always at the same place, which would open a note of the list (a note
# that an editor changes is held: the sync does not rewrite it, which would skew the trials)
ARCHIVED=$(grep -h "^int id Archived " "$ROOT"/android/build/intermediates/runtime_symbol_list/debug/*/R.txt 2>/dev/null | awk '{print $4}' | head -1)
phone_open() {
    local extra=""
    [ -n "$ARCHIVED" ] && extra="--ei notallyx.intent.extra.FRAGMENT_TO_OPEN $((ARCHIVED))"
    adb -s "$SERIAL" shell "am start -n $PACKAGE/.presentation.activity.main.MainActivity $extra" >/dev/null 2>&1
}
phone_home() { adb -s "$SERIAL" shell input keyevent KEYCODE_HOME; }
phone_wifi() { adb -s "$SERIAL" shell "svc wifi $1"; }

# --- Computer ---

pc() { "$LAUNCHER" --data-dir "$DATA" --control "$*" 2>/dev/null; }
pc_ok() { pc "$@" | sed '1{/^ok$/d}'; }
pc_note() { pc_ok "note get $1"; }
pc_status() { pc_ok status; }

# wait_for <seconds> <description> <command…>: waits until the command succeeds
wait_for() {
    local seconds=$1 what=$2
    shift 2
    local start=$SECONDS
    while ! "$@" >/dev/null 2>&1; do
        if [ $((SECONDS - start)) -ge "$seconds" ]; then
            fail "$what (rien après $seconds s)"
            return 1
        fi
        sleep 0.3
    done
    pass "$what ($((SECONDS - start)) s)"
}
pc_has() { [ "$(pc_note "$1" | jq -r "$2")" = "$3" ]; }
# pc_change <id> <jq filter>: the computer's note changed by the filter, saved (like its window)
pc_change() {
    local note
    note=$(pc_note "$1" | jq -c "$2") || return 1
    pc "note update $1 $note" | grep -q '^ok'
}
pc_lacks() { ! pc "note get $1" | grep -q '^ok'; }
phone_has() { [ "$(phone_note "$1" | jq -r "$2")" = "$3" ]; }
phone_lacks() { [ -z "$(phone_note "$1")" ]; }
# State of the trial computer as seen from the phone (which can have other paired devices)
phone_device() { phone status | jq -c --arg id "$PC_ID" '.devices[] | select(.id == $id)'; }
# The items of a list, as lines: ">" subtask, "[x] " checked (like `phone create list`)
items_lines() { jq -r '[.items[] | (if .isChild then ">" else "" end) + (if .checked then "[x] " else "" end) + .body] | join("\n")'; }
pc_items() { [ "$(pc_note "$1" | items_lines)" = "$2" ]; }
phone_items() { [ "$(phone_note "$1" | items_lines)" = "$2" ]; }
pc_count() { pc_ok "data status" | jq -r .notes; }
phone_count() { phone dump | jq '.notes | length'; }
not_connected() { [ "$(pc_status | jq -r '.devices[0].connected')" = false ]; }
# Separates the devices, then brings them back together. On Wi-Fi: the phone's Wi-Fi turned off.
# Through the cable: the forwarding is removed and the adb link redone (removing the forwarding
# alone leaves the channel open)
link_cut() {
    if [ $USB = 1 ]; then
        adb -s "$SERIAL" reverse --remove "tcp:$PORT" >/dev/null 2>&1
        adb -s "$SERIAL" reconnect >/dev/null 2>&1
        adb -s "$SERIAL" wait-for-device
    else phone_wifi disable; fi
}
link_restore() {
    if [ $USB = 1 ]; then
        adb -s "$SERIAL" wait-for-device
        adb -s "$SERIAL" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null
    else phone_wifi enable; fi
}
both_settled() {
    [ "$(pc_status | jq -r '.devices[0].upToDate')" = true ] &&
        [ "$(phone_device | jq -r .upToDate)" = true ]
}

# --- Preparation ---

if [ $BUILD = 1 ]; then
    step "Compilation et installation"
    (cd "$ROOT" && ./gradlew -q assembleDebug :desktop:launcher) || exit 2
    adb -s "$SERIAL" install -r "$ROOT"/android/build/outputs/apk/debug/*.apk >/dev/null || exit 2
fi
[ -x "$LAUNCHER" ] || { echo "Lanceur absent : ./gradlew :desktop:launcher (ou --build)" >&2; exit 2; }
adb -s "$SERIAL" shell pm grant $PACKAGE android.permission.INTERNET 2>/dev/null
adb -s "$SERIAL" shell pm grant $PACKAGE android.permission.ACCESS_LOCAL_NETWORK 2>/dev/null
adb -s "$SERIAL" shell pm grant $PACKAGE android.permission.NEARBY_WIFI_DEVICES 2>/dev/null

if [ $USB = 1 ]; then
    # Through the cable: the phone's port is forwarded to the Linux app's one, on the laptop
    PORT=${NOTES_E2E_PORT:-47300}
    HOST_IP=127.0.0.1
    PC_OPTIONS=(--sync-port "$PORT" --no-discovery)
    adb -s "$SERIAL" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null || { echo "adb reverse impossible" >&2; exit 2; }
else
    PORT=${NOTES_E2E_PORT:-47231}
    HOST_IP=$(ip -4 -o addr show "$WIFI_IFACE" 2>/dev/null | awk '{print $4}' | cut -d/ -f1)
    [ -n "$HOST_IP" ] || { echo "Pas d'adresse Wi-Fi sur le laptop ($WIFI_IFACE)" >&2; exit 2; }
    PC_OPTIONS=(--sync-port "$PORT")
fi

# Never the user's configuration (startup with the session…)
export XDG_CONFIG_HOME=$DATA.files/config

# --- Trial desktop (--window): private D-Bus bus, fake Plasma, fake notification server ---

DESKTOP=$ROOT/scripts/e2e-desktop
NOTIFICATIONS_LOG=$DATA.files/notifications.jsonl
FAKE_PIDS=()
start_fake_desktop() {
    mkdir -p "$DATA.files"
    cat >"$DATA.files/bus.conf" <<'CONF'
<!DOCTYPE busconfig PUBLIC "-//freedesktop//DTD D-Bus Bus Configuration 1.0//EN"
 "http://www.freedesktop.org/standards/dbus/1.0/busconfig.dtd">
<busconfig>
  <type>session</type>
  <listen>unix:tmpdir=/tmp</listen>
  <policy context="default">
    <allow send_destination="*" eavesdrop="true"/>
    <allow eavesdrop="true"/>
    <allow own="*"/>
  </policy>
</busconfig>
CONF
    dbus-daemon --config-file="$DATA.files/bus.conf" --nofork --print-address=3 3>"$DATA.files/bus.addr" &
    FAKE_PIDS+=($!)
    for _ in $(seq 1 50); do
        [ -s "$DATA.files/bus.addr" ] && break
        sleep 0.1
    done
    BUS=$(head -1 "$DATA.files/bus.addr")
    [ -n "$BUS" ] || { echo "Bus D-Bus privé impossible à lancer" >&2; exit 2; }
    python3 -I "$DESKTOP/fake_plasma.py" "$BUS" "$DATA.files/plasma.jsonl" 30 >/dev/null 2>&1 &
    FAKE_PIDS+=($!)
    python3 -I "$DESKTOP/fake_notifications.py" "$BUS" "$NOTIFICATIONS_LOG" >/dev/null 2>&1 &
    FAKE_PIDS+=($!)
    for _ in $(seq 1 50); do
        grep -qs ready "$NOTIFICATIONS_LOG" && grep -qs ready "$DATA.files/plasma.jsonl" && break
        sleep 0.1
    done
    # The Linux app, and only it, talks to this bus
    export DBUS_SESSION_BUS_ADDRESS=$BUS
    echo "  bus D-Bus privé, faux Plasma et faux serveur de notifications"
}
stop_fake_desktop() {
    [ ${#FAKE_PIDS[@]} -gt 0 ] || return 0
    # The fakes first, the bus afterwards
    for ((i = ${#FAKE_PIDS[@]} - 1; i >= 0; i--)); do
        kill -TERM "${FAKE_PIDS[$i]}" 2>/dev/null
        wait "${FAKE_PIDS[$i]}" 2>/dev/null
    done
    FAKE_PIDS=()
}

PC_PID=""
start_pc() {
    local mode=--headless
    if [ $WINDOW = 1 ]; then
        mode=--background
        start_fake_desktop
    fi
    mkdir -p "$XDG_CONFIG_HOME"
    # --trial: trial folder, where the trial commands of --control are accepted (sous-étape 23)
    "$LAUNCHER" $mode --data-dir "$DATA" --trial "${PC_OPTIONS[@]}" >"$DATA.log" 2>&1 &
    PC_PID=$!
    for _ in $(seq 1 100); do
        pc status >/dev/null && break
        sleep 0.2
    done
    pc status >/dev/null || { echo "L'app PC ne démarre pas (voir $DATA.log)" >&2; exit 2; }
    [ $WINDOW = 1 ] || return 0
    # The window opened then closed: the app stays in the system tray, the sync goes on
    pc "window show-unfocused" >/dev/null
    for _ in $(seq 1 100); do
        [ "$(pc_ok "window status" | jq -r .window)" = true ] && break
        sleep 0.2
    done
    pc "window close" >/dev/null
    local window
    for _ in $(seq 1 50); do
        window=$(pc_ok "window status")
        [ "$(jq -r .window <<<"$window")" = false ] && break
        sleep 0.2
    done
    sleep 1
    if [ "$(jq -r .window <<<"$window")" = false ] && [ "$(jq -r .tray <<<"$window")" = true ] &&
        kill -0 "$PC_PID" 2>/dev/null; then
        echo "  fenêtre ouverte puis fermée : l'app reste lancée, dans la barre système"
    else
        echo "L'app PC ne reste pas en fond après la fermeture de sa fenêtre : $window" >&2
        exit 2
    fi
}
stop_pc() {
    if [ -n "$PC_PID" ]; then
        # Like "Quit" in the system tray (without a window: SIGTERM)
        if [ $WINDOW = 1 ]; then pc quit >/dev/null; else kill -TERM "$PC_PID" 2>/dev/null; fi
        wait "$PC_PID" 2>/dev/null
    fi
    PC_PID=""
}
cleanup() {
    [ -n "${STAY_ON:-}" ] && adb -s "$SERIAL" shell settings put global stay_on_while_plugged_in "$STAY_ON"
    if [ $KEEP = 0 ]; then
        # The notes made by this run are deleted from the phone (with their files); the ones from
        # before stay
        if [ -n "${INITIAL_IDS:-}" ]; then
            local id
            for id in $(phone dump | jq -r --argjson keep "$INITIAL_IDS" '[.notes[].id] - $keep | .[]'); do
                phone delete id "$id" >/dev/null
            done
        fi
        # The trial computer only: the phone's other pairings stay
        [ -n "${PC_ID:-}" ] && phone unpair id "$PC_ID" >/dev/null 2>&1
        stop_pc
        rm -rf "$DATA" "$DATA.log" "$DATA.files"
        [ $USB = 1 ] && adb -s "$SERIAL" reverse --remove "tcp:$PORT" >/dev/null 2>&1
        stop_fake_desktop
    else
        echo "App PC laissée lancée (pid $PC_PID, dossier $DATA) ; arrêt : kill -TERM $PC_PID"
    fi
}
trap cleanup EXIT

step "Démarrage"
# The screen stays on during the trials (set back as before at the end)
STAY_ON=$(adb -s "$SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')
adb -s "$SERIAL" shell svc power stayon usb
adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP
# Locked screen (simple swipe on the test phone): Notes would open behind it, without being in the
# foreground, and the system would freeze its process after a few seconds
adb -s "$SERIAL" shell wm dismiss-keyguard
phone_wifi enable
if pc status >/dev/null; then
    PC_PID=$(pgrep -f -- "[M]ainKt --(headless|background) --data-dir $DATA" | head -1)
    echo "  app PC déjà lancée sur $DATA (pid $PC_PID)"
else
    rm -rf "$DATA" "$DATA.files"
    mkdir -p "$DATA.files"
    start_pc
fi
mkdir -p "$DATA.files"
PC_ID=$(pc_status | jq -r .id)
echo "  PC $HOST_IP:$PORT ($PC_ID), téléphone $SERIAL$([ $USB = 1 ] && echo ", par le câble (adb reverse)")"
# (the output is read in full before searching it: with pipefail, "grep -q", which stops at the
# first match, would make the previous command fail)
phone_front() {
    local activities
    activities=$(adb -s "$SERIAL" shell dumpsys activity activities | tr -d '\r')
    grep -q "topResumedActivity=.*$PACKAGE/" <<<"$activities"
}
for _ in $(seq 1 10); do
    phone_open
    sleep 2
    phone_front && break
done
phone_front || { echo "Notes n'est pas au premier plan sur le téléphone (écran verrouillé ?)" >&2; exit 2; }
# Without Wi-Fi, Notes does not look for the computer, even through the cable: stop right away,
# rather than letting each check wait for its timeout (three quarters of an hour for the documents).
# The phone never joins by itself a saved network whose "Auto-connect" is turned off
phone_on_wifi() { [ -n "$(adb -s "$SERIAL" shell ip -4 -o addr show wlan0 2>/dev/null)" ]; }
for _ in $(seq 1 30); do
    phone_on_wifi && break
    sleep 1
done
phone_on_wifi || {
    echo "Le téléphone n'est connecté à aucun Wi-Fi : le connecter au réseau du laptop (réglages Wi-Fi du" >&2
    echo "téléphone, « Connexion automatique » activée pour ce réseau, que des scénarios coupent puis rallument)" >&2
    exit 2
}
# The phone's notes before the trials (kept at the end, the others deleted)
# (only from a complete reply of the phone: without it, nothing is deleted at the end)
INITIAL_IDS=$(phone dump | jq -ce 'select(.ok == true and (.notes | type) == "array") | [.notes[].id]') || INITIAL_IDS=""
echo "  ${INITIAL_IDS:+$(jq length <<<"$INITIAL_IDS") notes sur le téléphone avant les essais (gardées)}"

# --- Scenarios ---

scenario_appairage() {
    step "Appairage"
    if [ -n "$(phone_device)" ] && [ "$(pc_status | jq '.devices | length')" = 1 ]; then
        pass "déjà appairés"
    else
        pc "pairing open" >/dev/null
        phone pair host "$HOST_IP" port "$PORT" >"$DATA.files/pair.json" &
        local pairing=$!
        local code=""
        for _ in $(seq 1 100); do
            code=$(pc_status | jq -r '.pairing.code // empty')
            [ -n "$code" ] && break
            sleep 0.2
        done
        [ -n "$code" ] && pc "pairing accept $code" >/dev/null
        wait $pairing
        pc "pairing close" >/dev/null
        if [ "$(jq -r .ok "$DATA.files/pair.json")" = true ]; then pass "appairés (code $code)"; else
            fail "appairage : $(cat "$DATA.files/pair.json")"
            PAIRING_FAILED=1
            return 1
        fi
    fi
    phone_open
    # The first sync sends everything the phone already has (notes and files of earlier trials)
    wait_for 180 "canal ouvert et à jour des deux côtés" both_settled
}

scenario_creation() {
    step "Création (Notes ouverte : en direct)"
    phone_open
    local id
    id=$(phone create title "Créée sur le téléphone" body "ligne un" | jq -r .id)
    wait_for 5 "note du téléphone arrivée sur le PC" pc_has "$id" .title "Créée sur le téléphone"
    PC_NOTE=$(pc_ok 'note create {"title":"Créée sur le PC","body":"ligne un","timestamp":1,"modifiedTimestamp":1}')
    wait_for 5 "note du PC arrivée sur le téléphone" phone_has "$PC_NOTE" .title "Créée sur le PC"
    PHONE_NOTE=$id
}

scenario_modification() {
    step "Modification (en direct, dans les deux sens)"
    phone append id "$PHONE_NOTE" body "ajoutée sur le téléphone" >/dev/null
    wait_for 5 "modification du téléphone sur le PC" pc_has "$PHONE_NOTE" .body $'ligne un\najoutée sur le téléphone'
    pc "note update $PC_NOTE $(jq -cn '{title:"Créée sur le PC",body:"ligne un\najoutée sur le PC",timestamp:1,modifiedTimestamp:2}')" >/dev/null
    wait_for 5 "modification du PC sur le téléphone" phone_has "$PC_NOTE" .body $'ligne un\najoutée sur le PC'
}

scenario_suppression() {
    step "Suppression (corbeille, puis définitive)"
    local id
    id=$(phone create title "À supprimer" body "bientôt" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .title "À supprimer"
    phone bin id "$id" >/dev/null
    wait_for 5 "mise à la corbeille sur le téléphone vue sur le PC" pc_has "$id" .folder DELETED
    pc "note delete $id" >/dev/null
    wait_for 5 "suppression définitive sur le PC appliquée au téléphone" phone_lacks "$id"
    id=$(pc_ok 'note create {"title":"À supprimer côté PC"}')
    wait_for 5 "note du PC arrivée sur le téléphone" phone_has "$id" .title "À supprimer côté PC"
    phone delete id "$id" >/dev/null
    wait_for 5 "suppression définitive sur le téléphone appliquée au PC" pc_lacks "$id"
}

scenario_listes() {
    step "Listes (sous-tâches, coches, ordre, dans les deux sens)"
    phone_open
    local id expected
    id=$(phone create list true title "Liste du téléphone" body $'Pain\n>Complet\n>[x] Seigle\nLait' | jq -r .id)
    wait_for 5 "liste du téléphone sur le PC (sous-tâches, coche)" pc_items "$id" $'Pain\n>Complet\n>[x] Seigle\nLait'
    # The computer checks a subtask, adds a subtask to "Lait" and moves "Lait" to the top
    pc_change "$id" '.items = [{body:"Lait"},{body:"Beurre",isChild:true}] + [.items[0], (.items[1] | .checked = true | .checkedTimestamp = 7), .items[2]] | .modifiedTimestamp = 7'
    expected=$'Lait\n>Beurre\nPain\n>[x] Complet\n>[x] Seigle'
    wait_for 5 "liste changée sur le PC : même ordre, sous-tâches, coches sur le téléphone" phone_items "$id" "$expected"
    # The phone unchecks, adds an item and takes "Beurre" out of its parent item
    expected=$'Lait\nBeurre\nPain\n>Complet\n>[x] Seigle\nŒufs'
    phone update id "$id" items "$expected" >/dev/null
    wait_for 5 "liste changée sur le téléphone, la même sur le PC" pc_items "$id" "$expected"
    local pc_list
    pc_list=$(pc_ok "note create $(jq -cn '{type:"LIST",title:"Liste du PC",items:[{body:"Un"},{body:"Un point un",isChild:true},{body:"Deux",checked:true,checkedTimestamp:3}],timestamp:3,modifiedTimestamp:3}')")
    wait_for 5 "liste du PC sur le téléphone" phone_items "$pc_list" $'Un\n>Un point un\n[x] Deux'
    pc "note delete $id" >/dev/null
    wait_for 5 "liste supprimée sur le PC, supprimée sur le téléphone" phone_lacks "$id"
    phone delete id "$pc_list" >/dev/null
    wait_for 5 "liste supprimée sur le téléphone, supprimée sur le PC" pc_lacks "$pc_list"
}

scenario_deplacement() {
    step "Déplacements (archives, épinglage, dans les deux sens)"
    phone_open
    local id
    id=$(phone create title "À déplacer" body "archives puis retour" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .title "À déplacer"
    phone update id "$id" folder ARCHIVED >/dev/null
    wait_for 5 "archivée sur le téléphone, archivée sur le PC" pc_has "$id" .folder ARCHIVED
    pc_change "$id" '.folder = "NOTES" | .pinned = true'
    wait_for 5 "désarchivée et épinglée sur le PC, de même sur le téléphone" phone_has "$id" '"\(.folder // "NOTES") \(.pinned)"' "NOTES true"
    phone update id "$id" pinned false folder DELETED >/dev/null
    wait_for 5 "désépinglée et mise à la corbeille sur le téléphone, de même sur le PC" pc_has "$id" '"\(.folder) \(.pinned // false)"' "DELETED false"
}

scenario_conflit() {
    step "Conflit (même note modifiée des deux côtés, appareils séparés)"
    local id
    phone_open
    id=$(phone create title "Conflit" body "début" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .title Conflit
    link_cut
    wait_for 60 "appareils séparés" not_connected
    phone append id "$id" body "écrit sur le téléphone hors ligne" >/dev/null
    pc "note update $id $(jq -cn '{title:"Conflit",body:"écrit sur le PC pendant ce temps\ndébut",modifiedTimestamp:5}')" >/dev/null
    link_restore
    phone_open
    local expected=$'écrit sur le PC pendant ce temps\ndébut\nécrit sur le téléphone hors ligne'
    wait_for 60 "les deux modifications sont sur le PC" pc_has "$id" .body "$expected"
    wait_for 10 "les deux modifications sont sur le téléphone" phone_has "$id" .body "$expected"
}

scenario_simultane() {
    step "Modifications simultanées (la même note ouverte et modifiée des deux côtés en même temps)"
    phone_open
    local id expected
    id=$(phone create title "Simultanée" body "milieu" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .body milieu
    # Held by an editor on both sides (an editor holds its note as long as it has unsaved changes:
    # what the other side sends waits), changed on both sides, then released at the same time
    phone edit-begin id "$id" >/dev/null
    pc "edit begin $id" >/dev/null
    phone append id "$id" body "fin (téléphone)" >/dev/null &
    local writer=$!
    pc_change "$id" '.body = "début (PC)\nmilieu" | .modifiedTimestamp = 11'
    wait $writer
    sleep 3
    if phone_has "$id" .body $'milieu\nfin (téléphone)' && pc_has "$id" .body $'début (PC)\nmilieu'; then
        pass "tenue par l'éditeur, aucun des deux n'est réécrit par l'autre"
    else fail "une note ouverte a été réécrite pendant l'édition"; fi
    phone edit-end id "$id" >/dev/null &
    writer=$!
    pc "edit end $id" >/dev/null
    wait $writer
    expected=$'début (PC)\nmilieu\nfin (téléphone)'
    wait_for 10 "les deux modifications sont sur le PC" pc_has "$id" .body "$expected"
    wait_for 10 "les deux modifications sont sur le téléphone" phone_has "$id" .body "$expected"
    # Ten changes in a row on each side, on different notes, while the other one writes
    local phone_ids=() pc_ids=() i
    for i in 1 2 3 4 5; do
        phone_ids+=("$(phone create title "Rafale téléphone $i" | jq -r .id)")
        pc_ids+=("$(pc_ok "note create $(jq -cn --arg t "Rafale PC $i" '{title:$t,timestamp:1,modifiedTimestamp:1}')")")
    done
    wait_for 20 "à jour des deux côtés après les rafales" both_settled
    local missing=0
    for i in "${phone_ids[@]}"; do pc_note "$i" | grep -q Rafale || missing=$((missing + 1)); done
    for i in "${pc_ids[@]}"; do phone_note "$i" | grep -q Rafale || missing=$((missing + 1)); done
    if [ $missing = 0 ]; then pass "les dix notes des rafales sont des deux côtés"; else fail "$missing note(s) des rafales manquent"; fi
}

scenario_etiquettes() {
    step "Étiquettes"
    # Names specific to this run: the labels of earlier runs stay on the phone
    local id run=$$
    id=$(phone create title "Étiquetée" label "Travail $run" | jq -r .id)
    wait_for 5 "étiquette de la note sur le PC" pc_has "$id" '.labels[0]' "Travail $run"
    phone rename-label label "Travail $run" to "Boulot $run" >/dev/null
    wait_for 5 "étiquette renommée sur le PC, dans la note" pc_has "$id" '.labels[0]' "Boulot $run"
    pc "label rename [\"Boulot $run\", \"Taf $run\"]" >/dev/null
    wait_for 5 "étiquette renommée sur le téléphone, dans la note" phone_has "$id" '.labels[0]' "Taf $run"
}

# A valid PNG of the requested size (one pixel, then padding after the end of the image)
make_png() {
    printf '\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde\x00\x00\x00\x0cIDATx\x9cc\xf8\xcf\xc0\x00\x00\x03\x01\x01\x00\xc9\xfe\x92\xef\x00\x00\x00\x00IEND\xaeB`\x82' >"$1"
    head -c "$2" /dev/urandom >>"$1"
}

scenario_pieces-jointes() {
    step "Pièces jointes (envoyées seulement si l'autre côté ne les a pas)"
    make_png "$DATA.files/pc.png" 300000
    local name id sha
    name=$(pc_ok "attachment add image $DATA.files/pc.png")
    sha=$(sha256sum "$DATA.files/pc.png" | cut -d' ' -f1)
    id=$(pc_ok "note create $(jq -cn --arg n "$name" '{title:"Image du PC",images:[{localName:$n,originalName:"pc.png",mimeType:"image/png"}]}')")
    wait_for 10 "note à image du PC sur le téléphone" phone_has "$id" .title "Image du PC"
    phone_file_sha() { [ "$(phone dump | jq -r --arg id "$1" '.notes[] | select(.id == $id) | .files[0].sha256')" = "$2" ]; }
    wait_for 20 "image du PC sur le téléphone, même empreinte" phone_file_sha "$id" "$sha"

    make_png "$DATA.files/phone.png" 400000
    sha=$(sha256sum "$DATA.files/phone.png" | cut -d' ' -f1)
    adb -s "$SERIAL" push "$DATA.files/phone.png" /data/local/tmp/notes-e2e.png >/dev/null
    adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'mkdir -p files/sync-debug && cp /data/local/tmp/notes-e2e.png files/sync-debug/phone.png'"
    adb -s "$SERIAL" shell rm /data/local/tmp/notes-e2e.png
    id=$(phone create title "Image du téléphone" image phone.png | jq -r .id)
    wait_for 10 "note à image du téléphone sur le PC" pc_has "$id" .title "Image du téléphone"
    pc_file_sha() {
        local file
        file=$(pc_note "$1" | jq -r '.images[0].localName')
        [ "$(pc_ok "attachment info image $file" | jq -r .sha256)" = "$2" ]
    }
    wait_for 20 "image du téléphone sur le PC, même empreinte" pc_file_sha "$id" "$sha"
}

scenario_fichier() {
    step "Fichiers joints (autres que des images, dans les deux sens)"
    phone_open
    local name id sha
    { printf '%%PDF-1.4\n%%essai\n'; head -c 200000 /dev/urandom; } >"$DATA.files/doc.pdf"
    name=$(pc_ok "attachment add file $DATA.files/doc.pdf")
    sha=$(sha256sum "$DATA.files/doc.pdf" | cut -d' ' -f1)
    id=$(pc_ok "note create $(jq -cn --arg n "$name" '{title:"Fichier du PC",files:[{localName:$n,originalName:"doc.pdf",mimeType:"application/pdf"}]}')")
    phone_document_sha() { [ "$(phone dump | jq -r --arg id "$1" '.notes[] | select(.id == $id) | .documents[0].sha256')" = "$2" ]; }
    wait_for 20 "fichier du PC sur le téléphone, même empreinte" phone_document_sha "$id" "$sha"
    wait_for 5 "nom et type gardés" phone_has "$id" '.files[0] | "\(.originalName) \(.mimeType)"' "doc.pdf application/pdf"

    head -c 150000 /dev/urandom | base64 >"$DATA.files/notes.txt"
    sha=$(sha256sum "$DATA.files/notes.txt" | cut -d' ' -f1)
    adb -s "$SERIAL" push "$DATA.files/notes.txt" /data/local/tmp/notes-e2e.txt >/dev/null
    adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'mkdir -p files/sync-debug && cp /data/local/tmp/notes-e2e.txt files/sync-debug/notes.txt'"
    adb -s "$SERIAL" shell rm /data/local/tmp/notes-e2e.txt
    id=$(phone create title "Fichier du téléphone" file notes.txt mime text/plain | jq -r .id)
    wait_for 10 "note à fichier du téléphone sur le PC" pc_has "$id" '.files[0].originalName' notes.txt
    pc_document_sha() {
        local file
        file=$(pc_note "$1" | jq -r '.files[0].localName')
        [ "$(pc_ok "attachment info file $file" | jq -r .sha256)" = "$2" ]
    }
    wait_for 20 "fichier du téléphone sur le PC, même empreinte" pc_document_sha "$id" "$sha"
}

scenario_audio() {
    step "Enregistrements audio (sans micro : sons synthétiques, lus de l'autre côté)"
    local made name duration sha id probe
    # The computer records like its window ("Record audio"), a 440 Hz sound instead of the microphone
    made=$(pc_ok "attachment record-synthetic 3 440")
    name=$(jq -r .name <<<"$made")
    duration=$(jq -r .duration <<<"$made")
    sha=$(jq -r .sha256 <<<"$made")
    [ -n "$name" ] && [ "$name" != null ] && pass "enregistrement fait sur le PC ($name, $duration ms)" ||
        { fail "enregistrement sur le PC : $made"; return 1; }
    id=$(pc_ok "note create $(jq -cn --arg n "$name" --argjson d "$duration" '{title:"Audio du PC",audios:[{name:$n,duration:$d,timestamp:1}]}')")
    wait_for 10 "note à enregistrement du PC sur le téléphone" phone_has "$id" .title "Audio du PC"
    phone_audio_sha() { [ "$(phone dump | jq -r --arg id "$1" '.audios[] | select(.id == $id) | .sha256')" = "$2" ]; }
    wait_for 30 "enregistrement du PC sur le téléphone, même empreinte" phone_audio_sha "$id" "$sha"
    probe=$(phone probe-audio id "$id" | jq -c '.audios[0]')
    if [ "$(jq -r '.error // empty' <<<"$probe")" = "" ] &&
        [ "$(jq -r '.playerDuration' <<<"$probe")" -ge 2800 ] &&
        [ "$(jq -r '.playerDuration' <<<"$probe")" -le 3300 ]; then
        pass "lu par le lecteur d'Android ($probe)"
    else fail "le téléphone ne lit pas l'enregistrement du PC : $probe"; fi

    # The phone records with its encoder (AAC, MPEG-4, like MediaRecorder), a 660 Hz sound
    id=$(phone create title "Audio du téléphone" synth-audio 3 hz 660 | jq -r .id)
    wait_for 10 "note à enregistrement du téléphone sur le PC" pc_has "$id" .title "Audio du téléphone"
    name=$(pc_note "$id" | jq -r '.audios[0].name')
    sha=$(phone dump | jq -r --arg id "$id" '.audios[] | select(.id == $id) | .sha256')
    pc_audio_sha() { [ "$(pc_ok "attachment info audio $1" | jq -r .sha256)" = "$2" ]; }
    wait_for 30 "enregistrement du téléphone sur le PC, même empreinte" pc_audio_sha "$name" "$sha"
    probe=$(pc_ok "attachment probe $name 660")
    if [ "$(jq -r '(.millis >= 2800 and .millis <= 3300 and .tone > 0.8)' <<<"$probe")" = true ]; then
        pass "lu par le décodeur de l'app PC, son de 660 Hz retrouvé ($probe)"
    else fail "l'app PC ne lit pas l'enregistrement du téléphone : $probe"; fi
}

# --- Documents (archive/document-scanning) ---

# A made-up image of <bytes> bytes, never the same twice (it starts like a JPEG)
make_jpeg() {
    printf '\xff\xd8\xff\xe0' >"$1"
    head -c "$2" /dev/urandom >>"$1"
}
new_page_id() { head -c 16 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
# The phone's document as `dump` gives it: the note, the files of its pages, "to redo"
phone_doc() { phone dump | jq -c --arg id "$1" '.notes[] | select(.id == $id)'; }
# same_pages <id> <count>: the same pages, in the same order, on both sides
same_pages() {
    local on_pc on_phone
    on_pc=$(pc_note "$1" | jq -cS '.pages // []')
    on_phone=$(phone_note "$1" | jq -cS '.pages // []')
    [ "$on_pc" = "$on_phone" ] && [ "$(jq length <<<"$on_pc")" = "$2" ]
}
# Each file of the document's pages (photo, processed page, PDF, recognised text) is on the phone
# and on the computer, with the same fingerprint
page_files_same() {
    local files file sha
    files=$(phone_doc "$1" | jq -c '.pageFiles[]')
    [ -n "$files" ] || return 1
    while read -r file; do
        sha=$(jq -r '.sha256 // empty' <<<"$file")
        [ -n "$sha" ] || return 1
        [ "$(pc_ok "attachment info $(jq -r '"\(.kind) \(.name)"' <<<"$file")" | jq -r .sha256)" = "$sha" ] || return 1
    done <<<"$files"
}
phone_needs_text() { [ "$(phone_doc "$1" | jq -r ".needsText[$2]")" = "$3" ]; }
pc_finds() { [ "$(pc_ok "data search $1" | jq -r --arg t "$2" 'index($t) != null')" = true ]; }
phone_finds() { [ "$(phone search keyword "$1" | jq -r --arg t "$2" '.titles | index($t) != null')" = true ]; }

scenario_documents() {
    step "Documents (pages et fichiers dans les deux sens, page retravaillée, pages fusionnées)"
    phone_open
    local made id page1 page2
    made=$(phone document title "Scan du téléphone" body "Contrat" pages 2 text "Assurance habitation")
    id=$(jq -r .id <<<"$made")
    page1=$(jq -r '.pages[0]' <<<"$made")
    page2=$(jq -r '.pages[1]' <<<"$made")
    wait_for 15 "document du téléphone sur le PC, avec ses deux pages" pc_has "$id" '"\(.type) \(.pages | length)"' "DOCUMENT 2"
    wait_for 30 "fichiers de ses pages sur le PC, mêmes empreintes (photos, pages, textes)" page_files_same "$id"
    wait_for 10 "mêmes pages des deux côtés" same_pages "$id" 2
    wait_for 10 "texte lu par le téléphone trouvé par la recherche du PC" pc_finds habitation "Scan du téléphone"

    # Imported on the computer: one page, its text written by the computer (as on a PDF import)
    local original processed pc_doc pc_page
    make_jpeg "$DATA.files/original.jpg" 300000
    make_jpeg "$DATA.files/processed.jpg" 120000
    original=$(pc_ok "attachment add image $DATA.files/original.jpg")
    processed=$(pc_ok "attachment add image $DATA.files/processed.jpg")
    pc_page=$(new_page_id)
    pc_doc=$(pc_ok "note create $(jq -cn --arg o "$original" --arg p "$processed" --arg id "$pc_page" \
        '{type:"DOCUMENT",title:"Importé sur le PC",timestamp:1,modifiedTimestamp:1,pages:[{id:$id,original:{localName:$o,originalName:"scan.jpg",mimeType:"image/jpeg"},processed:$p}]}')")
    pc "page text $pc_doc $pc_page Facture du garage" >/dev/null
    wait_for 15 "document du PC sur le téléphone" phone_has "$pc_doc" '"\(.type) \(.pages | length)"' "DOCUMENT 1"
    wait_for 30 "fichiers de sa page sur le téléphone, mêmes empreintes" page_files_same "$pc_doc"
    wait_for 10 "texte écrit sur le PC trouvé par la recherche du téléphone" phone_finds garage "Importé sur le PC"

    # Page reworked on the computer: it keeps its text and becomes "OCR to redo" (D25)
    local before cropped
    before=$(phone_note "$id" | jq -r '.pages[0].processed')
    make_jpeg "$DATA.files/cropped.jpg" 100000
    cropped=$(pc_ok "attachment add image $DATA.files/cropped.jpg")
    pc "page rework $id $page1 $cropped 90" >/dev/null
    wait_for 15 "page retravaillée sur le PC arrivée sur le téléphone" phone_has "$id" '.pages[0].processed' "$cropped"
    wait_for 5 "elle est « OCR à refaire » sur le téléphone" phone_needs_text "$id" 0 true
    wait_for 5 "son ancien texte sert toujours à la recherche du téléphone" phone_finds habitation "Scan du téléphone"
    if [ "$(phone page-read id "$id" page "$page1" source "$before" text "Trop tard" | jq -r .result)" = CHANGED ]; then
        pass "texte lu sur l'image d'avant : jeté, la page reste à refaire"
    else fail "un texte lu sur l'image d'avant a été gardé"; fi
    if [ "$(phone page-read id "$id" page "$page1" text "Relu après recadrage" | jq -r .result)" = WRITTEN ]; then
        pass "page relue par le téléphone"
    else fail "le téléphone n'a pas pu écrire le texte de la page"; fi
    wait_for 15 "texte refait revenu sur le PC, lu sur la nouvelle image" pc_has "$id" '.pages[0].text.source' "$cropped"
    wait_for 10 "trouvé par la recherche du PC" pc_finds recadrage "Scan du téléphone"
    wait_for 30 "fichiers des pages à jour des deux côtés" page_files_same "$id"

    # Pages changed on both sides, devices separated: nothing is lost (D24)
    link_cut
    wait_for 60 "appareils séparés" not_connected
    local added turned cropped2
    added=$(phone page-add id "$id" pages 1 | jq -r '.pages[0]')
    phone page-move id "$id" page "$page2" index 0 >/dev/null
    turned=$(phone page-rework id "$id" page "$page1" rotation 270 | jq -r .processed)
    # The computer reworks the same page afterwards: its image is the most recent (C1 of 21e)
    sleep 2
    make_jpeg "$DATA.files/cropped2.jpg" 100000
    cropped2=$(pc_ok "attachment add image $DATA.files/cropped2.jpg")
    pc "page rework $id $page1 $cropped2 180" >/dev/null
    link_restore
    phone_open
    # The second page first, the first one with the computer's image only, the added page at the end
    wait_for 90 "mêmes trois pages des deux côtés après la séparation" same_pages "$id" 3
    local pages
    pages=$(pc_note "$id" | jq -c '.pages')
    if [ "$(jq -r '.[0].id' <<<"$pages")" = "$page2" ] && [ "$(jq -r '.[2].id' <<<"$pages")" = "$added" ]; then
        pass "page déplacée sur le téléphone en tête, page ajoutée à la fin"
    else fail "ordre des pages inattendu : $(jq -c '[.[].id]' <<<"$pages")"; fi
    if [ "$(jq -r '.[1].processed' <<<"$pages")" = "$cropped2" ] && [ "$(jq -r --arg t "$turned" '[.[].processed] | index($t)' <<<"$pages")" = null ]; then
        pass "page retravaillée des deux côtés : seule l'image la plus récente (celle du PC) est gardée"
    else fail "image retravaillée inattendue : $(jq -c '[.[].processed]' <<<"$pages")"; fi
    wait_for 60 "fichiers des pages sur les deux appareils, mêmes empreintes" page_files_same "$id"

    pc "note delete $pc_doc" >/dev/null
    wait_for 15 "document supprimé sur le PC supprimé sur le téléphone" phone_lacks "$pc_doc"
    wait_for 30 "à jour des deux côtés" both_settled
}

# A page made on the phone reworked on the computer (sous-étape 19 of archive/document-scanning): the
# page redone from its photo by the computer ("Detect", grey, a quarter turn), its text kept and "to
# redo" (D25), read again in the background by the phone, found on both sides; order and deletion
pc_finds_not() { [ "$(pc_ok "data search $1" | jq -r --arg t "$2" 'index($t) == null')" = true ]; }
scenario_document-retravail() {
    step "Page du téléphone retravaillée sur le PC (OCR refait en fond sur le téléphone)"
    phone_open
    local made id page1 old reworked answer
    made=$(phone document title "Quittance du téléphone" pages 1 paper true \
        paper-text 'Quittance de loyer|Montant réglé huit cents euros|Signature du bailleur')
    id=$(jq -r .id <<<"$made")
    page1=$(jq -r '.pages[0]' <<<"$made")
    wait_for 30 "document du téléphone sur le PC" pc_has "$id" '"\(.type) \(.pages | length)"' "DOCUMENT 1"
    old=$(pc_note "$id" | jq -r '.pages[0].processed')
    wait_for 120 "texte lu par le téléphone revenu au PC" pc_has "$id" '.pages[0].text.source' "$old"
    wait_for 15 "trouvé par la recherche du PC" pc_finds bailleur "Quittance du téléphone"
    wait_for 60 "fichiers de la page sur le PC, mêmes empreintes" page_files_same "$id"

    # Reworked on the computer, from its photo, like "Rework the page" of the tab
    answer=$(pc_ok "document rework $id $page1 frame=detect color=gray right")
    if [ "$(jq -r .result <<<"$answer")" = DONE ] && [ "$(jq -r .needsText <<<"$answer")" = true ] &&
        [ "$(jq -r .rotation <<<"$answer")" = 90 ] && [ "$(jq -r .colorMode <<<"$answer")" = GRAYSCALE ]; then
        pass "page refaite sur le PC (cadre détecté, gris, tournée), texte « à refaire »"
    else fail "page non refaite sur le PC : $answer"; fi
    reworked=$(jq -r .processed <<<"$answer")
    if pc_finds bailleur "Quittance du téléphone"; then pass "ancien texte encore trouvé par la recherche du PC"; else
        fail "le PC ne trouve plus la page par son ancien texte"; fi
    wait_for 60 "page retravaillée arrivée sur le téléphone" phone_has "$id" '.pages[0].processed' "$reworked"
    if phone_finds bailleur "Quittance du téléphone"; then pass "ancien texte encore trouvé par le téléphone"; else
        echo "  (texte déjà relu par le téléphone)"; fi
    wait_for 60 "page refaite identique des deux côtés (mêmes fichiers, mêmes empreintes)" page_files_same "$id"
    # Set straight again (a page turned a quarter reads badly): redone again, from the photo
    answer=$(pc_ok "document rework $id $page1 left")
    if [ "$(jq -r .result <<<"$answer")" = DONE ] && [ "$(jq -r .rotation <<<"$answer")" = 0 ] &&
        [ "$(jq -r .colorMode <<<"$answer")" = GRAYSCALE ]; then
        pass "page remise droite sur le PC, toujours en gris"
    else fail "page non remise droite : $answer"; fi
    reworked=$(jq -r .processed <<<"$answer")
    wait_for 60 "page remise droite arrivée sur le téléphone" phone_has "$id" '.pages[0].processed' "$reworked"
    wait_for 180 "texte relu en fond par le téléphone sur la page refaite, revenu au PC" \
        pc_has "$id" '.pages[0].text.source' "$reworked"
    wait_for 10 "plus « à refaire » sur le téléphone" phone_needs_text "$id" 0 false
    wait_for 15 "texte relu trouvé par la recherche du PC" pc_finds loyer "Quittance du téléphone"
    wait_for 15 "texte relu trouvé par la recherche du téléphone" phone_finds loyer "Quittance du téléphone"

    # Order and deletion on the computer (the functions of the tab's tools)
    local added
    added=$(phone page-add id "$id" pages 1 | jq -r '.pages[0]')
    wait_for 30 "page ajoutée sur le téléphone arrivée sur le PC" pc_has "$id" '.pages | length' 2
    pc "page move $id $added 0" >/dev/null
    wait_for 30 "page placée en premier sur le PC, de même sur le téléphone" phone_has "$id" '.pages[0].id' "$added"
    pc "page remove $id $page1" >/dev/null
    wait_for 30 "page supprimée sur le PC, de même sur le téléphone" phone_has "$id" '.pages | length' 1
    wait_for 30 "à jour des deux côtés" both_settled
}

# seconds_since <date +%s.%N>: elapsed seconds, to the tenth
seconds_since() { awk -v start="$1" -v now="$(date +%s.%N)" 'BEGIN { printf "%.1f", now - start }'; }

scenario_document-20-pages() {
    step "Document de 20 pages (temps de synchro, $([ $USB = 1 ] && echo "par le câble" || echo "en Wi-Fi"))"
    [ $EXPLICIT = 1 ] || big_files_here || return 0
    local bytes_original=3500000 bytes_processed=900000
    phone_open
    wait_for 60 "à jour des deux côtés avant la mesure" both_settled
    whole_document() {
        [ "$(pc_note "$1" | jq '.pages | length')" = 20 ] &&
            [ "$(phone_note "$1" | jq '.pages | length')" = 20 ] && both_settled
    }

    # From the phone to the computer: 20 scanned pages (photo, processed page, recognised text)
    local start made id
    start=$(date +%s.%N)
    made=$(phone document title "Vingt pages du téléphone" pages 20 original-bytes $bytes_original \
        processed-bytes $bytes_processed text "Page de mesure")
    id=$(jq -r .id <<<"$made")
    echo "  document fait sur le téléphone en $(seconds_since "$start") s (20 photos de $bytes_original octets, 20 pages de $bytes_processed octets, 20 textes)"
    if wait_for 900 "document de 20 pages du téléphone entier sur le PC" whole_document "$id"; then
        echo "  MESURE téléphone → PC : $(seconds_since "$start") s, création comprise"
    fi
    wait_for 120 "ses 60 fichiers sur le PC, mêmes empreintes" page_files_same "$id"

    # From the computer to the phone: 20 imported pages (photo and processed page)
    local pages="[]" original processed pc_doc
    for _ in $(seq 1 20); do
        make_jpeg "$DATA.files/original.jpg" $bytes_original
        make_jpeg "$DATA.files/processed.jpg" $bytes_processed
        original=$(pc_ok "attachment add image $DATA.files/original.jpg")
        processed=$(pc_ok "attachment add image $DATA.files/processed.jpg")
        pages=$(jq -c --arg o "$original" --arg p "$processed" --arg id "$(new_page_id)" \
            '. + [{id:$id,original:{localName:$o,originalName:"scan.jpg",mimeType:"image/jpeg"},processed:$p}]' <<<"$pages")
    done
    rm -f "$DATA.files/original.jpg" "$DATA.files/processed.jpg"
    start=$(date +%s.%N)
    pc_doc=$(pc_ok "note create $(jq -cn --argjson pages "$pages" '{type:"DOCUMENT",title:"Vingt pages du PC",timestamp:1,modifiedTimestamp:1,pages:$pages}')")
    if wait_for 900 "document de 20 pages du PC entier sur le téléphone" whole_document "$pc_doc"; then
        echo "  MESURE PC → téléphone : $(seconds_since "$start") s"
    fi
    wait_for 120 "ses 40 fichiers sur le téléphone, mêmes empreintes" page_files_same "$pc_doc"
}

scenario_masquees() {
    step "Notes masquées"
    local id
    id=$(phone create title "Masquée" body "secret" hidden true | jq -r .id)
    wait_for 5 "note masquée sur le PC, masquée aussi" pc_has "$id" .hidden true
    if grep -rqs "Masquée" "$DATA" --include='*' 2>/dev/null; then fail "le titre de la note masquée est en clair dans le dossier du PC"; else
        pass "rien de la note masquée en clair dans le dossier de données du PC"
    fi
    phone update id "$id" hidden false >/dev/null
    wait_for 5 "plus masquée sur le téléphone, plus masquée sur le PC" pc_has "$id" '.hidden // false' false
    id=$(pc_ok 'note create {"title":"Masquée sur le PC","body":"secret aussi","timestamp":1,"modifiedTimestamp":1}')
    wait_for 5 "note du PC sur le téléphone" phone_has "$id" .title "Masquée sur le PC"
    pc_change "$id" '.hidden = true'
    wait_for 5 "masquée sur le PC, masquée sur le téléphone" phone_has "$id" .hidden true
}

# Bin and edit (B3 of 21f): a list and a document moved to the bin on one device, their title
# changed then some text written on the other; they come out of the bin on both sides.
# Devices separated (the merge takes them out), then connected: already in the bin on both sides,
# written in the phone's real editor (typing through adb, title field found by uiautomator).
folder_of_phone() { phone_note "$1" | jq -r '.folder // "NOTES"'; }
out_of_bin() { pc_has "$1" '.folder // "NOTES"' NOTES && [ "$(folder_of_phone "$1")" = NOTES ]; }
in_bin_on_phone() { [ "$(folder_of_phone "$1")" = DELETED ]; }
# Where the note is on each device (folder, title), when a check fails
bin_state() {
    echo "        PC : $(pc_note "$1" | jq -c '{folder: (.folder // "NOTES"), title, modifiedTimestamp}')"
    echo "        téléphone : $(phone_note "$1" | jq -c '{folder: (.folder // "NOTES"), title, modifiedTimestamp}')"
}
now_millis() { echo $(($(date +%s%N) / 1000000)); }
# Taps the field with resource <id> on the phone's screen (test Pixel 7 only)
phone_tap_id() {
    adb -s "$SERIAL" shell uiautomator dump /sdcard/notes-e2e-ui.xml >/dev/null 2>&1
    local bounds
    bounds=$(adb -s "$SERIAL" shell cat /sdcard/notes-e2e-ui.xml | tr '>' '\n' |
        grep "resource-id=\"$PACKAGE:id/$1\"" | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
    adb -s "$SERIAL" shell rm -f /sdcard/notes-e2e-ui.xml
    [ -n "$bounds" ] || return 1
    read -r x1 y1 x2 y2 <<<"$bounds"
    adb -s "$SERIAL" shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
scenario_corbeille() {
    step "Corbeille et modification (liste et document : séparés, puis connectés et écrits dans l'éditeur)"
    phone_open
    local doc list id
    doc=$(phone document title "Assurance corbeille" body "Contrat" pages 1 | jq -r .id)
    list=$(phone create list true title "Courses corbeille" body $'Pain\nLait' | jq -r .id)
    wait_for 15 "document et liste du téléphone sur le PC" pc_has "$doc" .type DOCUMENT
    wait_for 10 "liste aussi" pc_has "$list" .title "Courses corbeille"
    link_cut
    wait_for 60 "appareils séparés" not_connected
    phone bin id "$doc" >/dev/null
    phone bin id "$list" >/dev/null
    for id in "$doc" "$list"; do pc_change "$id" ".title += \" (PC)\" | .modifiedTimestamp = $(now_millis)"; done
    pc_change "$doc" ".body += \"\nSigné\" | .modifiedTimestamp = $(now_millis)"
    pc_change "$list" ".items += [{body:\"Œufs\"}] | .modifiedTimestamp = $(now_millis)"
    link_restore
    phone_open
    wait_for 60 "séparés : document hors de la corbeille des deux côtés" out_of_bin "$doc" || bin_state "$doc"
    wait_for 10 "séparés : liste hors de la corbeille des deux côtés" out_of_bin "$list" || bin_state "$list"

    for id in "$list" "$doc"; do
        pc_change "$id" '.folder = "DELETED"'
        wait_for 10 "connectés : mise à la corbeille sur le PC, à la corbeille sur le téléphone" in_bin_on_phone "$id"
        phone open id "$id" >/dev/null
        sleep 2
        if phone_tap_id EnterTitle; then
            adb -s "$SERIAL" shell input keyevent KEYCODE_MOVE_END
            adb -s "$SERIAL" shell input text "%sbis"
            sleep 2
            adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
            sleep 1
            adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
            phone_open
            wait_for 15 "connectés : écrite dans l'éditeur du téléphone, hors de la corbeille des deux côtés" out_of_bin "$id" ||
                bin_state "$id"
        else
            fail "champ du titre introuvable à l'écran"
            adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
        fi
    done
    for id in "$doc" "$list"; do pc "note delete $id" >/dev/null; done
    wait_for 10 "notes de l'essai supprimées" phone_lacks "$doc"
}

scenario_editeur() {
    step "Note tenue par l'éditeur du téléphone, changements non enregistrés (la version du PC attend)"
    local id
    id=$(phone create title "En cours d'édition" body "un" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .body un
    phone edit-begin id "$id" >/dev/null
    pc "note update $id $(jq -cn '{title:"En cours d'"'"'édition",body:"un\ndeux (PC)",modifiedTimestamp:9}')" >/dev/null
    sleep 3
    if phone_has "$id" .body un; then pass "la note tenue n'est pas réécrite sous l'éditeur"; else fail "la note tenue a été réécrite"; fi
    phone update id "$id" body $'zéro (téléphone)\nun' >/dev/null
    phone edit-end id "$id" >/dev/null
    local expected=$'zéro (téléphone)\nun\ndeux (PC)'
    wait_for 10 "éditeur fermé : fusion sur le téléphone" phone_has "$id" .body "$expected"
    wait_for 10 "et sur le PC" pc_has "$id" .body "$expected"
}

# The real editors (sous-étape 27): a note open without changes to save shows what the other device
# changes, without being closed. Seen through the logs of both apps (a line with nothing of the
# note); the computer's editor only with --window.
phone_log_shown() {
    adb -s "$SERIAL" logcat -d -s EditActivity:I | grep -c "Open note: a version written in the database is shown"
}
pc_log_shown() {
    grep -c "Note ouverte : version changée en base montrée dans l'éditeur" "$DATA/logs/notes-desktop.log" 2>/dev/null
}
phone_shown_at_least() { [ "$(phone_log_shown)" -ge "$1" ]; }
pc_shown_more_than() { [ "$(pc_log_shown)" -gt "$1" ]; }
scenario_ouverte() {
    step "Note ouverte dans l'éditeur, actualisée sans être refermée (téléphone, PC avec --window)"
    phone_open
    local id before
    id=$(phone create title "Ouverte" body "un" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .body un
    adb -s "$SERIAL" logcat -c
    phone open id "$id" >/dev/null
    sleep 2
    pc "note update $id $(jq -cn '{title:"Ouverte",body:"un\ndeux (PC)",modifiedTimestamp:20}')" >/dev/null
    wait_for 10 "ouverte sur le téléphone : la version du PC y est écrite" phone_has "$id" .body $'un\ndeux (PC)'
    wait_for 10 "l'éditeur du téléphone la montre" phone_shown_at_least 1
    if [ $WINDOW = 1 ]; then
        before=$(pc_log_shown)
        pc "window open-note $id" >/dev/null
        sleep 3
        phone update id "$id" body $'un\ndeux (PC)\ntrois (téléphone)' >/dev/null
        wait_for 10 "ouverte sur le PC : la version du téléphone y est écrite" pc_has "$id" .body $'un\ndeux (PC)\ntrois (téléphone)'
        wait_for 10 "l'éditeur du PC la montre" pc_shown_more_than "${before:-0}"
        wait_for 10 "et l'éditeur du téléphone aussi" phone_shown_at_least 2
        pc "window close" >/dev/null
    fi
    # Closed without changes: nothing more written, both devices have the same note
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    phone_open
    local expected=$'un\ndeux (PC)'
    [ $WINDOW = 1 ] && expected=$'un\ndeux (PC)\ntrois (téléphone)'
    wait_for 10 "même note des deux côtés" both_same "$id" "$expected"
}
both_same() { phone_has "$1" .body "$2" && pc_has "$1" .body "$2"; }

scenario_sauvegarde() {
    step "Sauvegarde restaurée sur un appareil synchronisé (rien de supprimé ni de doublé)"
    phone_open
    local gone kept result before_pc before_phone ids_before
    gone=$(pc_ok 'note create {"title":"Sauvegardée puis supprimée","timestamp":1,"modifiedTimestamp":1}')
    kept=$(pc_ok 'note create {"title":"Sauvegardée puis modifiée","body":"avant","timestamp":1,"modifiedTimestamp":1}')
    wait_for 5 "notes du PC sur le téléphone" phone_has "$kept" .body avant
    result=$(pc_ok "backup export $DATA.files/pc-backup.zip")
    if [ "$(jq -r .notes <<<"$result")" -gt 0 ] 2>/dev/null; then pass "sauvegarde du PC faite ($result)"; else
        fail "sauvegarde du PC : $result"
        return 1
    fi
    pc "note delete $gone" >/dev/null
    pc_change "$kept" '.body = "après la sauvegarde" | .modifiedTimestamp = 12'
    wait_for 5 "suppression et modification du PC sur le téléphone" phone_has "$kept" .body "après la sauvegarde"
    wait_for 20 "à jour des deux côtés" both_settled
    before_pc=$(pc_count)
    before_phone=$(phone_count)
    ids_before=$(phone dump | jq -c '[.notes[].id] | sort')
    # Restored on the computer, with the duplicate check (the default choice)
    result=$(pc_ok "backup restore $DATA.files/pc-backup.zip")
    if [ "$(jq -r .inserted <<<"$result")" = 2 ]; then
        pass "restaurée sur le PC : la note supprimée et l'ancienne version de la note modifiée reviennent, rien d'autre ($result)"
    else fail "restauration sur le PC : $result (2 notes ajoutées attendues)"; fi
    wait_for 30 "à jour des deux côtés" both_settled
    if [ "$(pc_count)" = $((before_pc + 2)) ] && [ "$(phone_count)" = $((before_phone + 2)) ]; then
        pass "deux notes de plus des deux côtés, aucune en double"
    else fail "notes : PC $before_pc → $(pc_count), téléphone $before_phone → $(phone_count) (+2 attendu)"; fi
    if [ "$(phone dump | jq -c --argjson before "$ids_before" '$before - [.notes[].id]')" = "[]" ]; then
        pass "aucune note supprimée sur le téléphone"
    else fail "des notes ont disparu du téléphone"; fi
    if phone_has "$kept" .body "après la sauvegarde"; then pass "la note modifiée n'est pas remplacée par la sauvegarde"; else
        fail "la note modifiée a été remplacée par la sauvegarde"
    fi
    # Restored on the phone: its own backup, with the duplicate check
    result=$(phone backup-export file e2e-backup.zip)
    if [ "$(jq -r .ok <<<"$result")" = true ]; then pass "sauvegarde du téléphone faite ($(jq -r .notes <<<"$result") notes)"; else
        fail "sauvegarde du téléphone : $result"
        return 1
    fi
    before_pc=$(pc_count)
    before_phone=$(phone_count)
    result=$(phone backup-restore file e2e-backup.zip)
    adb -s "$SERIAL" shell "run-as $PACKAGE rm -f files/sync-debug/e2e-backup.zip"
    if [ "$(jq -r .added <<<"$result")" = 0 ]; then pass "restaurée sur le téléphone : aucune note ajoutée"; else
        fail "restauration sur le téléphone : $result"
    fi
    sleep 2
    wait_for 30 "à jour des deux côtés" both_settled
    if [ "$(pc_count)" = "$before_pc" ] && [ "$(phone_count)" = "$before_phone" ]; then
        pass "aucune note ajoutée, ni supprimée, de part et d'autre"
    else fail "notes : PC $before_pc → $(pc_count), téléphone $before_phone → $(phone_count)"; fi
}

scenario_rappels() {
    step "Rappels (dans les deux sens ; le PC notifie à l'heure)"
    phone_open
    local at id title="Rappel du téléphone $$" notified_at
    at=$(($(date +%s%3N) + 60000))
    id=$(phone create title "$title" body "à l'heure" reminder-at "$at" | jq -r .id)
    wait_for 5 "rappel du téléphone sur le PC, même heure" pc_has "$id" '.reminders[0].dateTime' "$at"
    if [ $WINDOW = 1 ]; then
        notified() { grep -F "\"summary\": \"$title\"" "$NOTIFICATIONS_LOG" 2>/dev/null | grep -q '"Notify"'; }
        while [ "$(date +%s%3N)" -lt $((at - 3000)) ]; do
            notified && break
            sleep 1
        done
        if notified; then fail "notifié par le PC avant l'heure"; else pass "rien de notifié par le PC avant l'heure"; fi
        while [ "$(date +%s%3N)" -lt $((at + 90000)) ]; do
            notified && break
            sleep 0.2
        done
        notified_at=$(date +%s%3N)
        if notified; then
            pass "notifié par le PC à l'heure, $(((notified_at - at) / 1000)) s après (faux serveur de notifications : $(grep -F "$title" "$NOTIFICATIONS_LOG" | head -1 | jq -c '{app, summary, actions}'))"
        else fail "le PC n'a pas notifié le rappel"; fi
        if [ "$(grep -F "\"summary\": \"$title\"" "$NOTIFICATIONS_LOG" | grep -c '"Notify"')" = 1 ]; then pass "une seule notification"; else
            fail "plusieurs notifications du même rappel"
        fi
    else
        echo "  (notification du PC vérifiée avec --window seulement : l'app sans fenêtre ne notifie pas)"
    fi
    # From the computer to the phone: a reminder tomorrow, for which the phone sets the alarm (exact
    # alarms permission granted as the editor asks for it)
    adb -s "$SERIAL" shell appops set $PACKAGE SCHEDULE_EXACT_ALARM allow
    at=$(($(date +%s%3N) + 86400000))
    local pc_id
    pc_id=$(pc_ok "note create $(jq -cn --argjson at "$at" '{title:"Rappel du PC",reminders:[{id:1,dateTime:$at}],timestamp:1,modifiedTimestamp:1}')")
    wait_for 5 "rappel du PC sur le téléphone, même heure" phone_has "$pc_id" '.reminders[0].dateTime' "$at"
    # The output read in full before searching it: with pipefail, "grep -q", which stops at the first
    # match, made the previous command fail (141), whether the alarm was there or not (22b, L4)
    phone_alarm() {
        local alarms
        alarms=$(adb -s "$SERIAL" shell dumpsys alarm | tr -d '\r' | grep -A3 "$PACKAGE")
        grep -q "origWhen $1" <<<"$alarms"
    }
    wait_for 10 "alarme posée sur le téléphone pour ce rappel" phone_alarm "$at"
    # Deleted on the computer: the phone removes the alarm when it receives the deletion
    pc "note delete $pc_id" >/dev/null
    wait_for 5 "note du rappel supprimée sur le PC, supprimée sur le téléphone" phone_lacks "$pc_id"
    if phone_alarm "$at"; then fail "l'alarme du rappel supprimé sur le PC reste sur le téléphone"; else
        pass "alarme retirée du téléphone avec la note supprimée sur le PC"
    fi
    phone delete id "$id" >/dev/null
}

scenario_arriere-plan() {
    step "Sortie de Notes après une modification, puis modification app fermée"
    phone_open
    sleep 1
    local id
    id=$(phone create title "Juste avant de quitter" | jq -r .id)
    phone_home
    wait_for 8 "la note part à la sortie de l'app" pc_has "$id" .title "Juste avant de quitter"
    wait_for 20 "canal fermé une fois l'app quittée" not_connected
    sleep 2
    id=$(phone create title "App en arrière-plan" | jq -r .id)
    # On a metered Wi-Fi (hotspot), Android does not run the task (unmetered network required):
    # the note goes out at the next opening of Notes, which is not a failure
    if adb -s "$SERIAL" shell cmd wifi status | grep -q "Metered hint: true"; then
        local start=$SECONDS
        while [ $((SECONDS - start)) -lt 60 ] && ! pc_has "$id" .title "App en arrière-plan" 2>/dev/null; do sleep 1; done
        if pc_has "$id" .title "App en arrière-plan" 2>/dev/null; then pass "modification faite app fermée : envoyée par une tâche ($((SECONDS - start)) s)"; else
            echo "  (Wi-Fi mesuré : la tâche de fond attend un Wi-Fi non mesuré, la modification faite app fermée n'est pas partie : attendu)"
            phone_open
            wait_for 10 "et elle part à l'ouverture de Notes" pc_has "$id" .title "App en arrière-plan"
        fi
    else
        wait_for 60 "modification faite app fermée : envoyée par une tâche, sans ouvrir l'app" pc_has "$id" .title "App en arrière-plan"
    fi
}

scenario_periodique() {
    step "Synchro périodique (app fermée)"
    phone_home
    wait_for 20 "canal fermé" not_connected
    local id jobs
    id=$(pc_ok 'note create {"title":"Créée sur le PC, app fermée"}')
    # WorkManager's periodic task, as the system lists it:
    #   JOB androidx.work.systemjobscheduler:u0a219/5: … #SyncWorker#@…@com.klaver.notes/…SystemJobService
    jobs=$(adb -s "$SERIAL" shell dumpsys jobscheduler 2>/dev/null | tr -d '\r' | grep -A25 "^ *JOB .*SyncWorker.*$PACKAGE/")
    if [ -n "$jobs" ]; then pass "tâche périodique planifiée"; else fail "aucune tâche de synchro planifiée"; fi
    if grep -q "NOT_METERED" <<<"$jobs"; then pass "elle demande un réseau non mesuré (Wi-Fi)"; else fail "elle ne demande pas le Wi-Fi"; fi
    # WorkManager refuses to run a periodic task before its time (even when forced by
    # "cmd jobscheduler run"): the same task is run once, right away
    phone job >/dev/null
    wait_for 60 "note du PC reçue par la tâche de synchro, sans ouvrir l'app" phone_has "$id" .title "Créée sur le PC, app fermée"
    wait_for 20 "canal refermé après la tâche" not_connected
}

big_files_here() {
    [ $USB = 1 ] || [ $BIG_FILES = 1 ] && return 0
    echo "  (sauté en Wi-Fi sans --big-files : gros fichier, réseau sujet aux pertes)"
    return 1
}

scenario_reouverture() {
    step "Notes arrêtée, puis rouverte (synchro dès l'ouverture)"
    adb -s "$SERIAL" shell "am force-stop $PACKAGE"
    wait_for 20 "canal fermé, Notes arrêtée" not_connected
    local id
    id=$(pc_ok 'note create {"title":"Créée sur le PC, Notes arrêtée","timestamp":1,"modifiedTimestamp":1}')
    sleep 2
    phone_open
    wait_for 10 "note reçue dès l'ouverture de Notes" phone_has "$id" .title "Créée sur le PC, Notes arrêtée"
}

scenario_app-tuee() {
    step "App tuée en pleine synchro (gros fichier), reprise ensuite"
    big_files_here || return 0
    make_png "$DATA.files/gros.png" 60000000
    local name id sha
    name=$(pc_ok "attachment add image $DATA.files/gros.png")
    sha=$(sha256sum "$DATA.files/gros.png" | cut -d' ' -f1)
    phone_open
    sleep 2
    id=$(pc_ok "note create $(jq -cn --arg n "$name" '{title:"Gros fichier",images:[{localName:$n,originalName:"gros.png",mimeType:"image/png"}]}')")
    wait_for 15 "note reçue, fichier en cours" phone_has "$id" .title "Gros fichier"
    sleep 1
    adb -s "$SERIAL" shell am kill $PACKAGE
    adb -s "$SERIAL" shell "am force-stop $PACKAGE"
    local partial
    partial=$(adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'ls -l files/sync/partial 2>/dev/null'" | tr -d '\r' | awk 'NF > 4 {print $5}' | head -1)
    if [ -n "$partial" ] && [ "$partial" -gt 0 ] 2>/dev/null; then pass "app tuée pendant le transfert ($partial octets déjà reçus, gardés)"; else
        echo "  (le fichier était déjà arrivé ou pas commencé : reprise non observée)"
    fi
    phone_open
    phone_file_sha() { [ "$(phone dump | jq -r --arg id "$1" '.notes[] | select(.id == $id) | .files[0].sha256')" = "$2" ]; }
    wait_for 120 "fichier complet après relance, même empreinte" phone_file_sha "$id" "$sha"
    if [ -n "$partial" ] && grep -q "offset" "$DATA.log" 2>/dev/null; then :; fi
    wait_for 30 "à jour des deux côtés" both_settled
}

scenario_coupure() {
    step "Coupure du réseau en plein envoi d'un fichier, reprise ensuite"
    big_files_here || return 0
    make_png "$DATA.files/coupure.png" 120000000
    local name id sha cut resumed
    name=$(pc_ok "attachment add image $DATA.files/coupure.png")
    sha=$(sha256sum "$DATA.files/coupure.png" | cut -d' ' -f1)
    phone_open
    wait_for 30 "à jour des deux côtés" both_settled
    partial_size() {
        adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'ls -l files/sync/partial/$sha 2>/dev/null'" 2>/dev/null |
            tr -d '\r' | awk 'NF > 4 {print $5}' | head -1
    }
    id=$(pc_ok "note create $(jq -cn --arg n "$name" '{title:"Fichier coupé",images:[{localName:$n,originalName:"coupure.png",mimeType:"image/png"}]}')")
    # Cut when at least a tenth has arrived
    local size=0
    for _ in $(seq 1 300); do
        size=$(partial_size)
        [ -n "$size" ] && [ "$size" -gt 12000000 ] && break
        sleep 0.1
    done
    link_cut
    cut=$(partial_size)
    if [ -n "$cut" ] && [ "$cut" -gt 0 ] && [ "$cut" -lt 120000000 ]; then
        pass "réseau coupé en plein envoi ($cut octets reçus)"
    else fail "réseau coupé hors de l'envoi (reçu : ${cut:-rien})"; fi
    wait_for 60 "canal perdu des deux côtés" not_connected
    sleep 3
    if [ "$(partial_size)" = "$cut" ]; then pass "le morceau reçu est gardé"; else fail "le morceau reçu a changé : $(partial_size)"; fi
    link_restore
    phone_open
    # Resumed where it stopped: the partial file never starts over from zero
    resumed=1
    for _ in $(seq 1 600); do
        size=$(partial_size)
        [ -z "$size" ] && break
        [ "$size" -lt "$cut" ] && resumed=0
        sleep 0.1
    done
    if [ $resumed = 1 ]; then pass "envoi repris où il s'était arrêté"; else fail "envoi reparti de zéro"; fi
    phone_file_sha() { [ "$(phone dump | jq -r --arg id "$1" '.notes[] | select(.id == $id) | .files[0].sha256')" = "$2" ]; }
    wait_for 120 "fichier complet après la reprise, même empreinte" phone_file_sha "$id" "$sha"
    wait_for 30 "à jour des deux côtés" both_settled
    rm -f "$DATA.files/coupure.png"
}

scenario_notifications() {
    step "Aucune notification"
    local count
    count=$(adb -s "$SERIAL" shell dumpsys notification --noredact | tr -d '\r' | grep -c "NotificationRecord.*pkg=$PACKAGE")
    if [ "$count" = 0 ]; then pass "aucune notification de Notes"; else fail "$count notification(s) de Notes affichée(s)"; fi
    local services
    services=$(adb -s "$SERIAL" shell dumpsys activity services $PACKAGE | tr -d '\r')
    if grep -q "isForeground=true" <<<"$services"; then
        fail "un service au premier plan tourne"
    else pass "aucun service au premier plan"; fi
}

for scenario in "${SCENARIOS[@]}"; do
    if declare -F "scenario_$scenario" >/dev/null; then "scenario_$scenario"; else
        echo "Scénario inconnu : $scenario" >&2
        FAILED=$((FAILED + 1))
    fi
    # Without pairing, no other scenario can pass: each one would wait for all its timeouts
    if [ "${PAIRING_FAILED:-0}" = 1 ]; then
        echo "Appairage impossible : les scénarios suivants ne sont pas lancés" >&2
        break
    fi
done

echo
echo "Résultat : $PASSED vérifications réussies, $FAILED en échec"
[ "$FAILED" = 0 ]
