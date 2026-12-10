# 13 Android : imports et partage

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 12. Statut : tableau de la spec.

## Objectif

On ajoute à un document des images de la galerie, avec le même traitement que la caméra (détection, recadrage), et des PDF existants,
gardés tels quels, leur texte extrait pour la recherche. L'app reçoit aussi les images et les PDF partagés par d'autres apps (`SEND`,
`SEND_MULTIPLE`).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D4, D7, D16, D31, D36, « Règles du chantier » (permissions).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (imports, partage, pages de PDF importé), `docs/agent/documents-scan.md`
   (API de 04, flux de 10–11, OCR en fond de 12).
4. FairScan : la gestion des imports et des intents dans `app/…/MainActivity.kt` et `MainViewModel.kt`.
5. `android/src/main/AndroidManifest.xml` (filtres d'intents existants), `utils/IOExtensions.kt`, l'éditeur de 09.

## Contexte utile

- **D7** : appareil photo (10), images de la galerie, PDF existants, partage vers l'app (`SEND`, `SEND_MULTIPLE` d'images et de PDF).
  Le partage crée un document, ou l'ajoute à un document existant, selon `design.md`.
- **Permissions** : l'import passe par le sélecteur du système, sans permission de stockage.
- **Images importées** : même traitement que la caméra (détection, recadrage de 11). L'original est gardé tel quel (D31).
- **PDF importé (D4)** : octets d'origine gardés, texte et liens compris, ses pages référencées dans l'ordre du document.
- **Texte des PDF importés (D36)** : à l'import, extraire le texte du PDF lui-même (avec `pdfbox-android`, ajouté en 02), page par page.
  Une page sans texte reçoit la marque « OCR à refaire » : la tâche en fond de 12 la traite, pour la recherche seulement.
- **Miniatures** : les pages de PDF se rendent par `PdfRenderer` dans l'éditeur et les cartes, hors du fil principal.
- **Fichiers** : copiés dans les pièces jointes de Notes (D16), par l'API de 04. Gros fichiers : en flux, hors du fil principal.

## Tâches

1. Faire l'import d'images de la galerie, avec le traitement et le recadrage du flux de scan.
2. Faire l'import de PDF : copie à l'identique, pages référencées, texte extrait, marque « OCR à refaire » sur les pages sans texte,
   miniatures.
3. Recevoir les partages `SEND` et `SEND_MULTIPLE` d'images et de PDF : filtres du manifeste, document créé ou complété selon le design.
4. Écrire les tests :
   - lecture des intents (un, plusieurs, types mélangés, type refusé) ;
   - extraction du texte d'un PDF de test (avec et sans texte) ;
   - nombre de pages et octets gardés à l'identique ;
   - Roborazzi d'un document avec des pages de PDF importé, en clair et en sombre.
