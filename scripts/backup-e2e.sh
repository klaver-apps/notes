#!/usr/bin/env bash
# Essais de bout en bout des sauvegardes entre le Pixel 7 de test et l'app PC (sous-étape 15) :
# une sauvegarde du téléphone restaurée par le PC, et une sauvegarde du PC restaurée par le
# téléphone, sans perte.
#
#   scripts/backup-e2e.sh [--build] [--reset-phone]
#
#   --build        compile et installe le debug sur le téléphone, et le lanceur du PC, avant les essais
#   --reset-phone  fait aussi les essais qui vident Notes sur le téléphone (`pm clear`) : sauvegarde
#                  du PC restaurée sur un téléphone remis à neuf (les notes gardent leur identité),
#                  puis jeu d'essai du PC (avec mot de passe) restauré sur le téléphone et
#                  resauvegardé vers le PC. À la fin, le téléphone retrouve ses notes du début (par
#                  sa propre sauvegarde) ; ses appairages sont perdus. Seulement sur le Pixel 7 de
#                  test.
#
# Sans --reset-phone, rien n'est changé sur le téléphone : sa sauvegarde est restaurée sur un PC
# vide (mêmes notes, mêmes identités), la sauvegarde que le PC en fait est restaurée sur le
# téléphone avec la vérification des doublons (rien ne s'ajoute).
#
# Le téléphone est piloté par adb, sans toucher à l'écran (récepteur SyncDebugReceiver des builds
# debug : commandes backup-export, backup-restore, dump). Le PC par les commandes `--control` de
# l'app lancée sans fenêtre, sans réseau, sur des dossiers de données d'essai. Les sauvegardes
# passent par adb (push / run-as), jamais par le réseau.
#
# Code de sortie : 0 si tout passe, 1 sinon. Variables : ANDROID_SERIAL, NOTES_E2E_DIR.
set -uo pipefail

SERIAL=${ANDROID_SERIAL:-$PIXEL7_SERIAL}
TEST_PHONE=$PIXEL7_SERIAL
FORBIDDEN=$PIXEL9A_SERIAL # Pixel 9a personnel : jamais
PACKAGE=com.klaver.notes
RECEIVER=$PACKAGE/.debug.SyncDebugReceiver
WORK=${NOTES_E2E_DIR:-/tmp/notes-backup-e2e}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LAUNCHER=$ROOT/desktop/build/launcher/notes-desktop
export JAVA_HOME=${JAVA_HOME:-$HOME/android-studio/jbr}
# Jamais la configuration de l'utilisateur (démarrage avec la session…)
export XDG_CONFIG_HOME=$WORK/config

BUILD=0
RESET=0
for arg in "$@"; do
    case $arg in
    --build) BUILD=1 ;;
    --reset-phone) RESET=1 ;;
    *)
        echo "option inconnue : $arg" >&2
        exit 2
        ;;
    esac
done

if [ "$SERIAL" = "$FORBIDDEN" ]; then
    echo "Jamais sur le Pixel 9a." >&2
    exit 2
fi
if ! adb devices | grep -q "^$SERIAL[[:space:]]*device"; then
    echo "Téléphone $SERIAL non branché." >&2
    exit 2
fi
if [ $RESET = 1 ] && [ "$SERIAL" != "$TEST_PHONE" ]; then
    echo "--reset-phone vide les données de Notes : seulement sur le Pixel 7 de test." >&2
    exit 2
fi

if [ $BUILD = 1 ]; then
    (cd "$ROOT" && ANDROID_SERIAL=$SERIAL ./gradlew -q installDebug :desktop:launcher) || exit 1
fi

FAILED=0
PIDS=()
ok() { echo "  ok    $1"; }
ko() {
    echo "  ÉCHEC $1"
    FAILED=1
}
check() { # check <description> <commande…>
    local what=$1
    shift
    if "$@" >/dev/null 2>&1; then ok "$what"; else ko "$what"; fi
}

