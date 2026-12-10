#!/usr/bin/env bash
# Essais de bout en bout de la synchronisation entre le Pixel 7 de test et l'app PC (sous-étapes 07
# et 18). Rejouable : un dossier de données d'essai pour le PC, des notes de test sur le téléphone.
#
#   scripts/sync-e2e.sh [--build] [--keep] [--usb] [--window] [--big-files] [scénario…]
#
#   --build   compile et installe le debug sur le téléphone, et le lanceur du PC, avant les essais
#   --keep    laisse l'app PC lancée et le téléphone appairé à la fin (pour regarder à la main)
#   --usb     le téléphone joint l'app PC par le câble (adb reverse) au lieu du Wi-Fi : les essais ne
#             dépendent plus de la qualité du réseau (un partage de connexion peut être très lent
#             ou couper, voir la sous-étape 07b). Port 47300 par défaut : ni règle ufw, ni conflit
#             avec une app PC déjà lancée sur 47231. Le téléphone doit rester connecté à un Wi-Fi
#             (Notes ne cherche pas le PC sans réseau local), n'importe lequel. Les appareils sont
#             séparés (scénarios « conflit », « coupure ») en retirant le renvoi du câble.
#   --window  l'app PC tourne comme sur le bureau (sous-étape 16) : lancée avec sa barre système,
#             sa fenêtre ouverte (sans prendre le clavier) puis fermée avant les essais ; les essais
#             vérifient donc la synchro de l'app restée en fond, fenêtre fermée. L'app est alors
#             sur un bus D-Bus privé, jamais celui de la session : un faux Plasma (barre système)
#             et un faux serveur de notifications (scripts/e2e-desktop/) y tiennent la place du
#             bureau ; le scénario « rappels » y vérifie la notification du PC
#   --big-files  en Wi-Fi, fait aussi les scénarios qui envoient un gros fichier (« app-tuee »,
#             « coupure », « document-20-pages ») : sautés sinon, un réseau qui perd des paquets les
#             rend très longs (« document-20-pages » nommé sur la ligne de commande est toujours fait)
#   scénarios (tous par défaut, dans cet ordre) :
#     appairage creation modification suppression listes deplacement conflit simultane etiquettes
#     pieces-jointes fichier audio documents document-retravail corbeille masquees editeur ouverte sauvegarde
#     rappels arriere-plan reouverture periodique app-tuee coupure document-20-pages notifications
#   (documents, archive/document-scanning : un document scanné sur le téléphone et un document importé
#   sur le PC, avec les fichiers de leurs pages et le texte lu ; une page retravaillée sur le PC,
#   « OCR à refaire », relue par le téléphone ; des pages changées des deux côtés, appareils
#   séparés. document-retravail (sous-étape 19) : une page du téléphone refaite par le PC depuis sa
#   photo (« Détecter », gris, tournée), son texte relu par l'OCR en fond du téléphone, trouvée des
#   deux côtés ; ordre et suppression sur le PC. document-20-pages : le temps de synchro d'un document
#   de 20 pages, dans chaque sens)
#   (audio, sous-étape 12 : un enregistrement fait par l'app PC, son micro remplacé par un son
#   synthétique, lu par le lecteur d'Android ; un enregistrement fait par l'encodeur du téléphone,
#   sans micro non plus, lu par le décodeur de l'app PC)
#
# Le téléphone est piloté par adb, sans toucher à l'écran : le récepteur SyncDebugReceiver des builds
# debug fait ce qu'un utilisateur ferait dans l'app (créer, modifier, supprimer…). Le PC est piloté
# par les commandes `--control` de l'app lancée sans fenêtre.
#
# Prérequis : Pixel 7 branché (jamais le Pixel 9a), même Wi-Fi que le laptop, ports 47231/tcp et
# 5353/udp ouverts dans ufw (sauf --usb), permission Réseau de Notes donnée sur le téléphone (le
# script la donne par adb). Code de sortie : 0 si tout passe, 1 sinon.
#
# Variables : ANDROID_SERIAL, NOTES_E2E_DIR (dossier de données d'essai du PC), NOTES_E2E_PORT (port
# de l'app PC : 47231 par défaut, 47300 avec --usb).
#
# Sur un Wi-Fi « mesuré » (partage de connexion), les tâches de fond du téléphone ne tournent pas :
# la fin du scénario « arriere-plan » (modification app fermée) échoue alors, c'est attendu.
#
# Le téléphone garde ses autres appairages (celui de l'utilisateur) : seul le PC d'essai est
# appairé puis oublié par le script.
set -uo pipefail