5. Mettre à jour `docs/agent/documents-scan.md`.
6. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'export (15) ; les langues téléchargeables (16) ; l'import sur le PC (17).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`). Les fichiers de test nécessaires sont poussés
  sur le téléphone de test par `adb push`, dans un dossier d'essai (jamais `adb pull` des médias du téléphone).

## Actions de l'utilisateur

Le sous-agent installe l'app et pousse quelques fichiers d'essai : une image, un PDF avec du texte, un PDF scanné sans texte. Il
s'arrête ensuite avec une liste numérotée de vérifications sur le Pixel 7, qui couvre aussi l'OCR de 12 : pour chaque point, l'action à
faire et le résultat attendu.

Exemples de points :

- scanner une page, attendre la fin de l'OCR, chercher un de ses mots ;
- importer une image de la galerie et la recadrer ;
- importer le PDF avec texte, chercher un de ses mots ;
- importer le PDF sans texte, attendre, chercher un de ses mots ;
- partager une image, puis plusieurs, depuis une autre app vers Notes ;
- partager un PDF ;
- mêler pages scannées et pages de PDF dans un document.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

**Fait** (détail : `docs/agent/documents-scan.md`, « Imports et partage sur Android (sous-étape 13) ») :

- **Images de la galerie** : sélecteur de photos du système (`PickMultipleVisualMedia`, images seulement, plusieurs),
  sans permission. Chaque image est gardée telle quelle (JPEG, PNG, WebP ; un autre format, HEIC par exemple, écrit en
  JPEG 95) et devient une page traitée comme une photo de la caméra (`DocumentScanner.addImages` : réglages avec la
  rotation EXIF comptée depuis les pixels, puis `processCapture`), puis la **revue M4 A** s'ouvre sur la première image
  (recadrage, rotation, couleur de 11). Le bouton d'import de la caméra et « Importer des images à la place » passent par
  là (la caméra se ferme sur la revue des images).
- **Fichier PDF** : sélecteur de documents (`OpenMultipleDocuments`, `application/pdf`, plusieurs : un bloc chacun).
  Copie à l'octet près dans `Files/`, une entrée de `pageCount` pages, texte extrait par pdfbox-android page par page et
  écrit tout de suite (`origin = PDF` ; `NONE` et texte vide pour une page sans texte ; `partial`). Pendant l'extraction,
  l'entrée est « traitement… » (`DocumentScanner.processing`) et l'OCR la laisse : pas de lecture pour rien (12).
- **Partage** (`SEND`, `SEND_MULTIPLE` d'images et de PDF) : `EditDocumentActivity` exportée, cible « Document Notes » à
  côté de celle d'une note ; un partage fait un nouveau document (sujet et texte du partage, fichiers en pages dans leur
  ordre, types refusés comptés et dits). `EditActivity.handleSharedNote` devient `protected open`.
- **Pages des PDF dessinées** (`PdfRenderer`, `PdfPageRenderer` de Koin) : première page dans la bande de l'éditeur et
  de la revue, toutes les pages l'une sous l'autre dans la page ouverte (zoom), première page sur la carte (Glide :
  `PdfPageModel`, `PdfCardImages`).
- **Défaut corrigé** (test rouge d'abord) : un PDF importé avec des pages sans texte disait « 1 · texte à refaire »
  sous lui (`pageStatus` prenait `partial` pour une page retravaillée). Test `DocumentEditorTest.the line under a page…`
  : rouge avant (`expected null, but was:<TEXT_TO_READ_AGAIN>`), vert après. Le panneau de la page ouverte dit aussi
  « Texte du PDF » quand ses seules autres pages sont sans texte.
- « Arrive dans une prochaine version » (chaîne `coming_in_later_version`) retiré : plus d'appelant.
- Récepteur de debug : commande `share` (`uris`, `type`, `subject`) : `am` ne sait pas passer une liste d'URI.

**Tests** : `DocumentImportTest` (15, JVM : intents, extraction de texte réelle par pdfbox-android sur des PDF faits dans
le test, octets gardés, nombre de pages, `partial`, « traitement… » pendant l'extraction, PDF et images illisibles,
EXIF, ordre, document disparu) ; `DocumentImportEditorTest` (3 : galerie puis revue, PDF, fichier illisible dit, partage
mêlé en nouveau document, nouveau document « Images ») ; `DocumentEditorTest` (+ ligne d'un PDF `partial`) ; images
`DocumentImportScreenshotTest` (4 : éditeur avec PDF dessiné, PDF ouvert ; clair et sombre) et `DocumentsTabTest`
réenregistrées (00, 01 : la carte du contrat montre la première page de son PDF).

**Pixel 7** (app installée, `logcat` filtré sur l'app, aucune capture) : fichiers d'essai faits dans le bac à sable
(`essai13-quittance.jpg`, JPEG à pixels couchés avec EXIF « rotation 90 » ; `essai13-texte.pdf`, 2 pages avec texte ;
`essai13-scan.pdf`, 2 pages d'images sans texte), poussés dans `/sdcard/Download/essai-notes-13/` (pour l'essai final
par les sélecteurs) et dans le cache de Notes (son FileProvider). Résultats :

- `am start … SEND` d'une image : document « Essai13-image » créé, page `rotation = 90` (EXIF), `1754 × 1240`, traitée,
  texte lu par l'OCR (8 mots), trouvé par la recherche « Quittance ».
- `SEND_MULTIPLE` (récepteur `share`) PDF texte + image + PDF scanné + un `.mp4` : document « Essai13-mixte », trois
  entrées dans l'ordre (le `.mp4` laissé de côté) ; PDF identiques à l'octet (SHA-256) ; texte du PDF extrait
  (« Zanzibar », « Ornithorynque » trouvés, `partial` faux) ; pages du PDF scanné lues par l'OCR en quelques secondes
  (« Mandragore », « Coquelicot » trouvés). `logcat` sans erreur de Notes (hors un avertissement d'Android sur le
  récepteur de debug, corrigé).
- Constaté : l'URI `MediaStore` ne peut pas être donnée à Notes par le shell (`SecurityException`, l'import le dit et
  continue) ; la détection du cadre sur une image qui est déjà une page entière sans bord (image de synthèse) recadre une
  partie de la page : « Image entière » dans la revue la remet (choix 2 ci-dessous).

**Ce que la suite doit savoir** :

- **14 (PDF)** : un PDF importé est dans `Files/`, `kind = PDF`, octets d'origine ; son texte (`engine = "pdf"`) n'a pas
  de mots placés (`words` vides) : le PDF exporté le reprend tel quel (D4).
- **15 (export)** : rien de neuf ; `PdfPageRenderer` peut servir à l'aperçu de l'écran d'export.
- **17 (PC)** : mêmes règles d'import (image traitée comme une photo, PDF en un bloc avec `origin = NONE` / `partial`),
  `importKindOf` est à porter ou à mettre dans `:shared` si le PC en a besoin.
- **21** : liste ci-dessous ; les deux documents d'essai « Essai13-image » et « Essai13-mixte » restent sur le Pixel 7,
  et les fichiers d'essai dans `/sdcard/Download/essai-notes-13/`.

### Liste de vérifications pour l'essai final (Pixel 7)

1. Documents › « Nouveau document » › « Images de la galerie » : le sélecteur de photos du système s'ouvre (pas de
   demande de permission) ; choisir `essai13-quittance.jpg` (dossier Download › essai-notes-13) : la revue s'ouvre,
   « 1 / 1 », la page droite (texte horizontal), « traitement… » puis la page.
2. Dans la revue, « Recadrer » : la photo d'origine droite, le cadre ; « Image entière » puis « Appliquer » : toute la
   page. « Terminé » : le document, la page dans la bande ; quelques secondes plus tard, la recherche « Quittance » le
   trouve.
3. Même chose en annulant le sélecteur : on revient sur un document vide (« Aucune page ») ; Retour : rien n'est gardé.
4. Dans un document, « + » › « Fichier PDF » : le sélecteur de documents ne montre que des PDF ; choisir
   `essai13-texte.pdf` : un bloc « essai13-texte.pdf · pages N à N+1 », sa première page dessinée, badge « PDF »,
   « traitement… » un instant, pas de revue.
5. Toucher le PDF : ses deux pages l'une sous l'autre, zoom à deux doigts ; Gauche, Droite, Recadrer, Couleur grisés ;
   « Texte du PDF » sous la page. Recherche « Zanzibar » : trouvé tout de suite.
6. « + » › « Fichier PDF » › `essai13-scan.pdf` : ses pages dessinées ; sous la bande « Texte : 1 page sur 2 » puis plus
   rien ; recherche « Mandragore » : trouvé. Pas de « texte à refaire » sous le PDF.
7. Choisir plusieurs images ou plusieurs PDF d'un coup : toutes dans l'ordre choisi (chaque PDF un bloc).
8. Onglet Documents : la carte d'un document qui commence par un PDF montre le haut de sa première page, « PDF » et le
   nombre de pages.
9. Depuis l'app Fichiers (ou Photos), partager une image : la feuille de partage montre « Document Notes » (et Notes
   pour une note) ; « Document Notes » : nouveau document avec l'image, la revue s'ouvre.
10. Partager plusieurs images et un PDF ensemble : un document avec chaque fichier dans l'ordre ; partager une vidéo
    avec eux : « 1 fichier laissé de côté : un document prend des images et des PDF ».
11. Partager un PDF à « Notes » (cible note, pas document) : comme avant, une note avec le PDF en pièce jointe.
12. Caméra ouverte, bouton d'import (en bas à gauche) : sélecteur de photos ; une image choisie : la caméra se ferme sur
    la revue de l'image.
13. Mêler pages scannées et PDF : scanner deux pages, ajouter un PDF, puis appui long sur le PDF et glisser avant les
    pages : il se déplace en un bloc.
14. Avec l'app quittée juste après l'import d'un gros PDF : à la réouverture, il est là, avec son texte (recherche).
15. `adb -s $PIXEL7_SERIAL logcat --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'` pendant ces essais :
    aucune erreur de Notes.

