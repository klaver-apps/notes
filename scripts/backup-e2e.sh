#!/usr/bin/env bash
# End-to-end trials of the backups between the test Pixel 7 and the Linux app (sous-étape 15):
# a backup of the phone restored by the computer, and a backup of the computer restored by the
# phone, without loss. With documents (archive/document-scanning, sous-étape 07): a document
# scanned on the phone (two recognised pages, an imported three-page PDF) and a document made on
# the computer (one recognised page, a two-page PDF) go into the backups with the files of their
# pages and their texts, and come back whole; a document that the phone changed since the backup
# is never overwritten (the one from the backup is added next to it).
#
#   scripts/backup-e2e.sh [--build] [--reset-phone]
#
#   --build        builds and installs the debug build on the phone, and the computer's launcher,
#                  before the trials
#   --reset-phone  also runs the trials that wipe Notes on the phone (`pm clear`): backup of the
#                  computer restored on a phone reset to new (the notes keep their identity), then
#                  the computer's sample data (with a password) restored on the phone and backed up
#                  again to the computer. At the end, the phone gets back its notes from the start
#                  (through its own backup); its pairings are lost. Only on the test Pixel 7.
#
# Without --reset-phone, the phone gets back at the end the notes it had: its backup is restored
# on an empty computer (same notes, same identities), the backup the computer makes of it is
# restored on the phone with the duplicate check (nothing is added but the computer's document
# and the document changed in the meantime). The trial documents created on the phone are
# deleted at the end (their deletion traces remain).
#
# The phone is driven by adb, without touching the screen (SyncDebugReceiver receiver of the debug
# builds: backup-export, backup-restore, dump commands). The computer through the `--control`
# commands of the app launched without a window, without network, on trial data folders. The
# backups go through adb (push / run-as), never through the network.
#
# Exit code: 0 if everything passes, 1 otherwise. Variables: PIXEL7_SERIAL and PIXEL9A_SERIAL (serial numbers
# of the test Pixel 7 and of the Pixel 9a, both required), ANDROID_SERIAL (the Pixel 7 by default), NOTES_E2E_DIR.
set -uo pipefail

# Serial numbers of the phones: environment variables (see CLAUDE.local.md), never written in the repository
if [ -z "${PIXEL7_SERIAL:-}" ] || [ -z "${PIXEL9A_SERIAL:-}" ]; then
    echo "PIXEL7_SERIAL et PIXEL9A_SERIAL doivent être définis (numéros de série du Pixel 7 de test et du Pixel 9a," >&2
    echo "jamais visé ; voir CLAUDE.local.md)." >&2
    exit 2
fi
SERIAL=${ANDROID_SERIAL:-$PIXEL7_SERIAL}
TEST_PHONE=$PIXEL7_SERIAL
FORBIDDEN=$PIXEL9A_SERIAL # Personal Pixel 9a: never
PACKAGE=com.klaver.notes
RECEIVER=$PACKAGE/.debug.SyncDebugReceiver
WORK=${NOTES_E2E_DIR:-/tmp/notes-backup-e2e}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LAUNCHER=$ROOT/desktop/build/launcher/notes-desktop
export JAVA_HOME=${JAVA_HOME:-$HOME/android-studio/jbr}
# Never the user's configuration (startup with the session…)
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
check() { # check <description> <command…>
    local what=$1
    shift
    if "$@" >/dev/null 2>&1; then ok "$what"; else ko "$what"; fi
}

# --- Phone ---

