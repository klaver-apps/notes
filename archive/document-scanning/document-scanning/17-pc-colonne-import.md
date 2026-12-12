# 17 PC : menu, colonne et import

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 01, 04 (et 05, 14 pour PDFBox).
> Statut : tableau de la spec.

## Objectif

Sur l'app PC, selon le design :

- une entrée « Documents » dans le menu de gauche, après « Listes » ;
- la colonne et les cartes des documents ;
- la recherche, texte OCR compris, et les documents masqués ;
- l'import d'images et de PDF, par un bouton et par glisser-déposer.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC, commandes), `AGENTS.md` (« Main screen of the Linux app », « Hidden notes », « Attachments »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D6, D7, D10, D16, D25, D36, « Règles du chantier » (notes masquées, PC).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (menu, carte, import, états du PC),
   `docs/agent/documents-scan.md` (modèle, API du PC de 04, notes de 05, PDFBox de 14).
4. `docs/agent/desktop-ecran-principal.md`, `desktop-regles.md` (design commun, `SystemFormats`, dossier d'essai), `desktop-pieces-jointes.md`,
   `desktop-notes-masquees-verrouillage.md`.
5. `desktop/…/desktop/main/` (`MainModel.kt`, `NavigationMenu.kt`, `ColumnHeader`, cartes), `attachments/` (`PrivateTemp.kt`, sélecteur
   de fichiers), `data/SampleData.kt`.

## Contexte utile

- **D6** : l'entrée « Documents » va après « Listes », avec son compte, comme les autres entrées de `NavigationMenu`.
- **Règles du cadre** (`AGENTS.md`, `desktop-ecran-principal.md`) :
  - l'état est dans `MainModel` ;
  - les composables lisent ses `StateFlow`s ;
  - rien ne se rafraîchit à la main : une donnée nouvelle se lit par un flux ;
  - les notes masquées ne sont jamais listées hors de leur écran ;
  - leurs miniatures ne sont jamais gardées en mémoire (`Thumbnails`, `keep = false`).
- **Import (D7, D10, D36)** :
  - une image importée devient une page dont le quadrilatère proposé est l'image entière, ou la détection OpenCV classique (pas de
    TFLite sur le PC). Elle est traitée par le module de 03, ajustable plus tard en 19, et marquée « OCR à refaire » (pas d'OCR sur le
    PC, D13) ;
  - un PDF est gardé tel quel, son texte extrait avec Apache PDFBox (ajouté en 14), et ses pages sans texte sont marquées « OCR à
    refaire » ;
  - écritures par `NotesWriter` seulement, fichiers chiffrés par `AttachmentStore`, copies en clair seulement dans `PrivateTemp`.
- **Tests** : jamais de vrai dialogue de fichiers (`LocalFilePicker` en faux), toujours un dossier de données temporaire.
- **Design commun** : aucune valeur de token, d'icône, de chaîne ni de police recopiée dans `desktop/`. Un texte propre au PC va dans
  `android/src/main/res/values*/strings.xml` (clés `desktop_*`). Dates et nombres par `SystemFormats`.
- **Ouverture** : l'ouverture d'une carte de document va à la visionneuse de 18. Ici, un point d'entrée unique.
- **Données d'essai** : `SampleData.kt` (`--sample-data`, dossiers d'essai seulement) peut recevoir un document d'exemple, pour les essais
  de 18 et 19.

## Tâches

1. Ajouter l'entrée « Documents » du menu, avec son compte.
2. Faire la colonne et la carte d'un document selon le design.
3. Brancher la recherche (texte OCR et texte des PDF importés) et les documents masqués.
4. Faire l'import d'images et de PDF, par bouton et par glisser-déposer, avec l'extraction du texte et la marque « OCR à refaire ».
5. Ajouter un document d'exemple aux données d'essai.
6. Écrire les tests : modèle sans interface (compte, filtre, recherche, document masqué), import (faux sélecteur, glisser-déposer),
   images Roborazzi en clair et en sombre.
7. Mettre à jour `docs/agent/documents-scan.md` et `docs/agent/desktop-ecran-principal.md`.

## Hors périmètre

La visionneuse et l'export (18) ; le retravail des pages (19).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` : vert, nouvelles images
  enregistrées (`:desktop:recordRoborazziJvm`) puis vérifiées.
- `./gradlew assembleDebug` : vert, si des chaînes ont été ajoutées à `android/src/main/res/`.

## Actions de l'utilisateur

Aucune : la vérification sur le PC se fait avec celle de 18.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier : l'app PC lancée
  sur un dossier d'essai neuf (`./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-documents --trial --sample-data"`), la
  commande pour l'effacer ensuite, et la relance des tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