SERIAL=${ANDROID_SERIAL:-$PIXEL7_SERIAL}
FORBIDDEN=$PIXEL9A_SERIAL # Pixel 9a personnel : jamais
PACKAGE=com.klaver.notes
RECEIVER=$PACKAGE/.debug.SyncDebugReceiver
DATA=${NOTES_E2E_DIR:-/tmp/notes-sync-e2e}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LAUNCHER=$ROOT/desktop/build/launcher/notes-desktop
export JAVA_HOME=${JAVA_HOME:-$HOME/android-studio/jbr}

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
# Scénarios nommés sur la ligne de commande : faits même s'ils envoient de gros fichiers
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

# --- Téléphone ---

# phone <commande> [clé valeur]… : exécute une commande du récepteur de debug, rend sa réponse JSON
phone() {
    local command=$1
    shift
    # Une étiquette par appel (la fonction tourne souvent dans un sous-shell) : la réponse lue est la sienne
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
# La note seule (« note » du récepteur), vide si le téléphone ne l'a pas : un dump entier prend 6 s
# sur le Pixel 7 de test (26 documents), plus que ce que la plupart des vérifications attendent (22b, L4)
phone_note() { phone note id "$1" | jq -c '.note // empty'; }
# Ouvre Notes sur l'écran « Archives » (vide pendant les essais) : l'écran tactile du Pixel 7 de test
# envoie des appuis fantômes, toujours au même endroit, qui ouvriraient une note de la liste (une
# note qu'un éditeur change est tenue : la synchro ne la réécrit pas, ce qui fausserait les essais)
ARCHIVED=$(grep -h "^int id Archived " "$ROOT"/android/build/intermediates/runtime_symbol_list/debug/*/R.txt 2>/dev/null | awk '{print $4}' | head -1)
phone_open() {
    local extra=""
    [ -n "$ARCHIVED" ] && extra="--ei notallyx.intent.extra.FRAGMENT_TO_OPEN $((ARCHIVED))"
    adb -s "$SERIAL" shell "am start -n $PACKAGE/.presentation.activity.main.MainActivity $extra" >/dev/null 2>&1
}
phone_home() { adb -s "$SERIAL" shell input keyevent KEYCODE_HOME; }
phone_wifi() { adb -s "$SERIAL" shell "svc wifi $1"; }

# --- PC ---

pc() { "$LAUNCHER" --data-dir "$DATA" --control "$*" 2>/dev/null; }
pc_ok() { pc "$@" | sed '1{/^ok$/d}'; }
pc_note() { pc_ok "note get $1"; }
pc_status() { pc_ok status; }

# wait_for <secondes> <description> <commande…> : attend que la commande réussisse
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
# pc_change <id> <filtre jq> : la note du PC changée par le filtre, enregistrée (comme sa fenêtre)
pc_change() {
    local note
    note=$(pc_note "$1" | jq -c "$2") || return 1
    pc "note update $1 $note" | grep -q '^ok'
}
pc_lacks() { ! pc "note get $1" | grep -q '^ok'; }
phone_has() { [ "$(phone_note "$1" | jq -r "$2")" = "$3" ]; }
phone_lacks() { [ -z "$(phone_note "$1")" ]; }
# État du PC d'essai vu du téléphone (qui peut avoir d'autres appareils appairés)
phone_device() { phone status | jq -c --arg id "$PC_ID" '.devices[] | select(.id == $id)'; }
# Les éléments d'une liste, en lignes : ">" sous-tâche, "[x] " cochée (comme `phone create list`)
items_lines() { jq -r '[.items[] | (if .isChild then ">" else "" end) + (if .checked then "[x] " else "" end) + .body] | join("\n")'; }
pc_items() { [ "$(pc_note "$1" | items_lines)" = "$2" ]; }
phone_items() { [ "$(phone_note "$1" | items_lines)" = "$2" ]; }
pc_count() { pc_ok "data status" | jq -r .notes; }
phone_count() { phone dump | jq '.notes | length'; }
not_connected() { [ "$(pc_status | jq -r '.devices[0].connected')" = false ]; }
# Sépare les appareils, puis les réunit. En Wi-Fi : Wi-Fi du téléphone coupé. Par le câble : le
# renvoi est retiré et la liaison adb refaite (retirer le renvoi seul laisse le canal ouvert)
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

# --- Préparation ---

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
    # Par le câble : le port du téléphone est renvoyé vers celui de l'app PC, sur le laptop
    PORT=${NOTES_E2E_PORT:-47300}
    HOST_IP=127.0.0.1
    PC_OPTIONS=(--sync-port "$PORT" --no-discovery)
    adb -s "$SERIAL" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null || { echo "adb reverse impossible" >&2; exit 2; }
else
    PORT=${NOTES_E2E_PORT:-47231}
    HOST_IP=$(ip -4 -o addr show $WIFI_IFACE 2>/dev/null | awk '{print $4}' | cut -d/ -f1)
    [ -n "$HOST_IP" ] || { echo "Pas d'adresse Wi-Fi sur le laptop ($WIFI_IFACE)" >&2; exit 2; }
    PC_OPTIONS=(--sync-port "$PORT")
fi

# Jamais la configuration de l'utilisateur (démarrage avec la session…)
export XDG_CONFIG_HOME=$DATA.files/config

# --- Bureau d'essai (--window) : bus D-Bus privé, faux Plasma, faux serveur de notifications ---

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
    # L'app PC, et elle seule, parle à ce bus
    export DBUS_SESSION_BUS_ADDRESS=$BUS
    echo "  bus D-Bus privé, faux Plasma et faux serveur de notifications"
}
stop_fake_desktop() {
    [ ${#FAKE_PIDS[@]} -gt 0 ] || return 0
    # Les faux d'abord, le bus ensuite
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
    # --trial : dossier d'essai, où les commandes d'essai de --control sont acceptées (sous-étape 23)
    "$LAUNCHER" $mode --data-dir "$DATA" --trial "${PC_OPTIONS[@]}" >"$DATA.log" 2>&1 &
    PC_PID=$!
    for _ in $(seq 1 100); do
        pc status >/dev/null && break
        sleep 0.2
    done
    pc status >/dev/null || { echo "L'app PC ne démarre pas (voir $DATA.log)" >&2; exit 2; }
    [ $WINDOW = 1 ] || return 0
    # La fenêtre ouverte puis fermée : l'app reste dans la barre système, la synchro continue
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
        # Comme « Quitter » de la barre système (sans fenêtre : SIGTERM)
        if [ $WINDOW = 1 ]; then pc quit >/dev/null; else kill -TERM "$PC_PID" 2>/dev/null; fi
        wait "$PC_PID" 2>/dev/null
    fi
    PC_PID=""
}
cleanup() {
    [ -n "${STAY_ON:-}" ] && adb -s "$SERIAL" shell settings put global stay_on_while_plugged_in "$STAY_ON"
    if [ $KEEP = 0 ]; then
        # Les notes faites par ce passage sont supprimées du téléphone (avec leurs fichiers) ; celles
        # d'avant restent
        if [ -n "${INITIAL_IDS:-}" ]; then
            local id
            for id in $(phone dump | jq -r --argjson keep "$INITIAL_IDS" '[.notes[].id] - $keep | .[]'); do
                phone delete id "$id" >/dev/null
            done
        fi
        # Le PC d'essai seulement : les autres appairages du téléphone restent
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
# L'écran reste allumé pendant les essais (remis comme avant à la fin)
STAY_ON=$(adb -s "$SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')
adb -s "$SERIAL" shell svc power stayon usb
adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP
# Écran verrouillé (simple balayage sur le téléphone de test) : Notes s'ouvrirait derrière, sans être au
# premier plan, et le système figerait son processus au bout de quelques secondes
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
# (la sortie est lue en entier avant d'y chercher : avec pipefail, « grep -q » qui s'arrête au
# premier résultat ferait échouer la commande d'avant)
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
# Sans Wi-Fi, Notes ne cherche pas le PC, même par le câble : s'arrêter tout de suite, plutôt que de laisser
# chaque vérification attendre son délai (trois quarts d'heure pour les documents). Le téléphone ne rejoint
# jamais seul un réseau enregistré dont la « Connexion automatique » est désactivée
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
# Les notes du téléphone avant les essais (gardées à la fin, les autres supprimées)
# (seulement d'une réponse complète du téléphone : sans elle, rien n'est supprimé à la fin)
INITIAL_IDS=$(phone dump | jq -ce 'select(.ok == true and (.notes | type) == "array") | [.notes[].id]') || INITIAL_IDS=""
echo "  ${INITIAL_IDS:+$(jq length <<<"$INITIAL_IDS") notes sur le téléphone avant les essais (gardées)}"

# --- Scénarios ---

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
    # La première synchro envoie tout ce que le téléphone a déjà (notes et fichiers des essais d'avant)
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
    # Le PC coche une sous-tâche, ajoute une sous-tâche à « Lait » et monte « Lait » en tête
    pc_change "$id" '.items = [{body:"Lait"},{body:"Beurre",isChild:true}] + [.items[0], (.items[1] | .checked = true | .checkedTimestamp = 7), .items[2]] | .modifiedTimestamp = 7'
    expected=$'Lait\n>Beurre\nPain\n>[x] Complet\n>[x] Seigle'
    wait_for 5 "liste changée sur le PC : même ordre, sous-tâches, coches sur le téléphone" phone_items "$id" "$expected"
    # Le téléphone décoche, ajoute une tâche et sort « Beurre » de sa tâche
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
    # Tenue par un éditeur des deux côtés (un éditeur tient sa note tant qu'il a des changements non
    # enregistrés : ce que l'autre envoie attend), modifiée des deux côtés, puis rendue en même temps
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
    # Dix changements de suite de chaque côté, sur des notes différentes, pendant que l'autre écrit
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
    # Des noms propres à ce passage : les étiquettes des passages d'avant restent sur le téléphone
    local id run=$$
    id=$(phone create title "Étiquetée" label "Travail $run" | jq -r .id)
    wait_for 5 "étiquette de la note sur le PC" pc_has "$id" '.labels[0]' "Travail $run"
    phone rename-label label "Travail $run" to "Boulot $run" >/dev/null
    wait_for 5 "étiquette renommée sur le PC, dans la note" pc_has "$id" '.labels[0]' "Boulot $run"
    pc "label rename [\"Boulot $run\", \"Taf $run\"]" >/dev/null
    wait_for 5 "étiquette renommée sur le téléphone, dans la note" phone_has "$id" '.labels[0]' "Taf $run"
}

# Un PNG valide de la taille demandée (un pixel, puis du remplissage après la fin de l'image)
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
    # Le PC enregistre comme sa fenêtre (« Enregistrer un audio »), un son de 440 Hz à la place du micro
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

    # Le téléphone enregistre avec son encodeur (AAC, MPEG-4, comme MediaRecorder), un son de 660 Hz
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

# Une image inventée de <octets> octets, jamais deux fois la même (elle commence comme un JPEG)
make_jpeg() {
    printf '\xff\xd8\xff\xe0' >"$1"
    head -c "$2" /dev/urandom >>"$1"
}
new_page_id() { head -c 16 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
# Le document du téléphone tel que `dump` le donne : la note, les fichiers de ses pages, « à refaire »
phone_doc() { phone dump | jq -c --arg id "$1" '.notes[] | select(.id == $id)'; }
# same_pages <id> <nombre> : les mêmes pages, dans le même ordre, des deux côtés
same_pages() {
    local on_pc on_phone
    on_pc=$(pc_note "$1" | jq -cS '.pages // []')
    on_phone=$(phone_note "$1" | jq -cS '.pages // []')
    [ "$on_pc" = "$on_phone" ] && [ "$(jq length <<<"$on_pc")" = "$2" ]
}
# Chaque fichier des pages du document (photo, page traitée, PDF, texte lu) est sur le téléphone et
# sur le PC, avec la même empreinte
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

    # Importé sur le PC : une page, son texte écrit par le PC (comme à l'import d'un PDF)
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

    # Page retravaillée sur le PC : elle garde son texte et devient « OCR à refaire » (D25)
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

    # Pages changées des deux côtés, appareils séparés : rien ne se perd (D24)
    link_cut
    wait_for 60 "appareils séparés" not_connected
    local added turned cropped2
    added=$(phone page-add id "$id" pages 1 | jq -r '.pages[0]')
    phone page-move id "$id" page "$page2" index 0 >/dev/null
    turned=$(phone page-rework id "$id" page "$page1" rotation 270 | jq -r .processed)
    # Le PC retravaille la même page ensuite : son image est la plus récente (C1 de 21e)
    sleep 2
    make_jpeg "$DATA.files/cropped2.jpg" 100000
    cropped2=$(pc_ok "attachment add image $DATA.files/cropped2.jpg")
    pc "page rework $id $page1 $cropped2 180" >/dev/null
    link_restore
    phone_open
    # La deuxième page en tête, la première avec l'image du PC seule, la page ajoutée à la fin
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

# Une page faite sur le téléphone retravaillée sur le PC (sous-étape 19 de archive/document-scanning) : la
# page refaite depuis sa photo par le PC (« Détecter », gris, un quart de tour), son texte gardé et « à
# refaire » (D25), relue en fond par le téléphone, trouvée des deux côtés ; l'ordre et la suppression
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

    # Retravaillée sur le PC, depuis sa photo, comme « Retravailler la page » de l'onglet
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
    # Remise droite (une page tournée d'un quart se lit mal) : refaite encore, depuis la photo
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

    # Ordre et suppression sur le PC (les fonctions des outils de l'onglet)
    local added
    added=$(phone page-add id "$id" pages 1 | jq -r '.pages[0]')
    wait_for 30 "page ajoutée sur le téléphone arrivée sur le PC" pc_has "$id" '.pages | length' 2
    pc "page move $id $added 0" >/dev/null
    wait_for 30 "page placée en premier sur le PC, de même sur le téléphone" phone_has "$id" '.pages[0].id' "$added"
    pc "page remove $id $page1" >/dev/null
    wait_for 30 "page supprimée sur le PC, de même sur le téléphone" phone_has "$id" '.pages | length' 1
    wait_for 30 "à jour des deux côtés" both_settled
}

# seconds_since <date +%s.%N> : secondes écoulées, au dixième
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

    # Du téléphone vers le PC : 20 pages scannées (photo, page traitée, texte lu)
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

    # Du PC vers le téléphone : 20 pages importées (photo et page traitée)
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

# Corbeille et modification (B3 de 21f) : une liste et un document mis à la corbeille sur un appareil,
# leur titre changé puis du texte écrit sur l'autre ; ils sortent de la corbeille des deux côtés.
# Appareils séparés (la fusion les sort), puis connectés : déjà à la corbeille des deux côtés, écrits
# dans le vrai éditeur du téléphone (frappe par adb, champ du titre trouvé par uiautomator).
folder_of_phone() { phone_note "$1" | jq -r '.folder // "NOTES"'; }
out_of_bin() { pc_has "$1" '.folder // "NOTES"' NOTES && [ "$(folder_of_phone "$1")" = NOTES ]; }
in_bin_on_phone() { [ "$(folder_of_phone "$1")" = DELETED ]; }
# Où est la note sur chaque appareil (dossier, titre), quand une vérification échoue
bin_state() {
    echo "        PC : $(pc_note "$1" | jq -c '{folder: (.folder // "NOTES"), title, modifiedTimestamp}')"
    echo "        téléphone : $(phone_note "$1" | jq -c '{folder: (.folder // "NOTES"), title, modifiedTimestamp}')"
}
now_millis() { echo $(($(date +%s%N) / 1000000)); }
# Touche le champ de ressource <id> de l'écran du téléphone (Pixel 7 de test seulement)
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

# Les vrais éditeurs (sous-étape 27) : une note ouverte sans changement à enregistrer montre ce que
# l'autre appareil change, sans être refermée. Vu par les journaux des deux apps (une ligne sans
# rien de la note) ; l'éditeur du PC seulement avec --window.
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
    # Refermé sans changement : rien de plus écrit, les deux appareils ont la même note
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
    # Restaurée sur le PC, avec la vérification des doublons (le choix par défaut)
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
    # Restaurée sur le téléphone : sa propre sauvegarde, avec la vérification des doublons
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
    # Du PC vers le téléphone : un rappel demain, dont le téléphone pose l'alarme (autorisation des
    # alarmes exactes donnée comme l'éditeur la demande)
    adb -s "$SERIAL" shell appops set $PACKAGE SCHEDULE_EXACT_ALARM allow
    at=$(($(date +%s%3N) + 86400000))
    local pc_id
    pc_id=$(pc_ok "note create $(jq -cn --argjson at "$at" '{title:"Rappel du PC",reminders:[{id:1,dateTime:$at}],timestamp:1,modifiedTimestamp:1}')")
    wait_for 5 "rappel du PC sur le téléphone, même heure" phone_has "$pc_id" '.reminders[0].dateTime' "$at"
    # La sortie lue en entière avant d'y chercher : avec pipefail, « grep -q » qui s'arrête au premier
    # résultat faisait échouer la commande d'avant (141), l'alarme là ou non (22b, L4)
    phone_alarm() {
        local alarms
        alarms=$(adb -s "$SERIAL" shell dumpsys alarm | tr -d '\r' | grep -A3 "$PACKAGE")
        grep -q "origWhen $1" <<<"$alarms"
    }
    wait_for 10 "alarme posée sur le téléphone pour ce rappel" phone_alarm "$at"
    # Supprimée sur le PC : le téléphone retire l'alarme en recevant la suppression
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
    # Sur un Wi-Fi mesuré (partage de connexion), Android ne lance pas la tâche (réseau non mesuré
    # demandé) : la note part à la prochaine ouverture de Notes, ce qui n'est pas un échec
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
    # La tâche périodique de WorkManager, telle que le système la liste :
    #   JOB androidx.work.systemjobscheduler:u0a219/5: … #SyncWorker#@…@com.klaver.notes/…SystemJobService
    jobs=$(adb -s "$SERIAL" shell dumpsys jobscheduler 2>/dev/null | tr -d '\r' | grep -A25 "^ *JOB .*SyncWorker.*$PACKAGE/")
    if [ -n "$jobs" ]; then pass "tâche périodique planifiée"; else fail "aucune tâche de synchro planifiée"; fi
    if grep -q "NOT_METERED" <<<"$jobs"; then pass "elle demande un réseau non mesuré (Wi-Fi)"; else fail "elle ne demande pas le Wi-Fi"; fi
    # WorkManager refuse de lancer une tâche périodique avant son heure (même forcée par
    # « cmd jobscheduler run ») : la même tâche est lancée une fois, tout de suite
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
    # Coupé quand un dixième au moins est arrivé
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
    # Repris où il s'était arrêté : le fichier partiel ne repart jamais de zéro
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
    # Sans appairage, aucun autre scénario ne peut passer : chacun attendrait tous ses délais
    if [ "${PAIRING_FAILED:-0}" = 1 ]; then
        echo "Appairage impossible : les scénarios suivants ne sont pas lancés" >&2
        break
    fi
done

echo
echo "Résultat : $PASSED vérifications réussies, $FAILED en échec"
[ "$FAILED" = 0 ]
