#!/usr/bin/env bash
# Essais de bout en bout de la synchronisation entre le Pixel 7 de test et l'app PC (sous-étape 07).
# Rejouable : un dossier de données d'essai pour le PC, des notes de test sur le téléphone.
#
#   scripts/sync-e2e.sh [--build] [--keep] [--usb] [--window] [scénario…]
#
#   --build   compile et installe le debug sur le téléphone, et le lanceur du PC, avant les essais
#   --keep    laisse l'app PC lancée et le téléphone appairé à la fin (pour regarder à la main)
#   --usb     le téléphone joint l'app PC par le câble (adb reverse) au lieu du Wi-Fi : les essais ne
#             dépendent plus de la qualité du réseau (un partage de connexion peut être très lent
#             ou couper, voir la sous-étape 07b). Port 47300 par défaut : ni règle ufw, ni conflit
#             avec une app PC déjà lancée sur 47231. Le Wi-Fi du téléphone doit rester allumé (Notes
#             ne cherche pas le PC sur le réseau mobile seul). Le scénario « conflit » est sauté (il
#             sépare les appareils en coupant le Wi-Fi).
#   --window  l'app PC tourne comme sur le bureau (sous-étape 16) : lancée avec sa barre système,
#             sa fenêtre ouverte (sans prendre le clavier) puis fermée avant les essais ; les essais
#             vérifient donc la synchro de l'app restée en fond, fenêtre fermée
#   scénarios (tous par défaut, dans cet ordre) :
#     appairage creation modification suppression conflit etiquettes pieces-jointes audio masquees
#     editeur arriere-plan periodique app-tuee notifications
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
SCENARIOS=()
for arg in "$@"; do
    case $arg in
    --build) BUILD=1 ;;
    --keep) KEEP=1 ;;
    --usb) USB=1 ;;
    --window) WINDOW=1 ;;
    *) SCENARIOS+=("$arg") ;;
    esac