phone() { # phone <command> [--es key value…]: the reply (result.json)
    local tag="b$RANDOM$RANDOM" answer extras="" arg
    # Each value in single quotes: the phone's shell would split a title at the spaces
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
phone_open() { # the app launched (its database open), then the phone's home screen
    adb -s "$SERIAL" shell am start -n $PACKAGE/.presentation.activity.main.MainActivity >/dev/null 2>&1
    sleep 4
    adb -s "$SERIAL" shell run-as $PACKAGE mkdir -p files/sync-debug
}
phone_push() { # phone_push <local file>: into the app's files/sync-debug/
    local name
    name=$(basename "$1")
    adb -s "$SERIAL" push "$1" "/data/local/tmp/$name" >/dev/null &&
        adb -s "$SERIAL" shell "run-as $PACKAGE cp /data/local/tmp/$name files/sync-debug/$name" &&
        adb -s "$SERIAL" shell rm -f "/data/local/tmp/$name"
}
phone_pull() { # phone_pull <name> <local file>
    adb -s "$SERIAL" exec-out run-as $PACKAGE cat "files/sync-debug/$1" >"$2"
}
phone_clean() {
    adb -s "$SERIAL" shell "run-as $PACKAGE sh -c 'rm -f files/sync-debug/*.zip'" 2>/dev/null
}

# --- Computer ---

pc_start() { # pc_start <folder> [options]: app without a window, without network
    mkdir -p "$1"
    # --trial: trial folder, where the trial commands of --control are accepted (sous-étape 23)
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
pc_ok() { pc "$1" "$2" 2>/dev/null | sed '1{/^ok$/d}'; } # the reply without its "ok" line
stop_all() {
    for pid in "${PIDS[@]}"; do kill -TERM "$pid" 2>/dev/null; done
    for pid in "${PIDS[@]}"; do wait "$pid" 2>/dev/null; done
    phone_clean
    # The phone's screen as before the trials
    [ -n "${STAY_ON:-}" ] && adb -s "$SERIAL" shell settings put global stay_on_while_plugged_in "$STAY_ON"
}
trap stop_all EXIT
# Notes in the foreground on the phone? (the output is read in full before searching it: with
# pipefail, "grep -q", which stops at the first match, would make the previous command fail)
phone_front() {
    local activities
    activities=$(adb -s "$SERIAL" shell dumpsys activity activities | tr -d '\r')
    grep -q "topResumedActivity=.*$PACKAGE/" <<<"$activities"
}

# compare <a> <b> [--read-texts]: same notes under the same identities (dumps of the phone or the
# computer); the file names of the attachments, which Android's restore changes, are left aside.
# --read-texts: without the text of the document pages that were waiting for one in <a> (none, no
# longer the page's, or partial): the phone's OCR reads them after a restore (P18 of 21c)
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

# pages_to_read <dump>: the document pages waiting for their text (like NotePage.needsText)
pages_to_read() {
    sed '1{/^ok$/d}' "$1" | jq '[.notes[].note | select(.type == "DOCUMENT") | .pages[]
        | (if .kind == "PDF" then .original.localName else (.processed // .original.localName) end) as $f
        | select(($f // "") != "" and (.text == null or .text.source != $f or .text.partial == true))] | length'
}
# wait_phone_texts <dump>: waits (2 min at most) until the phone's OCR has read all the pages;
# the phone's last dump in <dump>
wait_phone_texts() {
    for _ in $(seq 1 60); do
        phone dump >"$1" || return 1
        [ "$(pages_to_read "$1")" = 0 ] && return 0
        sleep 2
    done
    return 1
}

# page_files <dump> <identity> [--sha-only]: the files of the document's pages (photo, processed
# page, PDF, recognised text), one per line, "kind name fingerprint"; fails if one is missing.
# Reads a phone dump (pageFiles) as well as a computer dump (pages of the note and file table).
# --sha-only: without the names, for a document restored as another document (its own files).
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
# same_page_files <dump> <dump> <identity>: same files, same names, same fingerprints
same_page_files() {
    local a b
    a=$(page_files "$1" "$3") && b=$(page_files "$2" "$3") && [ -n "$a" ] && [ "$a" = "$b" ]
}
# zip_has_page_files <zip> <dump> <identity>: each file of the pages is in the backup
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
# note_of <dump> <identity>: the note, as the devices exchange it
note_of() { sed '1{/^ok$/d}' "$1" | jq -cS --arg id "$2" '.notes[] | select(.id == $id) | .note'; }
ids_of() { sed '1{/^ok$/d}' "$1" | jq -r '.notes[].id' | sort; }
phone_finds() { [ "$(phone search --es keyword "$1" | jq -r --arg t "$2" '.titles | index($t) != null')" = true ]; }
pc_finds() { [ "$(pc_ok "$1" "data search $2" | jq -r --arg t "$3" 'index($t) != null')" = true ]; }
new_page_id() { head -c 16 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
# pc_document <folder>: a document made on the computer, as on import: a processed and recognised
# image, a two-page PDF and its text; returns its identity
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

# The screen stays on during the trials (set back as before at the end). Locked screen (simple
# swipe on the test phone): Notes would open behind it, and the system would freeze its process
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
# A document scanned on the phone: two recognised pages, an imported three-page PDF and its text
made=$(phone document --es title "Scan du téléphone" --es body "Contrat" --es pages 2 --es pdf 3 --es text "Assurance habitation")
DOC=$(jq -r '.id // empty' <<<"$made")
PAGE1=$(jq -r '.pages[0] // empty' <<<"$made")
if [ -n "$DOC" ]; then ok "document d'essai sur le téléphone (deux pages scannées, un PDF de trois pages, leurs textes)"; else ko "document d'essai sur le téléphone : $made"; fi
phone dump >phone-before.json || exit 1
phone backup-export --es file phone.zip >/dev/null && phone_pull phone.zip "$WORK/phone.zip"
check "le téléphone écrit sa sauvegarde" test -s phone.zip
# 8 files: two photos, the two pages made from them, their two texts, the PDF and its text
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
# Since its backup, the phone has reworked a page of its document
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
# The document from the backup, next to the one the phone changed: another document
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
    # All the notes of the sample data (their number changes with it) and the document made on the
    # computer
    SAMPLE_COUNT=$(sed '1{/^ok$/d}' pc2.json | jq '.notes | length')
    case $right in *"\"added\":\"$SAMPLE_COUNT\""*) ok "le téléphone restaure les $SAMPLE_COUNT notes du PC (jeu d'essai et document)" ;; *) ko "restauration sur le téléphone ($SAMPLE_COUNT notes attendues) : $right" ;; esac
    # The phone's OCR then reads the restored pages without text (or with a partial text): the next
    # backup is made once it has finished, to compare what it read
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

# Cleanup: the trial documents created on the phone are deleted, with their files
phone dump >phone-end.json
for id in $(comm -13 <(ids_of phone-start.json) <(ids_of phone-end.json)); do
    phone delete --es id "$id" >/dev/null
done
phone dump >phone-clean.json
if [ "$(ids_of phone-start.json)" = "$(ids_of phone-clean.json)" ]; then ok "documents d'essai supprimés du téléphone : il a ses notes du début"; else ko "ménage du téléphone"; fi

adb -s "$SERIAL" shell input keyevent KEYCODE_HOME
if [ $FAILED = 0 ]; then echo "Tout passe."; else echo "Des essais échouent (journaux : $WORK/*.log)."; fi
exit $FAILED