# --- Téléphone ---

phone() { # phone <commande> [--es clé valeur…] : la réponse (result.json)
    local tag="b$RANDOM$RANDOM" answer
    adb -s "$SERIAL" shell am broadcast -n "$RECEIVER" -a $PACKAGE.debug.SYNC \
        --es do "$1" --es tag "$tag" "${@:2}" >/dev/null
    for _ in $(seq 1 240); do
        answer=$(adb -s "$SERIAL" shell run-as $PACKAGE cat files/sync-debug/result.json 2>/dev/null)
        case $answer in *"\"tag\":\"$tag\""*)
            echo "$answer"
            return 0
            ;;
        esac
        sleep 0.5
    done
    echo "pas de réponse du téléphone à « $1 »" >&2
    return 1
}
phone_open() { # l'app lancée (sa base ouverte), puis l'accueil du téléphone
    adb -s "$SERIAL" shell am start -n $PACKAGE/.presentation.activity.main.MainActivity >/dev/null 2>&1
    sleep 4
    adb -s "$SERIAL" shell run-as $PACKAGE mkdir -p files/sync-debug
}
phone_push() { # phone_push <fichier local> : dans files/sync-debug/ de l'app
    local name
    name=$(basename "$1")
    adb -s "$SERIAL" push "$1" "/data/local/tmp/$name" >/dev/null &&
        adb -s "$SERIAL" shell "run-as $PACKAGE cp /data/local/tmp/$name files/sync-debug/$name" &&
        adb -s "$SERIAL" shell rm -f "/data/local/tmp/$name"
}
phone_pull() { # phone_pull <nom> <fichier local>
    adb -s "$SERIAL" exec-out run-as $PACKAGE cat "files/sync-debug/$1" >"$2"
}
phone_clean() {
    adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'rm -f files/sync-debug/*.zip'" 2>/dev/null
}

# --- PC ---

pc_start() { # pc_start <dossier> [options] : app sans fenêtre, sans réseau
    mkdir -p "$1"
    # --trial : dossier d'essai, où les commandes d'essai de --control sont acceptées (sous-étape 23)
    "$LAUNCHER" --headless --no-sync --data-dir "$1" --trial "${@:2}" >"$1.log" 2>&1 &
    PIDS+=($!)
    for _ in $(seq 1 60); do
        "$LAUNCHER" --data-dir "$1" --control "data status" >/dev/null 2>&1 && return 0
        sleep 0.5
    done
    echo "l'app PC ne démarre pas ($1.log)" >&2
    return 1
}
pc() { "$LAUNCHER" --data-dir "$1" --control "$2"; }
stop_all() {
    for pid in "${PIDS[@]}"; do kill -TERM "$pid" 2>/dev/null; done
    for pid in "${PIDS[@]}"; do wait "$pid" 2>/dev/null; done
    phone_clean
}
trap stop_all EXIT

# compare.py <a> <b> [--files] : mêmes notes sous les mêmes identités (dumps du téléphone ou du PC) ;
# les noms des fichiers des pièces jointes, que la restauration d'Android change, sont laissés de côté
compare() {
    python3 - "$@" <<'PY'
import json, sys

def load(path):
    text = open(path).read()
    if text.startswith("ok\n"):
        text = text.split("\n", 1)[1]
    return json.loads(text)

def strip(note):
    note = json.loads(json.dumps(note))
    for kind in ("images", "files"):
        for attachment in note.get(kind, []):
            attachment.pop("localName", None)
    for audio in note.get("audios", []):
        audio.pop("name", None)
    return note

a, b = load(sys.argv[1]), load(sys.argv[2])
notes_a = {n["id"]: strip(n["note"]) for n in a["notes"]}
notes_b = {n["id"]: strip(n["note"]) for n in b["notes"]}
if set(notes_a) != set(notes_b):
    sys.exit("identités différentes : %d et %d notes" % (len(notes_a), len(notes_b)))
different = [i for i in notes_a if notes_a[i] != notes_b[i]]
if different:
    sys.exit("notes différentes : %s" % different[:5])
print("%d notes identiques, mêmes identités" % len(notes_a))
PY
}