done
[ ${#SCENARIOS[@]} -gt 0 ] || SCENARIOS=(appairage creation modification suppression conflit
    etiquettes pieces-jointes audio masquees editeur arriere-plan periodique app-tuee notifications)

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
phone_note() { phone dump | jq -c --arg id "$1" '.notes[] | select(.id == $id) | .note'; }
# Ouvre Notes sur l'écran « Archives » (vide pendant les essais) : l'écran tactile du Pixel 7 de test
# envoie des appuis fantômes, toujours au même endroit, qui ouvriraient une note de la liste (une
# note ouverte dans l'éditeur n'est pas réécrite par la synchro, ce qui fausserait les essais)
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
pc_lacks() { ! pc "note get $1" | grep -q '^ok'; }
phone_has() { [ "$(phone_note "$1" | jq -r "$2")" = "$3" ]; }
phone_lacks() { [ -z "$(phone_note "$1")" ]; }
both_settled() {
    [ "$(pc_status | jq -r '.devices[0].upToDate')" = true ] &&
        [ "$(phone status | jq -r '.devices[0].upToDate')" = true ]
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

PC_PID=""
start_pc() {
    local mode=--headless
    [ $WINDOW = 1 ] && mode=--background
    "$LAUNCHER" $mode --data-dir "$DATA" "${PC_OPTIONS[@]}" >"$DATA.log" 2>&1 &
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
        phone unpair >/dev/null 2>&1
        stop_pc
        rm -rf "$DATA" "$DATA.log" "$DATA.files"
        [ $USB = 1 ] && adb -s "$SERIAL" reverse --remove "tcp:$PORT" >/dev/null 2>&1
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

# --- Scénarios ---

scenario_appairage() {
    step "Appairage"
    if [ "$(phone status | jq -r --arg id "$PC_ID" '[.devices[] | select(.id == $id)] | length')" = 1 ] &&
        [ "$(pc_status | jq '.devices | length')" = 1 ]; then
        pass "déjà appairés"
    else
        phone unpair >/dev/null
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

scenario_conflit() {
    step "Conflit (même note modifiée des deux côtés, téléphone hors Wi-Fi)"
    if [ $USB = 1 ]; then
        # Par le câble, couper le Wi-Fi ne sépare pas les deux appareils : le canal reste ouvert
        echo "  (sauté avec --usb : ce scénario a besoin que le téléphone joigne le PC par le Wi-Fi)"
        return 0
    fi
    local id
    id=$(phone create title "Conflit" body "début" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .title Conflit
    phone_wifi disable
    sleep 3
    phone append id "$id" body "écrit sur le téléphone hors ligne" >/dev/null
    pc "note update $id $(jq -cn '{title:"Conflit",body:"écrit sur le PC pendant ce temps\ndébut",modifiedTimestamp:5}')" >/dev/null
    phone_wifi enable
    phone_open
    local expected=$'écrit sur le PC pendant ce temps\ndébut\nécrit sur le téléphone hors ligne'
    wait_for 60 "les deux modifications sont sur le PC" pc_has "$id" .body "$expected"
    wait_for 10 "les deux modifications sont sur le téléphone" phone_has "$id" .body "$expected"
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

scenario_masquees() {
    step "Notes masquées"
    local id
    id=$(phone create title "Masquée" body "secret" hidden true | jq -r .id)
    wait_for 5 "note masquée sur le PC, masquée aussi" pc_has "$id" .hidden true
    if grep -rqs "Masquée" "$DATA" --include='*' 2>/dev/null; then fail "le titre de la note masquée est en clair dans le dossier du PC"; else
        pass "rien de la note masquée en clair dans le dossier de données du PC"
    fi
}

scenario_editeur() {
    step "Note ouverte dans l'éditeur du téléphone (la version du PC attend)"
    local id
    id=$(phone create title "En cours d'édition" body "un" | jq -r .id)
    wait_for 5 "note arrivée sur le PC" pc_has "$id" .body un
    phone edit-begin id "$id" >/dev/null
    pc "note update $id $(jq -cn '{title:"En cours d'"'"'édition",body:"un\ndeux (PC)",modifiedTimestamp:9}')" >/dev/null
    sleep 3
    if phone_has "$id" .body un; then pass "la note ouverte n'est pas réécrite sous l'éditeur"; else fail "la note ouverte a été réécrite"; fi
    phone update id "$id" body $'zéro (téléphone)\nun' >/dev/null
    phone edit-end id "$id" >/dev/null
    local expected=$'zéro (téléphone)\nun\ndeux (PC)'
    wait_for 10 "éditeur fermé : fusion sur le téléphone" phone_has "$id" .body "$expected"
    wait_for 10 "et sur le PC" pc_has "$id" .body "$expected"
}

scenario_arriere-plan() {
    step "Sortie de Notes après une modification, puis modification app fermée"
    phone_open
    sleep 1
    local id
    id=$(phone create title "Juste avant de quitter" | jq -r .id)
    phone_home
    wait_for 8 "la note part à la sortie de l'app" pc_has "$id" .title "Juste avant de quitter"
    not_connected() { [ "$(pc_status | jq -r '.devices[0].connected')" = false ]; }
    wait_for 20 "canal fermé une fois l'app quittée" not_connected
    sleep 2
    id=$(phone create title "App en arrière-plan" | jq -r .id)
    wait_for 60 "modification faite app fermée : envoyée par une tâche, sans ouvrir l'app" pc_has "$id" .title "App en arrière-plan"
}

scenario_periodique() {
    step "Synchro périodique (app fermée)"
    phone_home
    not_connected() { [ "$(pc_status | jq -r '.devices[0].connected')" = false ]; }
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

scenario_app-tuee() {
    step "App tuée en pleine synchro (gros fichier), reprise ensuite"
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
done

echo
echo "Résultat : $PASSED vérifications réussies, $FAILED en échec"
[ "$FAILED" = 0 ]
