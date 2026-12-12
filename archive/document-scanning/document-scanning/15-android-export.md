# 15 Android : export

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 09, 14. Statut : tableau de la spec.

## Objectif

Depuis Android, on exporte un document de quatre façons : partager, enregistrer dans un dossier (SAF), ouvrir avec une autre app,
exporter les pages en JPEG. On choisit la qualité, avec une valeur par défaut dans les réglages. Les exports de notes mettent le PDF du
document à côté.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D8, D29, D31, « Règles du chantier ».
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (menu d'export, choix de la qualité), `docs/agent/documents-scan.md` (API
   de la fabrication du PDF de 14, point d'ajout du PDF laissé par 05).
4. `utils/backup/ExportExtensions.kt`, `presentation/viewmodel/ExportMimeType.kt`, `presentation/view/note/action/ExportBottomSheet.kt`,
   `NotesPreferences`, les réglages Android (`SettingsHolder*` de Commons), le `FileProvider` du manifeste s'il existe.
5. FairScan : `app/…/ui/screens/export/` (`ExportScreen`, `ExportViewModel`, `ExportUiState`).

## Contexte utile

- **D8** : partager, enregistrer (SAF), ouvrir avec, pages en JPEG.
- **D31** : le choix de la qualité se fait à l'export (Basse, Équilibrée, Haute), avec une valeur par défaut dans les réglages. Elle est
  gardée par `NotesPreferences`, pas de DataStore. Le PC (18) reprend la même clé (format de `NotesPreferences`, lu par `SettingsStore`) :
  noter le nom de la clé dans `docs/agent/documents-scan.md`.
- **D29** : pour un document, les exports TXT, Markdown, HTML et JSON mettent le PDF du document à côté, dans le dossier choisi ou dans
  l'archive quand l'export en fait une. Utiliser le point d'ajout laissé par 05. L'export PDF des notes donne, pour un document, le PDF du
  document.
- **Fichiers temporaires** (partage, ouvrir avec) : dans le cache, servis par un `FileProvider`, effacés après usage.
- Écrans des documents en Compose (D18) ; les réglages restent ceux de l'app (Views), avec une entrée de plus.

## Tâches

1. Faire le menu d'export selon le design : partager, enregistrer, ouvrir avec, pages en JPEG, choix de la qualité.
2. Ajouter le réglage de la qualité par défaut.
3. Mettre le PDF à côté dans les exports de notes (D29), et le PDF du document dans l'export PDF.
4. Effacer les fichiers temporaires après usage.
5. Écrire les tests :
   - intents produits (partage, ouvrir avec) ;
   - fichiers temporaires effacés ;
   - réglage par défaut ;
   - export Markdown d'un document avec le PDF à côté ;
   - pages en JPEG à la qualité choisie ;
   - Roborazzi du menu d'export, en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

La fabrication du PDF elle-même (14) ; l'export sur le PC (18).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7 : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- partager le PDF d'un document vers une autre app ;
- l'enregistrer dans un dossier ;
- l'ouvrir avec un lecteur PDF, où le texte se sélectionne et se cherche ;
- exporter les pages en JPEG ;
- comparer les tailles en Basse, Équilibrée et Haute ;
- changer la qualité par défaut ;
- exporter des notes en Markdown avec un document, et trouver le PDF à côté.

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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Fait** (détail : `docs/agent/documents-scan.md`, « Export sur Android (sous-étape 15) ») :

- **Écran « Exporter » (M6 B2)** : calque Compose de `EditDocumentActivity` (comme la page ouverte et la revue), ouvert par
  l'icône « partager » de l'éditeur (et « Partager » de son menu ⋮) et par « Partager » de la sélection d'une liste
  (`shareNote` ouvre l'éditeur avec `EXTRA_OPEN_EXPORT`). Aperçu (première page, pages, « texte reconnu inclus », taille),
  nom du fichier, PDF | Images JPEG, qualité en menu déroulant (taille et usage de chaque qualité), « Partager »,
  « Enregistrer », « Ouvrir avec une autre app ». Code : `presentation/view/note/document/DocumentExportScreen.kt`,
  `DocumentExportModel.kt` ; `data/document/export/DocumentExports.kt` (`DocumentExports` de Koin, `AndroidPageJpegs`,
  intents).
- **Taille** : mesurée en écrivant l'export dans un flux qui compte, en fond, qualité choisie d'abord ; arrêtée pendant une
  action et à la fermeture.
- **Partager / ouvrir avec** : copies dans `cache/exported/documents/<uuid>/<nom>.pdf` (FileProvider existant, chemin
  `exported`), lecture seule ; gardées tant que l'écran est ouvert, effacées à sa fermeture, quand l'éditeur se ferme, et au
  démarrage suivant si l'app a été arrêtée (avec les dossiers `cache/pdf-scratch/` de 14 : `deleteOrphanTemporaryFiles`).
- **Enregistrer** : `ACTION_CREATE_DOCUMENT` (PDF ou image d'une page), `ACTION_OPEN_DOCUMENT_TREE` pour plusieurs images
  (`Bail - 01.jpg`…, jamais par-dessus un fichier là) ; fichier choisi effacé si l'export échoue.
- **JPEG des pages (D8)** : image du PDF de la qualité (`PdfImages`, en gris pour une page en noir et blanc), pages d'un PDF
  importé dessinées par `PdfPageRenderer` à la taille de la qualité.
- **Réglage (M8 A, D31)** : Réglages › Documents › « Qualité d'export par défaut », dialogue à choix unique (usage et poids
  d'une page) ; `NotesPreferences.documentExportQuality`, clé **`documentExportQuality`**, valeurs `low` / `balanced` /
  `high`, Équilibrée par défaut (le PC, 18, lit la même clé).
- **D29** : `exportDocumentPdfBeside` écrit `<nom>.pdf` à côté des exports TXT/MD/HTML/JSON d'un document (nom libre pour les
  deux fichiers ; PDF impossible laissé de côté, compté et dit) ; un document seul dans un format texte demande un dossier
  (`ExportMimeType.needsFolder`, éditeur et sélection) ; l'export « PDF » d'un document est son PDF (`exportPdfFile` →
  `writeDocumentPdf`), `ExportMimeType.offeredFor` retiré (PDF proposé à nouveau).
- **Commons** (commit à part sur `klaver`) : `ArdoiseMenuItem.supportingText` et `selected` (menu à deux lignes, choix en
  cours), compatibles avec l'existant.
- **Récepteur de debug** : commande `export` (`id`, `format` pdf|jpeg, `quality`, `file` dans `files/sync-debug/`) et
  `open … --es export true` (écran « Exporter »).

**Statut** : `done`. Commits : Commons `2045624f6` (`klaver`) ; Notes « feat: documents, export sur Android (sous-étape 15) ».

**Vérification complète** (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue`, démons
arrêtés d'abord) : 1196 tests, 4 échecs au premier passage : 3 images des réglages (nouvelle section Documents, réenregistrées)
et `DocumentImportTest.anImageThatCantBeReadIsCountedAndTheOthersAdded` (13), qui a trouvé dans le dossier des images un
fichier laissé par un autre test de la même JVM ; vert seul et avec les tests de 15 : instable selon l'ordre, à voir en 22. Second passage complet après le commit : **vert**
(BUILD SUCCESSFUL, 17 min 34).

**Tests** (tous verts) : `DocumentExportsTest` (9), `DocumentPdfExportTest` (6), `DocumentExportScreenTest` (7 + 2 images
Roborazzi, clair et sombre), `DocumentExportQualityTest` (3), `DocumentBehavioursTest` (test `offeredFor` remplacé par
`needsFolder`) ; Pixel 7 : `DocumentExportInstrumentedTest` (3 : JPEG des trois qualités par OpenCV Android et `PdfRenderer`,
poids d'une page, fichier relu par le FileProvider), avec `DocumentPdfInstrumentedTest` de 14, 4 sur 4, par `am instrument`
(données de l'app gardées). Pas de test rouge d'abord : aucun bug corrigé, fonction nouvelle.

**Pixel 7** (app installée, `logcat` filtré sur l'app, aucune capture) : document « Export essai 15b » (3 pages dessinées,
texte « Quittance Zanzibar ») créé par le récepteur de debug, exporté par la commande `export` puis tiré par `adb` :
`pdfinfo` (3 pages A4, titre, Creator « Notes »), `pdftotext` (« Quittance », « Zanzibar »), JPEG 840 × 1189 en Basse et
1240 × 1754 en Haute ; écran « Exporter » ouvert par `open … export true`, aucune erreur dans le journal. Poids mesurés d'une
page de lettre en couleur (4 Mpx) : Basse ≈ 187 Ko, Équilibrée ≈ 370 Ko, Haute ≈ 790 Ko ; noir et blanc 51 / 73 / 76 Ko :
le dialogue dit 200 Ko, 400 Ko, 800 Ko par page (`DocumentExportQuality.bytesPerPage`).

**Problèmes et trouvailles** :

- Sous Robolectric, un popup de Compose (le `DropdownMenu` du design commun) demande des images sans fin : la capture du menu de la
  qualité ouvert ne revenait pas (15 min, puis coupée). Pas d'image du menu ouvert ; son état est testé.
- Le `FileProvider` d'androidx garde en cache statique les dossiers de la première application de la JVM : sous Robolectric,
  le test suivant (autre cache) se voyait refuser ses fichiers. Le test vide ce cache (`sCache`) ; rien à changer dans l'app.
- Une page gardée en JPEG très compressé (pages dessinées du récepteur de debug) donne un PDF « Équilibrée » plus lourd que
  « Haute » : Haute reprend la page telle quelle, Équilibrée la refait en JPEG 75 (choix 3 de 14). Sans effet sur les pages
  de la caméra (JPEG 80 à 4 Mpx). Voir choix 7.

**Ce que la suite doit savoir** :

- **16** : la section « Documents » des réglages existe (`SectionDocuments` de `fragment_settings.xml`) : y ajouter la ligne
  « Langues de reconnaissance du texte ».
- **18 (PC)** : qualité par défaut sous la clé `documentExportQuality` (`low`, `balanced`, `high`) ; même règle D29 côté PC à
  brancher (`besideDocument`).
- **21** : liste ci-dessous ; documents d'essai « Export essai 15 » (PDF factice : son export dit « page illisible ») et
  « Export essai 15b » laissés sur le Pixel 7.

### Liste de vérifications pour l'essai final (Pixel 7)

1. Ouvrir un document scanné, toucher l'icône « partager » en haut : l'écran « Exporter » s'ouvre (aperçu de la première page,
   « N pages · texte reconnu inclus », « ≈ x Mo » après un instant ; nom = titre ; PDF choisi ; qualité celle du réglage).
2. Toucher la ligne « Qualité » : le menu montre Basse, Équilibrée, Haute avec « ≈ taille · usage » ; la qualité en cours en
   gras ; en choisir une : la ligne et l'aperçu montrent sa taille.
3. « Partager » : la feuille de partage du système ; vers Gmail (ou Drive) : la pièce jointe s'appelle « <nom>.pdf » et
   s'ouvre.
4. « Ouvrir avec une autre app » : choisir un lecteur PDF ; le texte reconnu se sélectionne et se cherche (« Rechercher »
   d'un mot de la page).
5. « Enregistrer » : le sélecteur de fichiers propose « <nom>.pdf » ; enregistrer dans Téléchargements ; l'app Fichiers
   l'ouvre.
6. Changer le nom du fichier, puis « Enregistrer » : le nom proposé suit (« .pdf » ajouté).
7. Format « Images JPEG » : « Ouvrir avec » disparaît pour plusieurs pages ; « Partager » envoie une image par page
   (« <nom> - 01.jpg »…) ; « Enregistrer » demande un dossier et y écrit une image par page.
8. Un document d'une page en JPEG : « Ouvrir avec » ouvre l'image dans la galerie.
9. Comparer les tailles dans le menu (Basse < Équilibrée < Haute pour des pages de la caméra) et celles des fichiers
   enregistrés.
10. Réglages › Documents › « Qualité d'export par défaut » : dialogue Basse / Équilibrée / Haute avec usage et poids d'une
    page ; choisir Haute, OK : la ligne dit « Haute » ; l'écran « Exporter » suivant part de Haute.
11. Retour sur l'écran « Exporter » : on revient à l'éditeur.
12. Liste Documents : appui long sur un document, « Partager » : l'éditeur s'ouvre directement sur « Exporter ».
13. Sélection de notes et d'un document › Exporter › Markdown, choisir un dossier : « <titre>.md » et « <titre>.pdf » du
    document côte à côte ; refaire : « <titre> (1).md » et « <titre> (1).pdf ».
14. Dans l'éditeur du document, ⋮ › Exporter › Markdown : un dossier est demandé, le PDF est à côté ; ⋮ › Exporter › PDF : un
    fichier, qui est le PDF des pages (pas le texte imprimé).
15. Document dont des pages ne sont pas encore reçues (synchro en cours) : l'écran le dit en rouge, boutons grisés.
16. `adb -s $PIXEL7_SERIAL logcat --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'` pendant ces essais : aucune
    erreur de Notes ; après avoir quitté l'éditeur, `adb -s $PIXEL7_SERIAL shell run-as com.klaver.notes ls cache/exported`
    ne montre plus de dossier `documents`.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **L'écran « Exporter » est un calque de l'éditeur** (comme la page ouverte et la revue), pas une activité à part : même
   fenêtre (document masqué hors des captures), pages et titre en cours. « Partager » d'une liste ouvre donc l'éditeur sur
   cet écran. Où : `EditDocumentActivity.openExport`, `shareNote`.
2. **« Ouvrir avec une autre app » caché pour plusieurs images** (une autre app n'ouvre qu'un fichier) ; montré pour un PDF et
   pour l'image d'un document d'une page. Où : `DocumentExportState.canOpen`.
3. **Copies partagées effacées à la fermeture de l'écran** (et de l'éditeur, et au démarrage suivant), gardées tant qu'il est
   ouvert : une app qui lit la pièce jointe tard (brouillon) la lit encore pendant ce temps. Où : `closeExport`,
   `deleteOrphanTemporaryFiles`.
4. **Un document seul dans un format texte demande un dossier**, pas un fichier, pour que son PDF soit à côté (D29) ; PDF
   impossible (pages pas reçues) : le texte est exporté, un message le dit. Où : `ExportMimeType.needsFolder`,
   `exportDocumentPdfBeside`.
5. **PDF à côté et export « PDF » des notes à la qualité par défaut** du réglage, sans la demander. Où : `writeDocumentPdf`.
6. **Images JPEG** : une page en noir et blanc est un JPEG gris (pas de JPEG à un bit), noms `<nom> - 01.jpg`… (zéros pour
   trier). Pages d'un PDF importé dessinées à `sqrt(pixels × 297/210)` px de haut. Où : `AndroidPageJpegs`,
   `DocumentExports.jpegNames`.
7. **Taille montrée = taille réelle** (l'export écrit sans être gardé, en fond), plutôt qu'une estimation ; coûte un peu de
   calcul pour un gros document. Relevé : avec une page déjà très compressée, Équilibrée peut peser plus que Haute (règle de
   14 : Haute garde la page telle quelle). Où : `DocumentExportModel.measureSizes`, `PdfImages.image`.
8. **Poids d'une page dans le dialogue** : 200 Ko, 400 Ko, 800 Ko (mesurés sur le Pixel 7, page de lettre en couleur ; la
   maquette disait 150 Ko, 600 Ko, 2 Mo). Où : `DocumentExportQuality.bytesPerPage`.
9. **Après « Enregistrer », l'écran reste ouvert** (un message dit où), comme après « Partager ».
10. **Le nom du fichier** se tape sans extension ; le nom écrit est dit sous le champ ; caractères interdits remplacés par
    « _ ». Où : `DocumentExports.fileName`.
11. **Pas d'image Roborazzi du menu de la qualité ouvert** (popup de Compose sous Robolectric) : à regarder à l'essai final
    (point 2).