rm -rf "$WORK"
mkdir -p "$WORK/config"
cd "$WORK" || exit 1

echo "Téléphone → PC"
phone_open
phone dump >phone-before.json || exit 1
phone backup-export --es file phone.zip >/dev/null && phone_pull phone.zip "$WORK/phone.zip"
check "le téléphone écrit sa sauvegarde" test -s phone.zip
pc_start "$WORK/pc1" || exit 1
check "le PC la restaure" pc "$WORK/pc1" "backup restore $WORK/phone.zip"
pc "$WORK/pc1" "data dump" >pc1.json
if compare phone-before.json pc1.json; then ok "mêmes notes, mêmes identités"; else ko "notes du téléphone sur le PC"; fi

echo "PC → téléphone (qui a déjà ces notes)"
check "le PC écrit sa sauvegarde" pc "$WORK/pc1" "backup export $WORK/pc.zip"
phone_push "$WORK/pc.zip"
added=$(phone backup-restore --es file pc.zip)
case $added in *'"added":"0"'*) ok "restaurée avec la vérification des doublons : rien ne s'ajoute" ;; *) ko "doublons sur le téléphone : $added" ;; esac

if [ $RESET = 1 ]; then
    echo "PC → téléphone remis à neuf"
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/pc.zip"
    phone backup-restore --es file pc.zip >/dev/null
    phone dump >phone-restored.json
    if compare phone-before.json phone-restored.json; then ok "le téléphone retrouve ses notes, sous leurs identités"; else ko "notes restaurées sur le téléphone"; fi

    echo "Jeu d'essai du PC → téléphone → PC, avec mot de passe"
    pc_start "$WORK/pc2" --sample-data || exit 1
    pc "$WORK/pc2" "backup password s3cret" >/dev/null
    check "le PC écrit sa sauvegarde protégée" pc "$WORK/pc2" "backup export $WORK/sample.zip"
    pc "$WORK/pc2" "data dump" >pc2.json
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/sample.zip"
    wrong=$(phone backup-restore --es file sample.zip --es password faux)
    case $wrong in *'"added":"0"'*) ok "mauvais mot de passe : rien n'est restauré" ;; *) ko "mauvais mot de passe : $wrong" ;; esac
    right=$(phone backup-restore --es file sample.zip --es password s3cret)
    case $right in *'"added":"20"'*) ok "le téléphone restaure les 20 notes du PC" ;; *) ko "restauration sur le téléphone : $right" ;; esac
    phone backup-export --es file phone2.zip --es password autre >/dev/null && phone_pull phone2.zip "$WORK/phone2.zip"
    pc_start "$WORK/pc3" || exit 1
    check "le PC restaure la sauvegarde protégée du téléphone" \
        pc "$WORK/pc3" "$(printf 'backup restore %s\t%s' "$WORK/phone2.zip" autre)"
    pc "$WORK/pc3" "data dump" >pc3.json
    if compare pc2.json pc3.json; then ok "aller-retour PC → téléphone → PC sans perte"; else ko "aller-retour PC → téléphone → PC"; fi

    echo "Le téléphone retrouve ses notes du début"
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/phone.zip"
    phone backup-restore --es file phone.zip >/dev/null
    phone dump >phone-final.json
    if compare phone-before.json phone-final.json; then ok "notes du début, sous leurs identités"; else ko "notes du début"; fi
fi

adb -s "$SERIAL" shell input keyevent KEYCODE_HOME
if [ $FAILED = 0 ]; then echo "Tout passe."; else echo "Des essais échouent (journaux : $WORK/*.log)."; fi
exit $FAILED
