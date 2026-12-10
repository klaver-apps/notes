#!/usr/bin/env bash
# Builds the table of the OCR languages the phone downloads on demand (archive/document-scanning,
# sous-étape 16): the size and the SHA-256 of each file of tessdata_fast at the pinned commit, as
# the Kotlin lines of OcrLanguageCatalog.DOWNLOADABLE. Run it only to change the commit or the list:
# the table is committed, the files never are.
#
#   scripts/ocr-languages-table.sh <folder for the downloads> > /tmp/table.kt
#
# The commit is the one of the languages embedded at the build (android/build.gradle.kts, D30).
set -euo pipefail

COMMIT=87416418657359cb625c412a48b6e1d6d41c29bd
BASE="https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/$COMMIT"
# The list of FairScan v2.4.0 (OcrLanguage.AVAILABLE_LANGUAGE_CODES), without the embedded fra, eng
CODES=(
  afr amh ara asm aze_cyrl aze bel ben bod bos bre bul cat ceb ces chi_sim chi_sim_vert chi_tra
  chi_tra_vert chr cos cym dan deu div dzo ell enm epo est eus fao fas fil fin frm fry gla gle glg
  grc guj hat heb hin hrv hun hye iku ind isl ita jav jpn jpn_vert kan kat_old kat kaz khm kir kmr
  kor kor_vert lao lat lav lit ltz mal mar mkd mlt mon mri msa mya nep nld nor oci ori pan pol por
  pus que ron rus san sin slk slv snd spa sqi srp_latn srp sun swa swe syr tam tat tel tgk tha tir
  ton tur uig ukr urd uzb_cyrl uzb vie yid yor
)

dir="${1:?folder for the downloads}"
mkdir -p "$dir"
for code in "${CODES[@]}"; do
  file="$dir/$code.traineddata"
  [ -s "$file" ] || curl -sS --fail --proto '=https' --retry 3 -o "$file" "$BASE/$code.traineddata"
  size=$(stat -c %s "$file")
  sha=$(sha256sum "$file" | cut -d' ' -f1)
  printf '            OcrLanguage("%s", %s, "%s"),\n' "$code" "$size" "$sha"
done