**Statut** : `done` (2026-11-22). Commits : `39bca5ad` (« test: PC, textes de Commons « Réglages » et « Abandonner »
(b6341b443) ») puis « feat: documents, menu, colonne et import sur le PC (sous-étape 17) ». Rien dans Commons.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**D'abord, le rouge venu de Commons** (`b6341b443`) : vérifié pixel par pixel, la seule cause est le changement de deux chaînes
françaises de Commons : « Paramètres » → « Réglages » (ligne du menu, titre des réglages) et `discard` « Annuler » →
« Abandonner ». Il touchait **67 images** (toutes celles qui montrent le menu, pas seulement les 8 des réglages : chaque
différence tient dans la ligne « Paramètres » du menu ou le titre des réglages) et **deux tests** :
`SettingsScreenTest.theLanguageChangesTheTextsAtOnce` et `EditorAttachmentsScreenTest.aRecordingLeftAsksWhetherToSaveIt`
(« Annuler » du dialogue de l'enregistrement devenu « Abandonner »). Images réenregistrées, textes attendus corrigés,
`:desktop:verifyRoborazziJvm` vert (995 tests) ; commit à part `39bca5ad` (« test: PC, textes de Commons… »).

**Fait** (détail : `docs/agent/documents-scan.md`, « Colonne, cartes et import sur le PC (sous-étape 17) ») :

- **Menu** : entrée « Documents » après Listes, avec son compte, Ctrl+3 (`NavigationMenu`, `NavigationTags.DOCUMENTS`).
  L'écran est l'onglet `DOCUMENT` de la vue d'ensemble (`showType`, `overviewType` ; le réglage `overviewTab` le gardait déjà).
- **Colonne** : « Documents », bouton plein « Importer… » (icône `upload`, roue pendant un import), recherche « Rechercher dans
  vos documents », grille | liste, tri, sections (icône `description`), état vide propre au PC.
- **Carte** : A en grille (haut de la page 1 aligné en haut, badge du nombre de pages, badge « PDF », texte du document ou texte
  reconnu en gris, extrait de la page trouvée par une recherche) ; C en liste (page 1 à gauche, titre, une ligne, étiquettes ;
  « N pages », « PDF », rappel à droite). Première page d'un PDF dessinée par PDFBox (`Thumbnails.pdfKey`), en mémoire
  seulement ; rien de gardé pour un document masqué (`keep = false`, `forget` oublie aussi la clé du PDF ; texte des cartes
  `DocumentCardTexts` jamais gardé pour un masqué).
- **Recherche** : déjà faite en 04 (`NotesReader.notes` lit l'index) ; la carte montre maintenant l'extrait de la page.
- **Notes masquées** : trois onglets Notes | Listes | Documents ; le document masqué n'est listé que là (le relevé de 05 est
  fermé).
- **Import** : `DocumentImporter` (`desktop/…/scan/DocumentImports.kt`) : images gardées telles quelles (autres formats en JPEG),
  EXIF, traitées par `processCapture` sans masque (image entière), texte à lire par le téléphone ; PDF à l'octet, compté et
  lu par **`PdfDocumentText`, une source commune avec Android** (`scan-core/src/pdfbox/`, alias `PDFTextStripper` ajouté aux deux
  `PdfBoxLibrary.kt`), son texte écrit par **`pdfImportText` de `:shared`**, que `DocumentScanner.writePdfText` d'Android utilise
  aussi désormais (même texte des deux côtés, D36). Bouton (faux sélecteur dans les tests), Ctrl+N, glisser-déposer à deux zones
  (`DocumentDropZones`, logique dans `MainModel` : `dropZones`, `startDrag`, `hoverDrop`, `drop`, `importDocument`,
  `addToDocument`). L'éditeur des notes d'un document ne prend plus les fichiers déposés en pièces jointes.
- **Données d'essai** : trois documents dans `SampleData` (deux pages lues, un PDF importé + une page, un masqué), fichiers
  faits par le code (pages dessinées, PDF écrit à la main). Les comptes des tests qui comptaient le jeu passent de 20 à 23
  (sauvegardes, restauration, synchro, mode sans fenêtre, import JSON : un document y revient en note, comme le veut 05).
- **Tests** : `PdfImportTextTest` (`:shared`, 3), `DocumentImportTest` (PC, 11), `DocumentsModelTest` (12), `DocumentsScreenTest`
  (3, hors écran), images `Documents_*` (9 : grille, liste, dépôt en clair et en sombre, recherche, masqués en clair et en
  sombre) ; les images existantes réenregistrées (ligne Documents du menu, rien d'autre : vérifié par la boîte des
  différences).

**Vérifications lancées** (avec `JAVA_HOME` du JBR) : `./gradlew :shared:allTests :desktop:verifyRoborazziJvm :desktop:check
ktfmtCheck assembleDebug testDebugUnitTest --tests '*DocumentImportTest*' --tests '*documentpdf*' --tests '*PageTextReaderTest*'
--continue` : tout vert sauf une image (`Main_selection_light`, non réenregistrée au premier passage à cause d'une exception
venue d'un test précédent, corrigée : `DocumentCardTexts.of` ne lève plus quand la base se ferme), réenregistrée (différence
dans le menu seulement) puis `verifyRoborazziJvm` de `MainScreenScreenshotTest` et `Documents*` vert ; 1030 tests du PC.
Essais réels sur un dossier d'essai neuf marqué `--trial` (port 47231, jamais le vrai dossier, refermé et effacé ensuite) :
`--headless --sample-data` puis `--control "data status"` (23 notes, 19 fichiers), `data search garantie` → « Bail de
l'appartement », `data search Exclusions` → « Contrat d'assurance », arrêt par SIGTERM (code 0) ;
`:desktop:captureWindow -Pcapture.sampleData -Pcapture.note=<bail>` : fenêtre avec l'entrée Documents (2) et le document
ouvert dans l'éditeur des notes. Aucun vrai dialogue de fichiers (faux sélecteur), aucune capture du système.

**Écarts** :

- La spec dit « une image importée devient une page dont le quadrilatère proposé est l'image entière, ou la détection OpenCV
  classique » : seule l'**image entière** est faite (`quad = null`, comme la caméra d'Android sans cadre trouvé). La détection
  classique (`Détecter`) n'existe pas encore dans `:scan-core` (elle demande un masque) : c'est le bouton « Détecter » de 19.