**Vérification finale** (`export JAVA_HOME=~/android-studio/jbr`, démons Gradle arrêtés d'abord) :
`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue` **vert** en 17 min 27 (1155 tests
Android, aucun échec).

**Statut** : `done`. Commit : « feat: documents, imports d'images et de PDF et partage sur Android (sous-étape 13) »
(Notes seulement, rien dans Commons).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Un partage fait toujours un nouveau document** (la spec disait « créé ou complété selon le design », le design ne
   prévoit rien pour le partage) : une cible « Document Notes » à elle dans la feuille du système, à côté de celle d'une
   note. Ajouter à un document existant demanderait un écran de choix. Où : manifeste, `EditDocumentActivity`.
2. **Une image importée passe par la détection du cadre comme une photo** (« même traitement que la caméra ») puis la
   revue s'ouvre : sur une capture d'écran ou une page déjà détourée, le cadre trouvé peut couper la page ; « Image
   entière » la remet. Autre choix : garder l'image telle quelle (sans `settings`) et ne proposer que le recadrage. Où :
   `DocumentScanner.addImages`, `EditDocumentActivity.import`.
3. **Formats d'image gardés tels quels : JPEG, PNG, WebP** ; les autres (HEIC, AVIF, GIF…) sont écrits en JPEG 95, que
   le PC et OpenCV lisent. Où : `DocumentScanner.KEPT_IMAGES`.
4. **Plusieurs PDF d'un coup** dans le sélecteur (un bloc chacun), et plusieurs images (limite du sélecteur de photos).
   Où : `pickImages`, `pickPdfs`.
5. **Pas de revue après un PDF** (il est gardé tel quel) ; la revue s'ouvre seulement sur les images importées.
6. **PDF dans la bande : une place avec sa première page dessinée** (un bloc, Q5), comme en 09 ; la maquette M9 montrait
   ses pages en grille dans l'ancienne mise en page. Page ouverte : toutes ses pages l'une sous l'autre, zoom page par
   page. Où : `PageSheet`, `PdfPagesColumn`.
7. **Un PDF partiellement sans texte ne dit pas « texte à refaire »** (réservé au texte lu sur une autre image, D25) ; la
   lecture de ses pages se voit par « lecture du texte » et la ligne « Texte : 1 page sur 2 ». Où : `pageStatus`.
8. **Fichiers refusés et fichiers illisibles** dits par un message court (« N fichiers laissés de côté… », « N fichiers
   n'ont pas pu être importés ») ; un partage sans rien d'utilisable ouvre quand même le document (vide : pas gardé au
   retour). Où : `EditDocumentActivity.configureUI`, `import`.
9. **Le titre d'un partage** est son sujet (`EXTRA_SUBJECT`), comme pour une note ; pas de titre tiré du nom du PDF.
