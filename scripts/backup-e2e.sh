#!/usr/bin/env bash
# Essais de bout en bout des sauvegardes entre le Pixel 7 de test et l'app PC (sous-étape 15) :
# une sauvegarde du téléphone restaurée par le PC, et une sauvegarde du PC restaurée par le
# téléphone, sans perte. Avec des documents (archive/document-scanning, sous-étape 07) : un document
# scanné sur le téléphone (deux pages lues, un PDF importé de trois pages) et un document fait sur
# le PC (une page lue, un PDF de deux pages) vont dans les sauvegardes avec les fichiers de leurs
# pages et leurs textes, et en reviennent entiers ; un document que le téléphone a changé depuis
# la sauvegarde n'est jamais écrasé (celui de la sauvegarde s'ajoute à côté).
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
# Sans --reset-phone, le téléphone retrouve à la fin les notes qu'il avait : sa sauvegarde est
# restaurée sur un PC vide (mêmes notes, mêmes identités), la sauvegarde que le PC en fait est
# restaurée sur le téléphone avec la vérification des doublons (rien ne s'ajoute que le document
# du PC et le document changé entre-temps). Les documents d'essai créés sur le téléphone sont
# supprimés à la fin (il en reste les traces de suppression).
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
    local tag="b$RANDOM$RANDOM" answer extras="" arg
    # Chaque valeur entre apostrophes : le shell du téléphone couperait un titre aux espaces
    for arg in "${@:2}"; do extras+=" '${arg//\'/}'"; done
    adb -s "$SERIAL" shell "am broadcast -n $RECEIVER -a $PACKAGE.debug.SYNC --es do $1 --es tag $tag$extras" >/dev/null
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
pc_ok() { pc "$1" "$2" 2>/dev/null | sed '1{/^ok$/d}'; } # la réponse sans sa ligne « ok »
stop_all() {
    for pid in "${PIDS[@]}"; do kill -TERM "$pid" 2>/dev/null; done
    for pid in "${PIDS[@]}"; do wait "$pid" 2>/dev/null; done
    phone_clean
    # L'écran du téléphone comme avant les essais
    [ -n "${STAY_ON:-}" ] && adb -s "$SERIAL" shell settings put global stay_on_while_plugged_in "$STAY_ON"
}
trap stop_all EXIT
# Notes au premier plan sur le téléphone ? (la sortie est lue en entier avant d'y chercher : avec
# pipefail, « grep -q » qui s'arrête au premier résultat ferait échouer la commande d'avant)
phone_front() {
    local activities
    activities=$(adb -s "$SERIAL" shell dumpsys activity activities | tr -d '\r')
    grep -q "topResumedActivity=.*$PACKAGE/" <<<"$activities"
}

# compare <a> <b> [--read-texts] : mêmes notes sous les mêmes identités (dumps du téléphone ou du PC) ;
# les noms des fichiers des pièces jointes, que la restauration d'Android change, sont laissés de côté.
# --read-texts : sans le texte des pages de documents qui en attendaient un dans <a> (aucun, plus celui
# de la page, ou partiel) : l'OCR du téléphone les lit après une restauration (P18 de 21c)
compare() {
    python3 - "$@" <<'PY'
import json, sys

def needs_text(page):
    if page.get("kind") == "PDF":
        fingerprint = (page.get("original") or {}).get("localName", "")
    else:
        fingerprint = page.get("processed") or (page.get("original") or {}).get("localName", "")
    text = page.get("text")
    return bool(fingerprint) and (text is None or text.get("source") != fingerprint or bool(text.get("partial")))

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
if "--read-texts" in sys.argv:
    for i, note in notes_a.items():
        to_read = {p["id"] for p in note.get("pages", []) if needs_text(p)}
        for page in note.get("pages", []) + notes_b[i].get("pages", []):
            if page["id"] in to_read:
                page.pop("text", None)
different = [i for i in notes_a if notes_a[i] != notes_b[i]]
if different:
    sys.exit("notes différentes : %s" % different[:5])
print("%d notes identiques, mêmes identités" % len(notes_a))
PY
}

# --- Documents (archive/document-scanning) ---