- « Le dialogue après « Importer… » » (consigne de l'orchestrateur) : le design retient P4 A et écarte P4 B (le dialogue
  « Importer 3 fichiers » après un dépôt) ; « Importer… » ouvre le sélecteur du système puis fait un nouveau document, sans
  question (design P4 : « Le bouton « Importer… » ouvre le sélecteur de fichiers du système »).

**Ce que la suite doit savoir** :

- **18 (visionneuse)** : `MainModel.openNote` ouvre encore l'éditeur des notes ; le dépôt « Ajouter à » se branche sur l'onglet
  affiché quand c'est un document (`DropZone.OPEN_DOCUMENT`, `MainModel.addToDocument`) : à garder sur la visionneuse (zone
  posée par `NotesAndEditor` au-dessus de l'éditeur, indépendante de lui). P7 « Document vide » (zone en pointillés et
  « Importer… » dans l'onglet) : `MainModel.addToDocument` et `PickKind.DOCUMENTS` servent tels quels. Le dessin de la page d'un
  PDF (`Thumbnails.readPdf`, PDFBox `PDFRenderer`) peut servir de départ au rendu des PDF importés. L'éditeur des notes
  ouvert sur un document suit ses pages (vérifié par `DocumentsModelTest`) ; `fileDropTarget` y est coupé pour un document.
- **19 (retravail)** : une page importée a `settings` (`quad = null`, `autoColorMode = COLOR`, taille de la photo) et un
  `processed` fait par `processCapture` sans masque ; « Détecter » est à faire (pas de masque sur le PC).
- **21** : liste ci-dessous.
- **22** : relire `jpegExifRotation` (petit lecteur EXIF sans bibliothèque) et `DocumentDropZones` (position AWT du pointeur
  multipliée par la densité de Compose : à vérifier à l'échelle 1,15 de l'utilisateur, voir la liste).

### Points pour l'essai final (21, avec 18)

Sur un dossier d'essai neuf (`--data-dir /tmp/notes-essai-documents --trial --sample-data`) :

1. Menu de gauche : « Documents » entre « Listes » et « Rappels », icône d'une feuille, compte « 2 ». Ctrl+3 depuis les notes
   l'ouvre ; la ligne est sélectionnée.
2. La colonne s'intitule « Documents », son bouton plein est « Importer… » ; la recherche dit « Rechercher dans vos
   documents ». « Contrat d'assurance » : haut de la première page du PDF, « 4 » en bas à gauche, « PDF » en rouge en bas à
   droite, son texte « Reçu par courrier… » ; « Bail de l'appartement » : haut de sa page 1, « 2 », le texte reconnu en gris.