# pages_to_read <dump> : les pages des documents qui attendent leur texte (comme NotePage.needsText)
pages_to_read() {
    sed '1{/^ok$/d}' "$1" | jq '[.notes[].note | select(.type == "DOCUMENT") | .pages[]
        | (if .kind == "PDF" then .original.localName else (.processed // .original.localName) end) as $f
        | select(($f // "") != "" and (.text == null or .text.source != $f or .text.partial == true))] | length'
}
# wait_phone_texts <dump> : attend (2 min au plus) que l'OCR du téléphone ait lu toutes les pages ;
# le dernier dump du téléphone dans <dump>
wait_phone_texts() {
    for _ in $(seq 1 60); do
        phone dump >"$1" || return 1
        [ "$(pages_to_read "$1")" = 0 ] && return 0
        sleep 2
    done
    return 1
}

# page_files <dump> <identité> [--sha-only] : les fichiers des pages du document (photo, page
# traitée, PDF, texte lu), un par ligne, « genre nom empreinte » ; échoue si l'un manque. Lit un
# dump du téléphone (pageFiles) comme un dump du PC (pages de la note et table des fichiers).
# --sha-only : sans les noms, pour un document restauré comme un autre document (fichiers à lui).
page_files() {
    python3 - "$@" <<'PY'
import json, sys

def load(path):
    text = open(path).read()
    if text.startswith("ok\n"):
        text = text.split("\n", 1)[1]
    return json.loads(text)

dump, wanted, sha_only = load(sys.argv[1]), sys.argv[2], "--sha-only" in sys.argv
entry = next((n for n in dump["notes"] if n["id"] == wanted), None)
if entry is None:
    sys.exit("pas de note %s" % wanted)
if "pageFiles" in entry:
    files = [(f["kind"], f["name"], f.get("sha256")) for f in entry["pageFiles"]]
else:
    known = {(a["kind"], a["name"]): a["sha256"] for a in dump.get("attachments", [])}
    named = []
    for page in entry["note"].get("pages", []):
        kind = "FILE" if page.get("kind") == "PDF" else "IMAGE"
        if page.get("original"):
            named.append((kind, page["original"]["localName"]))
        if page.get("processed"):
            named.append(("IMAGE", page["processed"]))
        if (page.get("text") or {}).get("file"):
            named.append(("FILE", page["text"]["file"]))
    files = [(kind, name, known.get((kind, name))) for kind, name in named]
if not files or any(sha is None for _, _, sha in files):
    sys.exit("fichier de page absent")
print("\n".join(sorted(
    ("%s %s" % (kind, sha)) if sha_only else ("%s %s %s" % (kind, name, sha))
    for kind, name, sha in files
)))
PY
}
# same_page_files <dump> <dump> <identité> : mêmes fichiers, mêmes noms, mêmes empreintes
same_page_files() {
    local a b
    a=$(page_files "$1" "$3") && b=$(page_files "$2" "$3") && [ -n "$a" ] && [ "$a" = "$b" ]
}
# zip_has_page_files <zip> <dump> <identité> : chaque fichier des pages est dans la sauvegarde
zip_has_page_files() {
    local names kind name folder
    names=$(unzip -Z1 "$1") || return 1
    while read -r kind name _; do
        [ -n "$name" ] || return 1
        folder=Images
        [ "$kind" = FILE ] && folder=Files
        grep -qxF "$folder/$name" <<<"$names" || return 1
    done < <(page_files "$2" "$3")
}
# note_of <dump> <identité> : la note, telle que les appareils l'échangent
note_of() { sed '1{/^ok$/d}' "$1" | jq -cS --arg id "$2" '.notes[] | select(.id == $id) | .note'; }
ids_of() { sed '1{/^ok$/d}' "$1" | jq -r '.notes[].id' | sort; }
phone_finds() { [ "$(phone search --es keyword "$1" | jq -r --arg t "$2" '.titles | index($t) != null')" = true ]; }
pc_finds() { [ "$(pc_ok "$1" "data search $2" | jq -r --arg t "$3" 'index($t) != null')" = true ]; }
new_page_id() { head -c 16 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
# pc_document <dossier> : un document fait sur le PC, comme à l'import : une image traitée et lue,
# un PDF de deux pages et son texte ; rend son identité
pc_document() {
    local dir=$1 original processed pdf page pdf_page id
    mkdir -p "$WORK/files"
    printf '\xff\xd8\xff\xe0' >"$WORK/files/original.jpg"
    head -c 300000 /dev/urandom >>"$WORK/files/original.jpg"
    printf '\xff\xd8\xff\xe0' >"$WORK/files/processed.jpg"
    head -c 120000 /dev/urandom >>"$WORK/files/processed.jpg"
    printf '%%PDF-1.4\n' >"$WORK/files/import.pdf"
    head -c 200000 /dev/urandom >>"$WORK/files/import.pdf"
    original=$(pc_ok "$dir" "attachment add image $WORK/files/original.jpg")
    processed=$(pc_ok "$dir" "attachment add image $WORK/files/processed.jpg")
    pdf=$(pc_ok "$dir" "attachment add file $WORK/files/import.pdf")
    page=$(new_page_id)
    pdf_page=$(new_page_id)
    id=$(pc_ok "$dir" "note create $(jq -cn --arg o "$original" --arg p "$processed" --arg f "$pdf" \
        --arg page "$page" --arg pdf "$pdf_page" \
        '{type:"DOCUMENT",title:"Importé sur le PC",body:"Garage",timestamp:1,modifiedTimestamp:1,pages:[
            {id:$page,original:{localName:$o,originalName:"scan.jpg",mimeType:"image/jpeg"},processed:$p,settings:{rotation:90}},
            {id:$pdf,kind:"PDF",original:{localName:$f,originalName:"devis.pdf",mimeType:"application/pdf"},pageCount:2}]}')")
    pc "$dir" "page text $id $page Facture du garagiste" >/dev/null
    pc "$dir" "page text $id $pdf_page Devis des pneus" >/dev/null
    echo "$id"
}

rm -rf "$WORK"
mkdir -p "$WORK/config"
cd "$WORK" || exit 1

# L'écran reste allumé pendant les essais (remis comme avant à la fin). Écran verrouillé (simple
# balayage sur le téléphone de test) : Notes s'ouvrirait derrière, et le système figerait son processus
STAY_ON=$(adb -s "$SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')
adb -s "$SERIAL" shell svc power stayon usb
adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP
adb -s "$SERIAL" shell wm dismiss-keyguard

echo "Téléphone → PC"
phone_open
phone_front || {
    echo "Notes n'est pas au premier plan sur le téléphone (écran verrouillé ?)" >&2
    exit 2
}
phone dump >phone-start.json || exit 1
# Un document scanné sur le téléphone : deux pages lues, un PDF importé de trois pages et son texte
made=$(phone document --es title "Scan du téléphone" --es body "Contrat" --es pages 2 --es pdf 3 --es text "Assurance habitation")
DOC=$(jq -r '.id // empty' <<<"$made")
PAGE1=$(jq -r '.pages[0] // empty' <<<"$made")
if [ -n "$DOC" ]; then ok "document d'essai sur le téléphone (deux pages scannées, un PDF de trois pages, leurs textes)"; else ko "document d'essai sur le téléphone : $made"; fi
phone dump >phone-before.json || exit 1
phone backup-export --es file phone.zip >/dev/null && phone_pull phone.zip "$WORK/phone.zip"
check "le téléphone écrit sa sauvegarde" test -s phone.zip
# 8 fichiers : deux photos, les deux pages faites d'elles, leurs deux textes, le PDF et son texte
check "les 8 fichiers des pages du document sont dans la sauvegarde (photos, pages, PDF, textes)" \
    eval 'zip_has_page_files phone.zip phone-before.json "$DOC" && [ "$(page_files phone-before.json "$DOC" | wc -l)" = 8 ]'
pc_start "$WORK/pc1" || exit 1
check "le PC la restaure" pc "$WORK/pc1" "backup restore $WORK/phone.zip"
pc "$WORK/pc1" "data dump" >pc1.json
if compare phone-before.json pc1.json; then ok "mêmes notes, mêmes identités (le document avec ses pages)"; else ko "notes du téléphone sur le PC"; fi
check "fichiers des pages du document sur le PC, mêmes noms, mêmes empreintes" same_page_files phone-before.json pc1.json "$DOC"
check "texte lu par le téléphone trouvé par la recherche du PC" pc_finds "$WORK/pc1" habitation "Scan du téléphone"
check "texte du PDF trouvé par la recherche du PC" pc_finds "$WORK/pc1" pdf "Scan du téléphone"

echo "PC → téléphone (qui a déjà ces notes)"
PC_DOC=$(pc_document "$WORK/pc1")
pc "$WORK/pc1" "data dump" >pc1-document.json
check "document d'essai sur le PC (une page lue, un PDF de deux pages)" page_files pc1-document.json "$PC_DOC"
check "le PC écrit sa sauvegarde" pc "$WORK/pc1" "backup export $WORK/pc.zip"
check "les fichiers des pages des deux documents sont dans la sauvegarde du PC" \
    eval 'zip_has_page_files pc.zip pc1-document.json "$DOC" && zip_has_page_files pc.zip pc1-document.json "$PC_DOC"'
# Depuis sa sauvegarde, le téléphone a retravaillé une page de son document
phone page-rework --es id "$DOC" --es page "$PAGE1" --es rotation 270 >/dev/null
phone dump >phone-changed.json
phone_push "$WORK/pc.zip"
added=$(phone backup-restore --es file pc.zip)
case $added in *'"added":"2"'*) ok "restaurée avec la vérification des doublons : seuls s'ajoutent le document du PC et le document d'avant le retravail" ;; *) ko "notes ajoutées sur le téléphone : $added" ;; esac
phone dump >phone-after.json
if [ "$(sed '1{/^ok$/d}' phone-changed.json | jq -cS --arg id "$DOC" '.notes[] | select(.id == $id)')" = \
    "$(sed '1{/^ok$/d}' phone-after.json | jq -cS --arg id "$DOC" '.notes[] | select(.id == $id)')" ]; then
    ok "le document changé sur le téléphone n'est pas écrasé (mêmes pages, mêmes fichiers)"
else ko "le document du téléphone a changé pendant la restauration"; fi
if [ "$(note_of pc1-document.json "$PC_DOC")" = "$(note_of phone-after.json "$PC_DOC")" ]; then
    ok "document du PC sur le téléphone, sous son identité, mêmes pages"
else ko "document du PC sur le téléphone"; fi
check "fichiers de ses pages sur le téléphone, mêmes noms, mêmes empreintes" same_page_files pc1-document.json phone-after.json "$PC_DOC"
check "texte écrit sur le PC trouvé par la recherche du téléphone" phone_finds garagiste "Importé sur le PC"
check "texte de son PDF trouvé par la recherche du téléphone" phone_finds pneus "Importé sur le PC"
# Le document de la sauvegarde, à côté de celui que le téléphone a changé : un autre document
COPY=$(comm -13 <(ids_of phone-changed.json) <(ids_of phone-after.json) | grep -vx "$PC_DOC")
if [ "$(wc -w <<<"$COPY")" = 1 ] &&
    [ "$(note_of phone-after.json "$COPY" | jq -c '[.type, .title, [.pages[].id]]')" = "$(note_of phone-before.json "$DOC" | jq -c '[.type, .title, [.pages[].id]]')" ] &&
    [ "$(page_files phone-after.json "$COPY" --sha-only)" = "$(page_files phone-before.json "$DOC" --sha-only)" ]; then
    ok "document de la sauvegarde ajouté à côté, entier : autre identité, ses 8 fichiers à lui, mêmes empreintes"
else ko "document de la sauvegarde à côté du document changé : $COPY"; fi
if [ -z "$(comm -12 <(page_files phone-after.json "$COPY" | cut -d' ' -f2 | sort) <(page_files phone-after.json "$DOC" | cut -d' ' -f2 | sort))" ]; then
    ok "aucun fichier partagé entre les deux documents"
else ko "fichiers partagés entre le document changé et le document restauré"; fi
again=$(phone backup-restore --es file pc.zip)
case $again in *'"added":"0"'*) ok "restaurée une deuxième fois : rien ne s'ajoute" ;; *) ko "doublons sur le téléphone : $again" ;; esac

if [ $RESET = 1 ]; then
    echo "PC → téléphone remis à neuf"
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/pc.zip"
    phone backup-restore --es file pc.zip >/dev/null
    phone dump >phone-restored.json
    if compare pc1-document.json phone-restored.json; then ok "le téléphone retrouve ses notes et le document du PC, sous leurs identités"; else ko "notes restaurées sur le téléphone"; fi
    check "fichiers des pages des deux documents sur le téléphone, mêmes noms, mêmes empreintes" \
        eval 'same_page_files pc1-document.json phone-restored.json "$DOC" && same_page_files pc1-document.json phone-restored.json "$PC_DOC"'
    check "les deux documents sont trouvés par le texte de leurs pages" \
        eval 'phone_finds habitation "Scan du téléphone" && phone_finds pneus "Importé sur le PC"'

    echo "Jeu d'essai du PC → téléphone → PC, avec mot de passe"
    pc_start "$WORK/pc2" --sample-data || exit 1
    SAMPLE_DOC=$(pc_document "$WORK/pc2")
    pc "$WORK/pc2" "backup password s3cret" >/dev/null
    check "le PC écrit sa sauvegarde protégée" pc "$WORK/pc2" "backup export $WORK/sample.zip"
    pc "$WORK/pc2" "data dump" >pc2.json
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/sample.zip"
    wrong=$(phone backup-restore --es file sample.zip --es password faux)
    case $wrong in *'"added":"0"'*) ok "mauvais mot de passe : rien n'est restauré" ;; *) ko "mauvais mot de passe : $wrong" ;; esac
    right=$(phone backup-restore --es file sample.zip --es password s3cret)
    # Toutes les notes du jeu d'essai (son nombre change avec lui) et le document fait sur le PC
    SAMPLE_COUNT=$(sed '1{/^ok$/d}' pc2.json | jq '.notes | length')
    case $right in *"\"added\":\"$SAMPLE_COUNT\""*) ok "le téléphone restaure les $SAMPLE_COUNT notes du PC (jeu d'essai et document)" ;; *) ko "restauration sur le téléphone ($SAMPLE_COUNT notes attendues) : $right" ;; esac
    # L'OCR du téléphone lit alors les pages restaurées sans texte (ou au texte partiel) : la sauvegarde
    # suivante est faite une fois qu'il a fini, pour comparer ce qu'il a lu
    if wait_phone_texts phone-sample.json; then ok "le téléphone lit les pages des documents restaurés qui n'avaient pas de texte"; else ko "pages encore à lire sur le téléphone : $(pages_to_read phone-sample.json)"; fi
    phone backup-export --es file phone2.zip --es password autre >/dev/null && phone_pull phone2.zip "$WORK/phone2.zip"
    pc_start "$WORK/pc3" || exit 1
    check "le PC restaure la sauvegarde protégée du téléphone" \
        pc "$WORK/pc3" "$(printf 'backup restore %s\t%s' "$WORK/phone2.zip" autre)"
    pc "$WORK/pc3" "data dump" >pc3.json
    if compare phone-sample.json pc3.json; then ok "les notes du téléphone sur le PC, textes lus par le téléphone compris"; else ko "notes du téléphone sur le PC"; fi
    if compare pc2.json pc3.json --read-texts; then ok "aller-retour PC → téléphone → PC sans perte (hors textes lus par le téléphone)"; else ko "aller-retour PC → téléphone → PC"; fi
    check "le document revient avec les fichiers de ses pages, mêmes noms, mêmes empreintes" same_page_files pc2.json pc3.json "$SAMPLE_DOC"
    check "et il est trouvé par le texte de ses pages" pc_finds "$WORK/pc3" pneus "Importé sur le PC"

    echo "Le téléphone retrouve ses notes du début"
    adb -s "$SERIAL" shell pm clear $PACKAGE >/dev/null
    phone_open
    phone_push "$WORK/phone.zip"
    phone backup-restore --es file phone.zip >/dev/null
    phone dump >phone-final.json
    if compare phone-before.json phone-final.json; then ok "notes du début, sous leurs identités"; else ko "notes du début"; fi
fi

# Ménage : les documents d'essai créés sur le téléphone sont supprimés, avec leurs fichiers
phone dump >phone-end.json
for id in $(comm -13 <(ids_of phone-start.json) <(ids_of phone-end.json)); do
    phone delete --es id "$id" >/dev/null
done
phone dump >phone-clean.json
if [ "$(ids_of phone-start.json)" = "$(ids_of phone-clean.json)" ]; then ok "documents d'essai supprimés du téléphone : il a ses notes du début"; else ko "ménage du téléphone"; fi

adb -s "$SERIAL" shell input keyevent KEYCODE_HOME
if [ $FAILED = 0 ]; then echo "Tout passe."; else echo "Des essais échouent (journaux : $WORK/*.log)."; fi
exit $FAILED