3. Bascule en liste : une ligne par document, la page 1 à gauche, « 4 pages » et « PDF » à droite. En thème sombre : lisible.
4. Écran Notes, rechercher « garantie » : la carte du bail apparaît parmi les notes, l'extrait « Dépôt de garantie » surligné.
5. « Importer… » : le sélecteur de fichiers du bureau s'ouvre, filtré sur images et PDF ; choisir deux photos (dont une prise en
   portrait au téléphone) et un PDF : un nouveau document, titré comme le premier fichier, s'ouvre dans un onglet ; sa carte
   montre la première photo à l'endroit, « N » pages (le PDF compte toutes ses pages), « PDF ».
6. Ctrl+N sur l'écran des documents ouvre le même sélecteur ; Ctrl+Maj+N ouvre une nouvelle note.
7. Importer un fichier texte et un PDF abîmé avec une image : un message dit « 1 fichier laissé de côté… », un autre « 1 fichier
   n'a pas pu être importé » ; le document a l'image seule.
8. Glisser depuis Dolphin trois fichiers au-dessus de la fenêtre, un document ouvert : deux zones en pointillés apparaissent
   (« Nouveau document » sur la colonne, « Ajouter à « … » » sur l'onglet), celle sous le pointeur en couleur ; un badge
   « 3 fichiers » suit le pointeur (bien placé, sans décalage, à l'échelle de l'écran). Lâcher sur la colonne : un nouveau
   document s'ouvre. Recommencer en lâchant sur l'onglet : « N pages ajoutées à « … » ». Sortir de la fenêtre sans lâcher : les
   zones disparaissent.
9. Sur l'écran Notes, glisser des fichiers sur une note ouverte : pas de zone, ils s'ajoutent en pièces jointes comme avant.
10. Notes masquées (mot de passe) : onglets Notes | Listes | Documents ; « Documents 1 » montre « Carnet de santé de Moka » avec
    sa page ; il n'apparaît nulle part ailleurs (Documents, recherche). « Importer… » ici fait un document masqué.
11. Synchro avec le Pixel 7 : un document importé sur le PC arrive sur le téléphone, ses pages « texte à lire » sont lues en
    fond ; un PDF importé sur le PC est trouvé par son texte sur le téléphone.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Titre d'un document importé** : le nom du premier fichier sans extension (Android laisse un import de la galerie sans
   titre ; sur le PC les fichiers ont un nom utile). Où : `MainModel.importDocument`.
2. **Zone « Nouveau document » seulement sur un écran des documents** (Documents, onglet Documents des notes masquées) ; sur
   l'écran Notes, déposer sur la colonne ne fait rien. Où : `MainModel.dropZones`.
3. **Zone « Ajouter à » seulement quand l'onglet affiché est un document** ; une note garde son dépôt en pièces jointes. Où :
   `MainModel.dropZones`, `NoteEditor` (`fileDropTarget`).
4. **Ctrl+N sur les documents = « Importer… »**, Ctrl+Maj+N = une note (le PC ne crée pas de document vide). Où :
   `MainModel.newNoteFromShortcut`.
5. **Image de la carte haute de `cardImageHeight` (80 dp)**, le jeton du design commun, pas les 96 px de la maquette ; page de la ligne
   C large de 46 dp (maquette), proportion A4. Où : `NoteCard.kt` (`DocumentBanner`, `ROW_PAGE_WIDTH`).
6. **Texte reconnu en gris** : l'encre de la carte à 50 % (`TERTIARY_ALPHA`), le PC n'a pas de jeton `ink_tertiary` pour une
   carte colorée. Où : `NoteCard.kt`.
7. **Messages après un import** : ceux d'Android (`files_not_imported`, `files_not_for_document`) et, pour un dépôt sur
   l'onglet, « N pages ajoutées à « titre » » (nouvelle chaîne `desktop_pages_added`) puisque l'éditeur des notes ne montre pas
   les pages avant 18. Où : `MainModel.tellImport`, `addToDocument`.
8. **Formats d'image** : JPEG, PNG, WebP gardés ; ce que Skia décode d'autre (GIF, BMP…) écrit en JPEG 95 ; HEIC/AVIF non
   décodés sur le PC : comptés « n'a pas pu être importé ». Où : `DocumentImporter.image`, `toJpeg`.
9. **OpenCV absent** : l'image est gardée telle quelle sans `processed` (« attend son traitement » : le téléphone la traite)
   plutôt que refusée. Où : `DocumentImporter.process`.
10. **Pas de libellé sur les documents d'exemple** (les comptes des étiquettes des tests et des images restent les mêmes). Où :
    `SampleData.notes`.
11. **Badge « N fichiers »** : absent quand le bureau ne donne pas la liste avant le dépôt (la liste est alors lue au dépôt).
    Où : `DocumentDrop.kt` (`fileCount`).
