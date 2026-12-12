# Documents et scan

Un troisième type de note, **Document**, pour scanner des papiers avec le téléphone, importer des images ou des PDF, les ranger
comme des notes (labels, archive, corbeille, notes masquées, rappels, recherche), les synchroniser avec l'app PC et les exporter en
PDF. Le scan reprend le code de [FairScan](https://github.com/pynicolas/FairScan) (GPLv3, comme Notes), crédité, puis amélioré :
l'interface est refaite dans une phase de design dédiée.

Spec issue de l'interview du 2026-11-21, découpée en sous-étapes le même jour (`/diviser-taches`). La réalisation se fait avec
`/orchestrateur archive/document-scanning/document-scanning.md`, dans une nouvelle session. Le détail de chaque partie est dans le dossier
frère `archive/document-scanning/document-scanning/`, un fichier par sous-étape.

## Suivi des sous-étapes

Découpage du 2026-11-21 (skill `diviser-taches`, validé par l'utilisateur). Orchestration : `/orchestrateur
archive/document-scanning/document-scanning.md`, dans une nouvelle session ; un sous-agent à la fois, sauf 02 puis 03, qui tournent pendant
le design (01), dans un worktree (D37). Statuts : `todo`, `ongoing`, `done`, `canceled`.

| Sous-étape                                                                          | Description                                                                                                         | Statut | Commentaire | Modèle            |
| ----------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- | ------ | ----------- | ----------------- |
| [01 Design](document-scanning/01-design.md)                                         | maquettes de l'app mobile **et** de l'app PC : artefact HTML, plusieurs designs par écran, itérations ; `design/`   | `done` | validé en v5 ; `design/design.md` | `opus` / `high`   |
| [02 Build Android](document-scanning/02-build-android.md)                           | Compose et thème commun dans `:android`, dépendances de FairScan, SDK, TFLite et `fra`/`eng` au build, `arm64-v8a` | `done` | worktree, pendant 01 ; fusionné dans main | `opus` / `high`    |
| [03 Module de traitement d'images](document-scanning/03-module-images.md)           | `imageprocessing` commun aux deux apps, OpenCV sur Android et sur le PC (hors de `/tmp`, dans le `.deb`)            | `done` | worktree, pendant 01 ; fusionné dans main | `opus` / `medium` |
| [04 Modèle et bases](document-scanning/04-modele-bases.md)                          | type `DOCUMENT`, modèle des pages, Room (arrêt D33), schéma du PC, recherche OCR, API des pages et de l'OCR         | `done` | D33 : B (Room 16 avec les repères de synchro) ; `NotePage` commun, schéma PC 4, `DocumentPages` ; limites de synchro fermées ; `Migration14EncryptedTest` déjà rouge avant (voir fichier) | `fable` / `high`  |
| [05 Comportements par type](document-scanning/05-comportements-type.md)             | widgets, conversion, exports texte avec l'OCR, doublons, rappels, notes masquées, des deux côtés                    | `done` | exports avec le texte des pages (commun), pas de PDF de note ni de « Convertir » pour un document, widgets sans document, import JSON en note, doublons par les pages | `opus` / `medium` |
| [06 Synchronisation](document-scanning/06-synchronisation.md)                       | format, refus « mettez à jour », fichiers des pages, fusion des pages, « OCR à refaire », `sync-e2e.sh`             | `done` | format 3, fusion des pages (deux images gardées si retravaillée des deux côtés ; depuis C1 de 21e, la plus récente seule), refus sur les deux écrans, simulation avec documents, un défaut du moteur corrigé ; `sync-e2e.sh` des documents passé sur Pixel 7 ↔ PC en Wi-Fi et par le câble (29 sur 29) ; 20 pages : 8 s et 15 s par le câble, 494 s et 665 s sur un Wi-Fi en panne sous charge ce soir-là (mesure Wi-Fi à refaire en 21 ; faite le 2026-12-06 : 68,0 s du téléphone vers le PC, 36,6 s du PC vers le téléphone) | `fable` / `high`  |
| [07 Sauvegardes](document-scanning/07-sauvegardes.md)                               | documents entiers dans les sauvegardes des deux apps, restauration qui ajoute, `backup-e2e.sh`                      | `done` | fichiers des pages dans `Images/` et `Files/` de l'archive, restauration des deux côtés (un document connu n'est jamais changé : celui de la sauvegarde s'ajoute à côté), sauvegardes de référence refaites avec un document, `backup-e2e.sh` des documents passé sur Pixel 7 ↔ PC ; une ancienne app restaure un document en note sans pages (voir fichier) | `fable` / `high`  |
| [08 Android : onglet et cartes](document-scanning/08-android-onglet-cartes.md)      | segment « Documents », grille et carte, recherche, notes masquées                                                   | `done` | onglet (vue d'ensemble et notes masquées, plus de coche sur le segment choisi), carte A (haut de la page 1, pages, « PDF », texte reconnu en gris), extrait de la page trouvée, feuille « Nouveau document » sur un point d'entrée unique (`startNewDocument`, ouvre l'éditeur des notes en attendant 09–13) ; défaut corrigé : un document devenait une note à la recréation de l'éditeur ; 6 choix à vérifier (voir fichier) | `opus` / `medium` |
| [09 Android : éditeur de document](document-scanning/09-android-editeur.md)         | titre, texte, pages, labels, couleur, rappels, archive, corbeille, masquage, enregistrement qui fusionne            | `done` | éditeur fait (Views des notes + pages en Compose), pages écrites tout de suite et fusionnées, tous les points d'ouverture, 28 tests et 10 images ; défaut corrigé : suppression définitive sans les fichiers des pages ; Pixel 7 jugé bon par l'utilisateur, sa liste de vérifications gardée pour 21 ; 7 choix à vérifier (voir fichier) | `opus` / `high`   |
| [10 Android : caméra](document-scanning/10-android-camera.md)                       | CameraX, segmentation, stabilisation, capture, traitement, pages en haute qualité                                   | `done` | test instrumenté de la caméra reporté à 21 | `opus` / `high`   |
| [11 Android : recadrage et revue](document-scanning/11-android-recadrage-revue.md)  | recadrage avec loupe, revue des pages (ordre, rotation, couleur, suppression, ajout), reprise d'un scan             | `done` | revue M4 A à la fin du scan, recadrage M3 B (poignées des bords, loupe dans le coin opposé, Détecter, Image entière), couleur, mêmes outils sur la page ouverte (Q3) ; page refaite depuis sa photo (`reworkPage` de `:scan-core`, commun avec 19), écrite seulement si inchangée ; pas de reprise (Q1) ; Pixel 7 : test instrumenté vert sans caméra ; 12 choix à vérifier (voir fichier) | `opus` / `high`   |
| [12 Android : OCR](document-scanning/12-android-ocr.md)                             | Tesseract, OCR après traitement, annulable ; OCR refait en fond des pages « à refaire »                             | `done` | Tesseract (`fra`/`eng` copiés hors de l'APK), lecture automatique de toute page « à lire » (caméra, retravail, synchro, PDF sans texte) en fond de l'app puis par `PageTextWorker` sans notification ; écrite seulement sur la page telle que lue (`writeReadText`) ; M10 B (« lecture du texte », « Texte : 1 page sur 3 », « Annuler ») ; Pixel 7 : test instrumenté vert (fr, en, PDF, annulation) ; 10 choix à vérifier (voir fichier) | `opus` / `high`   |
| [13 Android : imports et partage](document-scanning/13-android-imports-partage.md)  | images de la galerie, PDF gardés tels quels (texte extrait), `SEND` / `SEND_MULTIPLE`                               | `done` | galerie (sélecteur de photos, image traitée comme une photo puis revue), PDF en un bloc à l'octet près (texte par pdfbox, pages sans texte à l'OCR), partage en nouveau document (cible « Document Notes »), pages des PDF dessinées (bande, page ouverte, carte) ; défaut corrigé : « texte à refaire » sous un PDF partiel ; Pixel 7 par intents et récepteur de debug ; 9 choix à vérifier (voir fichier) | `opus` / `medium` |
| [14 Fabrication du PDF](document-scanning/14-fabrication-pdf.md)                    | PDF d'un document, même résultat sur Android et sur le PC : qualité, couche de texte, PDF importés repris           | `done` | un seul écrivain compilé par les deux apps (alias de PDFBox ; Apache PDFBox 2.0.37 ajouté au PC), règles dans `:shared`, images et couche de texte dans `:scan-core` ; PDF identiques à l'octet entre les tests des deux apps, relevé commun retrouvé sur le Pixel 7 ; API `DocumentPdfs` pour 15 et 18 ; 12 choix à vérifier (voir fichier) | `opus` / `high`   |
| [15 Android : export](document-scanning/15-android-export.md)                       | partager, SAF, ouvrir avec, JPEG, qualité et sa valeur par défaut, PDF à côté des exports de notes                  | `done` | écran « Exporter » M6 B2 (calque de l'éditeur, aussi par « Partager » d'une liste), PDF ou JPEG, qualité en menu avec la taille réelle, partager / enregistrer (SAF) / ouvrir avec, copies du cache effacées ; réglage M8 A (`documentExportQuality`) ; PDF à côté des exports texte (D29, un document seul demande un dossier), export « PDF » = PDF du document ; Commons : menu à deux lignes ; Pixel 7 : test instrumenté et exports tirés par adb ; 11 choix à vérifier (voir fichier) | `opus` / `medium` |
| [16 Android : langues OCR](document-scanning/16-android-langues-ocr.md)             | réglage des langues, téléchargement sûr à la demande, politique de confidentialité et site                          | `done` | écran M7 A (Compose, sous la barre de l'app) et ligne des réglages ; 118 langues de FairScan, SHA-256 au commit épinglé (`scripts/ocr-languages-table.sh`) ; téléchargement au toucher seulement, HTTPS, URL fixe, pas de redirection, annulé en quittant l'écran ; pas de choix (M7 A : toutes servent) ; Pixel 7 : vrai `deu` (0,8 s), page allemande lue avec, annulation (8 ms), Wi-Fi coupé (`NETWORK`) ; politique, site (build npm vert), `AGENTS.md` ; Commons `23665064f` ; relevé : réglages du PC rouges par Commons `b6341b443` (voir fichier) ; 12 choix à vérifier | `opus` / `high`   |
| [17 PC : menu, colonne et import](document-scanning/17-pc-colonne-import.md)        | entrée « Documents », cartes, recherche, notes masquées, import d'images et de PDF, glisser-déposer                 | `done` | rouge de Commons réparé à part (67 images et 2 tests, pas 8 : toute image avec le menu) ; entrée Documents (compte, Ctrl+3), « Importer… », carte A en grille et lignes C en liste (page 1 d'un PDF par PDFBox), texte reconnu en gris, onglet Documents des notes masquées ; import d'images (image entière, `processCapture`) et de PDF (texte par `PdfDocumentText` et `pdfImportText`, communs avec Android), glisser-déposer à deux zones testé par le modèle ; 3 documents d'exemple (comptes des tests 20 → 23) ; 11 choix à vérifier (voir fichier) | `opus` / `medium` |
| [18 PC : visionneuse et export](document-scanning/18-pc-visionneuse-export.md)      | onglet de l'éditeur, rendu des PDF importés, ouvrir avec l'app par défaut, export PDF, PDF à côté des exports       | `done` | onglet en lecture (pages, PDF importés dessinés, zoom, « Modifier les pages », panneau de la note, texte reconnu replié) et en édition (bande groupée PDF / Scannées, page en grand, texte en deux onglets ; outils de page pour 19), menu ⋮ : PDF (dialogue de qualité en segments, taille mesurée), JPEG, ouvrir avec l'app par défaut (`PrivateTemp`) ; section Documents des paramètres (clé d'Android) ; PDF à côté des exports texte ; essai réel par `--control` (`pdfinfo`, `pdftotext`) et `captureWindow` ; 13 choix à vérifier (voir fichier) | `opus` / `high`   |
| [19 PC : retravail des pages](document-scanning/19-pc-retravail-pages.md)           | ordre, rotation, filtres, recadrage manuel avec loupe, « OCR à refaire », même résultat qu'Android                  | `done` | outils de la page (barre, clic droit, glisser, raccourcis) et « Retravailler la page » P3 A dans l'onglet (poignées des coins et des bords, loupe près du pointeur, flèches, Détecter par OpenCV classique, couleur avec aperçus) ; page refaite depuis sa photo, texte gardé « à refaire » ; recadrage commun aux deux apps (`scan-core/src/crop/`) ; même page que le Pixel 7 (écart moyen ≤ 0,013 sur 255, tolérance 1,0) ; `sync-e2e.sh document-retravail` 20 sur 20 en Wi-Fi ; 14 choix à vérifier (voir fichier) | `opus` / `high`   |
| [20 Crédits et documentation](document-scanning/20-credits-documentation.md)        | crédits de FairScan (D20), site Docusaurus, `documents-scan.md`, `AGENTS.md`, `CLAUDE.md`                           | `done` | en-têtes vérifiés (rien ne manquait), crédits et licences dans `README.md`, `CONTRIBUTORS.md` et la nouvelle page Documents du site ; pages du PC, synchro, sauvegardes, dépannage à jour (build npm vert) ; `documents-scan.md`, `AGENTS.md`, table de `CLAUDE.md` revus ; **Q1** : tranchée par l'utilisateur le 2026-11-28 (D20 mis à jour : pas d'écran « À propos », mais une ligne « Crédits et licences » dans les réglages, 20b) ; 5 choix à vérifier (voir fichier) | `opus` / `medium` |
| [20b Crédits et licences dans les apps](document-scanning/20b-credits-licences-apps.md) | écran « Crédits et licences » ouvert depuis les réglages, Android (dans Commons) et PC, contenu tiré d'une seule source | `done` | écran dans Commons (`CreditsActivity`, `98c060e79`) et section du PC, ligne à la fin des réglages ; source unique `Credits` de `:shared` (59 composants, textes de `shared/credits/` pris des artefacts et des projets, GPL v3 = `LICENSE.md`) ; tableau de `CONTRIBUTORS.md` écrit par `CreditsTest` ; `CreditsModulesTest` des deux apps (tout module Maven crédité) ; images claires et sombres ; 8 autres apps compilent ; `SOURCE_URL` vide (pas de ligne « Code source ») ; relevé : `checkArdoiseSources` rouge par Commons (voir fichier) ; 9 choix, 1 question | `opus` / `high` |
| [21 Essais de bout en bout](document-scanning/21-essais-bout-en-bout.md)            | `sync-e2e.sh` et `backup-e2e.sh` avec des documents, ancienne app qui refuse, liste de vérifications finale         | `done` | l'utilisateur a fait la liste finale (neuf passages, 2026-12-04 au 09, [`tests-manuels.md`](tests-manuels.md)) ; reste hors de la sous-étape : Q17 (adresse du code source avant de publier) | `opus` / `high`   |
| [21b Essais de l'interface Android](document-scanning/21b-essais-interface-android.md) | boucle : un agent essaie les points téléphone de la liste finale (captures, `uiautomator`), un autre corrige, jusqu'à ne plus rien trouver | `done` | A1 à A34 : vérifiées, ou corrigées et validées par l'utilisateur (A5, A33 : pas un défaut) ; Q1 à Q5 répondues ; ajoutée le 2026-11-28 ; clôturée le 2026-12-10 | `sonnet` / `high` puis `opus` / `high` |
| [21c Essais de l'app PC](document-scanning/21c-essais-app-pc.md) | boucle : un agent essaie les points PC de la liste finale (`--control`, capture de la fenêtre), un autre corrige | `done` | P1 à P18 : vérifiées, ou corrigées et validées par l'utilisateur (P12 : pas un défaut, P16 : non reproduite) ; ajoutée le 2026-12-03 ; clôturée le 2026-12-10 | `sonnet` / `high` puis `opus` / `high` |
| [21d Conformité à la maquette](document-scanning/21d-conformite-maquette.md) | chaque écran Android et PC comparé à la maquette, écarts écrits puis corrigés par les tours de 21b et 21c | `done` | ajoutée le 2026-12-03 ; écarts MA et MP vérifiés, et toutes leurs questions tranchées par l'utilisateur (Q1 à Q13) | `sonnet` / `high` (comparaison) |
| [21e Corrections des choix](document-scanning/21e-corrections-choix.md) | réponses de l'utilisateur aux choix et questions Q1–Q17 : lots A (Android), B (PC), C (commun) | `done` | lancée le 2026-12-07 ; lots A, B, C faits, « Tout vérifier » vert, tests de l'utilisateur OK (voir « Résultat » du fichier) ; ses retours dans 21f | `opus` / `high` |
| [21f Corrections après le test de 21e](document-scanning/21f-corrections-test-21e.md) | retours des tests de 21e : lots A (Android), B (PC, corbeille), C (progression de la synchro) | `done` | lots A, B, C faits, « Tout vérifier » vert, tests de l'utilisateur OK ; en plus : saut de l'en-tête de l'accueil corrigé (`ce1703c7`) | `opus` / `high` |
| [21g Icônes du menu et images d'une note](document-scanning/21g-icones-menu-images.md) | icônes du menu ⋮ de l'accueil (Android), indice des images d'une note (points et « 2 / 5 », deux apps) | `done` | G1 à G4 faits et validés par l'utilisateur (2026-12-09) | `opus` / `medium` |
| [22 Revue finale](document-scanning/22-revue-finale.md)                             | revue complète sans contexte, rapport `22-rapport-revue.md`                                                         | `done` | [`22-rapport-revue.md`](document-scanning/22-rapport-revue.md) : 0 bloquant, 20 à corriger (11 code et tests, 9 doc), 31 remarques ; e2e non relancés (appairage) | `opus` / `high`   |
| [22b Corrections de la revue](document-scanning/22b-corrections-revue.md) | 26 points confirmés de la revue : L1 Android, L2 PC et commun, L3 doc, L4 essais de bout en bout | `done` | 26 points corrigés (L1 à L4), « Tout vérifier » vert le 2026-12-10, mise à jour réelle 7.11.4 → HEAD vérifiée | `opus` / `high` |

**Tests manuels de l'utilisateur** (2026-12-04, fin de 21) : [`tests-manuels.md`](tests-manuels.md) rassemble tout ce qui reste à faire à la main (29 points : téléphone, PC, les deux appareils, design) et les 17 questions à trancher, avec les commandes d'installation, de lancement et d'effacement. L'utilisateur répond par les numéros qui diffèrent et les lettres des questions ; 21 passe à `done` avec ses résultats, puis 22.

Notes pour l'orchestration :

- **Ordre** : l'éditeur Android (09) vient avant le flux de scan (10–11), pour que le scan ait un vrai point d'entrée et range ses pages
  dans un document. Le chargement d'OpenCV sur le PC (prévu en P10) est fait dès 03, car c'est une fondation. La correspondance avec les
  phases d'origine est dans « Phases ».
- **Parallélisme (D37)** : 02 puis 03 tournent pendant 01, dans un worktree **à côté du dépôt**
  (`git worktree add ../Notes-fondations -b feat/documents-fondations`), car `settings.gradle.kts` inclut `../commons` par un chemin
  relatif : un worktree placé ailleurs ne trouverait pas Commons. Dans le worktree, les sous-agents ne touchent pas à ce tableau. Après
  03, l'orchestrateur fusionne la branche dans `main` et met à jour leurs lignes. 01 ne touche ni au build ni au code ; aucun des trois
  n'a besoin du Pixel 7 en même temps qu'un autre (02 et 03 ne s'en servent que pour vérifier que l'app démarre).
- **Pixel 7 (D35)** : un seul sous-agent à la fois s'en sert ; il est branché au PC, les sous-agents l'utilisent sans demander.
- **Arrêts prévus pour l'utilisateur** :
  - 01 : itérations sur l'artefact jusqu'à la validation.
  - 04 : décision sur la version 16 de la base (D33).
  - Listes de vérifications sur le Pixel 7 à la fin de 09 (avec l'onglet de 08), de 11 (caméra de 10 comprise), de 13 (avec l'OCR de 12),
    de 15 et de 16.
  - Vérifications sur l'app PC (dossier d'essai) à la fin de 18 (avec 17) et de 19.
  - 21 : liste de vérifications finale.
  - À tout moment, déverrouiller le Pixel 7 ou accepter une autorisation sur le téléphone.
- **Vérifications par l'utilisateur (consigne du 2026-11-22)** : l'utilisateur ne vérifie plus à la main en cours de route ; il
  vérifiera tout à la fin (21). Les sous-étapes qui prévoyaient une liste de vérifications (11, 13, 15, 16, 18, 19) font leurs essais
  elles-mêmes : Pixel 7 (installation, récepteur de debug, `logcat` filtré, tests instrumentés), app PC sur un dossier d'essai
  (`--headless`, `--control`, `:desktop:captureWindow`), Roborazzi. Elles écrivent quand même la liste numérotée dans leur fichier,
  pour l'essai final, et ne s'arrêtent pas pour elle.
- **Réseau instable (consigne de l'utilisateur, 2026-11-22)** : le Wi-Fi du laptop perd la plupart de ses paquets sous charge (mesuré
  en 06). Un agent qui essaie la synchro ou les sauvegardes Pixel 7 ↔ PC ne creuse pas longtemps la piste d'un bug de l'app quand un
  essai traîne ou finit sur des délais : contrôle rapide du réseau (`ping` laptop → téléphone pendant le blocage), puis le câble
  (`--usb` avec `NOTES_E2E_PORT=47231`, voir `docs/agent/synchronisation.md`). Un bug du code ne se cherche que si l'essai échoue
  aussi par le câble.
- **Points relevés en route, à reprendre à la revue finale (22) ou dans une sous-étape de corrections** :
  - **Réglés depuis (2026-12-10, D5 de la revue 22)** : `Migration14EncryptedTest` (retiré par 22b avec les migrations d'avant la
    version 15, A4) ; build du site sans `yarn` (`NO_UPDATE_NOTIFIER=1 npm run build`, vert en 16, 20 et 22b) ;
    `:desktop:checkArdoiseSources` (reporté par 21e, B5, `022c741c`) ; `MainModelSettingsTest` (`cdc5b93b`) ; tas des tests JVM
    d'Android à **1,5 Go** (`1536m`, `android/build.gradle.kts`), pas 1 Go ; test instrumenté de la caméra lancé en 21 ; message
    vide des notes masquées du PC et `hidden-notes.mdx` (A5 de 22b) ; barre « Ajout des fichiers » (A10) ; Q1 de 20 (D20) ; mesure Wi-Fi
    des 20 pages (2026-12-06 : 68,0 s et 36,6 s). Encore ouvert : Q17 (`Credits.SOURCE_URL`, avant de publier).
  - `Migration14EncryptedTest` (instrumenté) échoue déjà avant 04 : il attend la révision 1 pour chaque note migrée, ce que
    `SyncTracking.spread` ne donne plus (constaté par 04 sur `b1ced241`). Non corrigé.
  - Build du site non vérifié en 04 (`yarn` absent) : `documentation/docs/linux-app/pairing-and-sync.mdx` est à relire et à construire.
  - Tests de sauvegarde à données aléatoires limités à `NOTE` et `LIST` par 04 : remis à `Type.entries` en 07, avec des
    pages au hasard.
  - Relevés par 06 (détail : `06-synchronisation.md`, `docs/agent/synchronisation.md`) : la correction du moteur
    « suppression croisée » (`SyncSession.plan`, toutes les notes) est à relire ; une limite plus ancienne que le chantier
    est mesurée par un test ignoré (échanges sans fin quand tous les messages se croisent :
    `SyncSessionSimulationTest.changesInAnyOrderWhenEveryMessageCrosses`) ; le site n'annonce pas encore les documents
    synchronisés (20).
  - Relevés par 07 (détail : `07-sauvegardes.md`) : une app d'avant ce chantier restaure un document d'une sauvegarde
    nouvelle en note sans pages, sans rien dire (à écrire sur le site, 20) ; `importRawDatabase` d'Android garde les pages
    d'une base nue telles quelles, fichiers absents compris, comme les pièces jointes (à relire en 22) ; en 09, voir si
    l'éditeur de document lance la sauvegarde « en quittant une note » à chaque page ajoutée.
  - Relevés par 05 : le sort d'un corps trop long est décidé en 07 (coupé à la limite, jamais découpé) ; en 08 et 17, un document masqué
    n'est listé nulle part tant que l'onglet Documents n'existe pas ; en 15 et 18, brancher le PDF sur les points d'ajout
    (`exportDocumentPdfBeside`, `NoteExport.exportToFolder(besideDocument = …)`) et remettre l'export PDF d'un document
    (`ExportMimeType.offeredFor`).
  - Relevés par 10 : le test instrumenté de la caméra (`DocumentScanInstrumentedTest`) n'a pas tourné, l'accès à l'appareil photo
    étant coupé sur le Pixel 7 ; à lancer en 21 (réponse de l'utilisateur). Le tas des tests JVM est passé à 1 Go
    (`OutOfMemoryError` à 512 Mo) : un éditeur ouvert sous Robolectric reste en mémoire jusqu'à la fin de la JVM (~9 Mo par
    ouverture, déjà en 09), cause non trouvée, à chercher en 22.
  - Relevés par 14 : `ktfmtCheck` ne vérifie pas les dossiers de sources ajoutés hors des modules (`scan-core/src/pdfbox`,
    `scan-core/src/pdfboxTest`) ; seul le hook de commit les formate (à voir en 22). `MainModelSettingsTest` (PC) est tombé une
    fois dans la suite complète, sans lien, puis passé 3 fois sur 3 : test peut-être instable.
  - Relevés par 15 : `DocumentImportTest.anImageThatCantBeReadIsCountedAndTheOthersAdded` (13) est instable selon l'ordre des
    tests (fichier laissé par un autre test dans le dossier des images). Pas d'image Roborazzi du menu de qualité ouvert (popup
    Compose bloquant sous Robolectric) : à regarder en 21. Commons `2045624f6` (`ArdoiseMenuItem` : `supportingText`,
    `selected`) : vérifier en 22 que les autres apps de `~/projects/android-apps` compilent toujours.
  - Relevés par 16 : le build du site se vérifie sans `yarn` : `NO_UPDATE_NOTIFIER=1 npm run build` dans `documentation/` (node
    de nvm), vert en 16 ; la page `pairing-and-sync.mdx` de 04 est donc vérifiable (20). Point rouge du PC venu de Commons
    (`b6341b443`, « Paramètres » devenu « Réglages ») : 8 images des réglages (`Settings_*`, `Labels_hidden_light`) et
    `SettingsScreenTest.theLanguageChangesTheTextsAtOnce` échouent ; confié à 17 (réenregistrer, corriger le texte attendu).
    Fait en 17 (`39bca5ad`) : en réalité 67 images (toutes celles qui montrent le menu) et deux tests (le second :
    `EditorAttachmentsScreenTest.aRecordingLeftAsksWhetherToSaveIt`, `discard` devenu « Abandonner »).
  - Relevés par 18 : `DocumentTabTest.aVersionReceivedIsShownAtOnce` (PC) a lâché une fois dans la suite complète (attente portée
    à 30 s), à relire en 22 s'il retombe.
  - Relevés par 19 : `ktfmtCheck` ne vérifie pas non plus `scan-core/src/crop/`, `cropTest/` ni `reworkContract/` ; relire les
    seuils de `findPageOnPhoto` (22). **Commits** : `git commit -- <chemins>` committe les fichiers non formatés (le hook formate
    l'index principal) : lancer `ktfmtFormat` et `:scan-core:ktfmtPrecommit` avant de committer.
  - Relevés par 17 : « Détecter » (détection OpenCV classique sans masque) n'existe pas encore sur le PC, l'import prend l'image
    entière (19) ; position du badge « N fichiers » du glisser (point AWT × densité de Compose) à vérifier à l'échelle 1,15 de
    l'utilisateur (21).

  - Relevés par 20b : `:desktop:checkArdoiseSources` est rouge depuis les commits de Commons `2be9c188d` et `c628f3c51`
    (séparateurs, autre session) : reporter le changement sur les composants Compose du PC, puis
    `:desktop:updateArdoiseSources`. `NoteModelLifecycleFuzzTest` (Android, graine 29) est tombé une fois dans la suite
    complète et passe seul : test peut-être instable. Avant de publier : remplir `Credits.SOURCE_URL`.

  - Relevés par 21 : par `am instrument` (sans effacer l'app), les tests qui héritent de `UiTestBase` (`DataSchemaMigrationsTest`…)
    changent la vraie base et les vrais réglages : `DataSchemaMigrationsTest` a chiffré la base du Pixel 7 et activé le verrou
    biométrique (Q1 de 21). Les tests de `com.klaver.notes.scan` laissent des notes dans la vraie base (« Essai revue », « Essai
    OCR ») : à faire ranger (22). Défaut de 06 trouvé par l'essai de D15 et corrigé (test rouge d'abord) : un `hello` au
    format 2 n'écrit pas `version` ni `readableSince` (valeurs par défaut de son app), la nouvelle app y lisait les siennes et
    son écran ne disait pas « mettez à jour » (`SyncFormat.decode`, à relire en 22).
  - Relevés par 21 (quatrième passage) : la suite JVM d'Android était rouge dans la suite complète seulement (22 tests des écrans
    des documents, verts seuls) : répartiteur de Compose (`AndroidUiDispatcher`) bloqué par un test d'avant ; corrigé dans les
    tests (`3b356d3b`, `ComposeUiDispatcherTest` rouge d'abord), trois jeux d'images faux réenregistrés. Pour 22 : le message
    vide des notes masquées du PC (`desktop_empty_hidden_notes_message`) et la page `hidden-notes.mdx` du site oublient les
    documents.

## Objectif et critères d'acceptation globaux

- Un document est une note de type `DOCUMENT` sur les deux apps, avec tout ce qu'a une note (D1, D2) et des pages (D3, D4). On le crée
  par le scan, l'import ou le partage (D7) ; on l'exporte (D8, D9) ; il se synchronise (D14, D15) et va dans les sauvegardes (D17).
- Toutes les décisions D1 à D37 sont tenues, comme les règles du chantier, de `CLAUDE.md` et d'`AGENTS.md`.
- Chaque sous-étape se termine sur un build et des tests verts des modules touchés. À la fin, la commande « Tout vérifier » de
  `CLAUDE.md` est verte, avec les tests du module de 03.
- Aucune note de l'utilisateur ne se perd : migrations testées (base chiffrée comprise), fusion des pages sans perte, restauration qui
  ajoute sans remplacer.
- `scripts/sync-e2e.sh` et `scripts/backup-e2e.sh` passent avec des documents (Pixel 7 ↔ PC). L'utilisateur a validé la liste de
  vérifications finale de 21.
- La documentation est à jour : `docs/agent/documents-scan.md` (dans la table de `CLAUDE.md`), `AGENTS.md`, le site, les crédits (D20).
- Une revue finale sans contexte est faite (22), et ses suites ont été décidées avec l'utilisateur.

## Décisions de l'utilisateur

Ces décisions sont prises : un agent ne les remet pas en cause sans demander.

| #   | Sujet                    | Décision                                                                                                                                                                                                                                                                                       |
| --- | ------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D1  | Modèle                   | Un document est une **note de type `DOCUMENT`** (troisième valeur de `Type` sur Android et de `NoteType` dans `:shared`), avec tout ce qu'a une note : titre, labels, couleur, épinglage, archive, corbeille, notes masquées, rappels, recherche.                                               |
| D2  | Contenu                  | Titre, **corps de texte** (mis en forme comme une note), **pages**.                                                                                                                                                                                                                            |
| D3  | Stockage d'une page      | Pour chaque page scannée : la **photo d'origine**, la **page traitée** et ses réglages (quadrilatère, rotation, mode de couleur…), le **texte OCR**. Le PDF n'est **pas stocké** : il est fabriqué à l'export ou à l'ouverture.                                                                 |
| D4  | PDF importé              | Gardé **tel quel** (octets d'origine, texte et liens compris). On peut y ajouter des pages scannées : l'export produit alors un PDF fusionné. **Mise à jour du 2026-12-10** (décisions de l'utilisateur depuis 21c) : le fichier gardé reste tel quel (octets d'origine), mais **à l'export** un PDF n'a **aucune métadonnée** (ni `Info`, ni XMP : P8, 2026-12-04) : un document qui n'est qu'un PDF importé sort comme ce PDF fusionné seul, **sauf un PDF importé signé, seul dans le document, qui sort à l'octet près** (C3 de 21e, 2026-12-08 ; une signature que la fusion casserait n'est plus « signée », A2 de 22b). **Supprimer une page** d'un PDF importé n'enlève que cette page : le fichier est réécrit sans elle (nouveau fichier, PDFBox, les deux apps), son texte suit, et la dernière page retire le bloc (P9, 2026-12-05). |
| D5  | Navigation Android       | Troisième segment **« Documents »**, à droite de « Notes » et « Listes », dans le sélecteur de la vue d'ensemble (`overview_tabs.xml`, `MaterialButtonToggleGroup`, préférences `overviewTab` / `hiddenOverviewTab`). Il n'y a pas de menu latéral sur Android.                                |
| D6  | Navigation PC            | Entrée « Documents » dans le menu de gauche (`NavigationMenu`), après « Listes ».                                                                                                                                                                                                              |
| D7  | Sources                  | Appareil photo, images de la galerie, PDF existants, **partage vers l'app** (intent `SEND` / `SEND_MULTIPLE` d'images et de PDF), **import sur le PC** (images, PDF).                                                                                                                         |
| D8  | Export Android           | Partager, enregistrer dans un dossier (SAF), ouvrir avec une autre app, exporter les pages en images (JPEG).                                                                                                                                                                                   |
| D9  | PC                       | **Visionneuse dans l'app par défaut** (un onglet de l'éditeur : pages, texte, labels), bouton « Ouvrir avec l'app par défaut » (PDF fabriqué dans `PrivateTemp`, puis `xdg-open`), exporter le PDF, **retravailler les pages** (ordre, suppression, rotation, filtres, recadrage à la main). |
| D10 | Traitement sur PC        | Recadrage **manuel** et filtres avec le module de traitement d'images commun (OpenCV sur JVM). Pas de détection automatique par le modèle TFLite sur le PC : il propose un quadrilatère (image entière, ou détection OpenCV classique) à ajuster.                                             |
| D11 | OCR                      | Tesseract, **sur Android seulement**. Le texte reconnu est gardé avec la page, **synchronisé**, utilisé par la **recherche** de l'app sur les deux appareils et comme **couche de texte** du PDF exporté.                                                                                    |
| D12 | Langues OCR              | Français et anglais **embarqués** dans l'APK. Un **réglage Android permet de télécharger d'autres langues** (modèles `tessdata_fast`, comme FairScan) : l'app a déjà la permission réseau (synchro locale), le téléchargement se fait seulement à la demande de l'utilisateur. **Précision du 2026-12-10** (revue 22, A9 et 16.5 → A) : le téléchargement continue tant que l'écran des langues est ouvert, même si l'app passe en fond, et s'arrête en quittant l'écran ; il envoie le `User-Agent` standard d'Android (version d'Android et modèle du téléphone), dit par la politique de confidentialité et le site. |
| D13 | OCR sur PC               | Aucun. Voir D25 pour une page retravaillée sur le PC.                                                                                                                                                                                                                                          |
| D14 | Synchro                  | Originaux **et** pages traitées synchronisés (fichiers par empreinte, comme les pièces jointes).                                                                                                                                                                                                |
| D15 | Compatibilité            | Le format d'échange monte avec **`READABLE_SINCE`** : un appareil qui n'est pas à jour refuse la session avec un message « mettez à jour l'app » ; rien ne se perd. L'utilisateur met à jour les deux apps. **Mise à jour du 2026-12-10** : le format d'échange est passé à **4** en 21f (la progression globale de la synchro), lisible depuis 3 : `VERSION = 4`, `READABLE_SINCE = 3` ; une app au format 3 synchronise comme avant. Le refus « mettez à jour » est un bandeau `warning` « Mettez à jour Notes sur … » et l'état « À mettre à jour » du menu du PC (Q9, C4 de 21e). |
| D16 | Sécurité Android         | Fichiers des documents stockés **comme les pièces jointes actuelles** (`filesDir/attachments`, ou le dossier public si l'utilisateur l'a choisi). Pas de chiffrement en plus. Sur le PC, chiffrés comme toutes les pièces jointes (`AttachmentStore`).                                       |
| D17 | Sauvegardes              | Documents **inclus en entier**, originaux et texte OCR compris, dans le format de Notes Android, lu et écrit par les deux apps.                                                                                                                                                                 |
| D18 | Interface du scan        | En **Compose** dans `:android`, pour les seuls écrans des documents et du scan, habillés avec le design commun avec le thème et les composants Compose de Commons (`commons/…/compose/theme`, `compose/components/ardoise`). Le reste de l'app reste en Views. **Mise à jour du 2026-12-10** (décisions de l'utilisateur) : Compose sert aussi, hors des écrans des documents, à la visionneuse des PDF joints aux notes (`ViewPdfActivity`, A26 de 21b) et au bandeau « Mettez à jour » de l'écran des appareils (`DevicesFragment`, `ArdoiseBanner` dans un `ComposeView`, C4 de 21e) ; le reste de l'app reste en Views. |
| D19 | Code de FairScan         | **Copié une fois** dans de nouveaux modules, sans suivi de l'amont : le traitement d'images (`imageprocessing`, JVM pur) devient un module commun à Android et au PC, les écrans vont dans `:android`. Départ : FairScan v2.4.0, commit `1f0fce5` (2026-11-18), noté dans les crédits.        |
| D20 | Crédits                  | En-têtes de copyright FairScan gardés dans chaque fichier repris ; écrans « À propos » et licences (Android et PC) ; `README.md` et `CONTRIBUTORS.md` ; page Documents du site Docusaurus. **Mise à jour du 2026-11-28** (l'utilisateur compte publier l'app) : pas d'écran « À propos », mais une ligne « Crédits et licences » dans les réglages des deux apps, qui ouvre un écran court (sous-étape 20b). |
| D21 | Ordre                    | **Le design d'abord** (phase P1), avant toute intégration, pour ne pas intégrer une interface qu'on jettera.                                                                                                                                                                                    |
| D22 | Design                   | L'agent de la phase de design fait un **artefact HTML avec plusieurs designs différents** de chaque écran, pour itérer avec l'utilisateur jusqu'au design voulu. La carte d'un document dans les listes est décidée là.                                                                       |
| D23 | Scanner à plat sur PC    | **Plus tard** : noté dans « Évolutions possibles », pas planifié.                                                                                                                                                                                                                              |

### Réponses aux questions ouvertes (2026-11-21)

Les questions ouvertes de la première version de la spec ont reçu une réponse : les agents sont autonomes sur ces points. D36 et D37
ont été décidées au découpage.

| #   | Phase  | Sujet                     | Décision                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| --- | ------ | ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D24 | P4     | Conflits sur les pages    | L'agent du protocole **choisit lui-même** la meilleure fusion des pages (ajouts, suppressions, ordre, réglages d'une page changés des deux côtés) et la documente. Il suit les règles de la fusion actuelle : rien ne se perd en silence, le même résultat quel que soit l'ordre d'arrivée, et `SyncSessionSimulationTest` reste vert avec des documents. **Mise à jour du 2026-12-10** (21e, réponses de l'utilisateur) : une page **retravaillée sur les deux appareils** avant la synchro garde **seulement l'image de la version changée en dernier** (C1, 06.1 → A ; plus de deux entrées l'une après l'autre) ; un document **dans la corbeille** que l'utilisateur modifie sur l'autre appareil (titre, texte, pages) en sort, la lecture du texte (OCR) en fond ne l'en sort pas (C2, 06.7). |
| D25 | P4, P6 | OCR d'une page du PC      | Une page recadrée ou filtrée sur le PC garde son ancien texte (la recherche continue de la trouver) et est marquée **« OCR à refaire »**. Le téléphone refait l'OCR quand il la reçoit, en fond, **sans notification ni service de premier plan** (même règle que `SyncManager`), puis renvoie le texte par la synchro. Si la page a encore changé pendant l'OCR (son empreinte n'est plus la même), le résultat est jeté et la page reste à refaire.                                 |
| D26 | P2     | Taille de l'APK           | APK **`arm64-v8a` seulement** (`abiFilters`). Robolectric et les tests JVM ne sont pas touchés ; l'émulateur x86_64 n'est plus pris en charge (à dire dans `docs/agent/`).                                                                                                                                                                                                                                                                                                                 |
| D27 | P3     | Conversion                | **Aucune** conversion entre note et document, dans aucun sens. Les menus « Convertir » ne proposent pas le type Document.                                                                                                                                                                                                                                                                                                                                                                  |
| D28 | P3     | Widgets                   | Les widgets Android **ne proposent pas de document**. Un document ne peut pas être choisi, et un widget existant ne pointe jamais vers un document.                                                                                                                                                                                                                                                                                                                                         |
| D29 | P3, P9 | Exports de notes          | Pour un document, les exports TXT, Markdown, HTML et JSON des deux apps contiennent le **titre, le corps et le texte OCR** des pages, et **le PDF du document à côté** (dans le dossier choisi, ou dans l'archive quand l'export en fait une).                                                                                                                                                                                                                                              |
| D30 | P2     | Modèle TFLite et langues  | Le modèle de segmentation (release `v1.2.0` de `pynicolas/fairscan-segmentation-model`) est **téléchargé au build, gardé en cache et contrôlé par une empreinte SHA-256** : le réseau ne sert qu'au premier build, et le dépôt ne contient aucun binaire. Même chose pour les langues embarquées `fra` et `eng` (`tessdata_fast`, commit épinglé). L'agent vérifie et note la licence du modèle.                                                                                       |
| D31 | P6, P7 | Qualité des pages         | Les pages sont gardées en **haute qualité fixe** : la page traitée en `HIGH` de FairScan, et l'original dans le JPEG d'origine de la caméra (ou l'image importée telle quelle). À l'**export**, on choisit Basse, Équilibrée ou Haute, avec une valeur par défaut dans les réglages (Android et PC).                                                                                                                                                                                       |
| D32 | P2     | SDK                       | **Seulement si les dépendances l'exigent**, l'agent monte **compileSdk et targetSdk à 37** dans Commons (version catalog `commonsLibs`), dans un commit à part sur `klaver`. Il relit les changements de comportement de l'API 37 pour Notes (permissions, réseau local, arrière-plan), et les autres apps de `~/projects/android-apps` qui dépendent de Commons doivent toujours compiler. Sinon, rien ne change.                                                                          |
| D33 | P3     | Base Room 16              | **L'agent s'arrête et demande à l'utilisateur** avant de créer la version 16 de la base Room. `AGENTS.md` dit en effet qu'on a décidé de ne pas faire de version 16, à cause des limites connues de la synchro (`SyncKnownLimitsTest`). Il lui présente les choix possibles : une version 16 pour les documents seulement, ou une version 16 qui lève aussi ces limites, ou une autre solution. Il attend la réponse. C'est le **seul arrêt prévu** en dehors du design (P1) et des vérifications à la main. **Réponse (2026-11-21) : une version 16 qui porte les documents et lève aussi les deux limites connues de la synchro, branchées dès 04.** **Mise à jour du 2026-12-10** (22b, décision de l'utilisateur du 2026-12-09) : les anciennes versions de l'app ne sont plus à supporter pour les migrations de la base d'Android. **Minimum = la version installée sur le Pixel 9a** (Notes 7.11.4 debug, `0a8a4f0a`, base **version 15**) : les migrations Room avant la version 15 et leurs tests sont retirés, 15 → 16 garde toutes les données (base chiffrée comprise) ; une base plus ancienne que 15 ne s'ouvre pas, sans être effacée (pas de `fallbackToDestructiveMigration`). Le PC garde ses migrations. |
| D34 | P2–P10 | Composants dans Commons   | Un composant Compose (ou une ressource) qui manque à Commons, l'agent **l'ajoute lui-même** sur `klaver`, dans des commits à part, avec les samples à jour, sans casser les autres apps.                                                                                                                                                                                                                                                                                                    |
| D35 | toutes | Pixel 7 de test           | Le **Pixel 7 de test est branché au PC** (`ANDROID_SERIAL=$PIXEL7_SERIAL`). Les agents s'en servent **sans demander** pour installer l'app debug, lancer les tests instrumentés et les essais de bout en bout (`sync-e2e.sh`, `backup-e2e.sh`). **Un seul agent à la fois sur le Pixel 7** (voir « Règles du chantier »).                                                                                                                                                                 |
| D36 | P3, P6, P9 | Texte des PDF importés | Les pages d'un PDF importé comptent dans la recherche. À l'import (Android et PC), on **extrait le texte du PDF lui-même**. Une page sans texte (PDF scanné ailleurs) passe à l'**OCR sur le téléphone, pour la recherche seulement** : le PDF exporté reste tel quel (D4). Une page sans texte importée sur le PC est marquée « OCR à refaire », comme en D25.                                                                                                                          |
| D37 | P1, P2 | Parallélisme              | Par exception à D21, les fondations sans interface (sous-étapes 02 puis 03 : build, module de traitement d'images) tournent **pendant le design**, dans un worktree à côté du dépôt. Rien de l'interface n'est intégré avant la validation du design.                                                                                                                                                                                                                                      |

## Contexte technique

### FairScan (`~/projects/android-apps/not-our-apps/FairScan`)

- `imageprocessing/` : module **JVM pur** (Kotlin, OpenCV `org.openpnp:opencv` 4.9) : détection du document (`DocumentDetection`,
  `quad/`), perspective (`Perspective`), amélioration et modes de couleur (`PostProcessing`, `ColorDetection`), noir et blanc compact
  (`BitonalPacking`), aide à l'OCR (`Ocr`). Il a ses tests. C'est ce qui permet le traitement sur le PC (D10).
- `app/` : Compose, CameraX 1.6, LiteRT 1.4 (segmentation, modèle `fairscan-segmentation-model.tflite` téléchargé au build depuis les
  releases GitHub, D30), OpenCV Android 4.12, `pdfbox-android` (`AndroidPdfWriter`, couche de texte OCR inspirée de `pdfrenderer.cpp`
  de Tesseract), `tesseract4android` (`OcrService`, `OcrLanguageRepository` : téléchargement depuis
  `raw.githubusercontent.com/tesseract-ocr/tessdata_fast`), DataStore, `reorderable`, `zoomable`, `aboutlibraries`.
- Écrans : caméra (`CameraScreen`, `QuadStabilizer`), recadrage avec loupe (`CropScreen`, `QuadOverlay`, `MagnifyingGlass`), document
  (`DocumentScreen` : pages, ordre, rotation), export (`ExportScreen`), réglages (dont `OcrLanguagesScreen`), reprise d'une session
  (`ResumeScanScreen`).
- Écart de versions à concilier : FairScan est sur AGP 9.5.1, targetSdk 37, lifecycle 2.11 et Compose BOM 2026.09. Notes est sur
  AGP 9.4.1 et compileSdk 36 (Commons), et `gradle/libs.versions.toml` note déjà que lifecycle 2.11 exige compileSdk 37.
- La couche de texte du PDF de FairScan place chaque mot à sa position (`OcrTextBox`, `OcrCoordinateConverter`,
  `AndroidPdfWriter.OcrDocument`) : garder seulement le texte ne suffit pas pour un PDF cherchable bien aligné (voir 04 et 14).

### Notes

- Le type d'une note : `Type` (Android, `data/model/Type.kt`, environ 40 usages de `Type.LIST`) et `NoteType` (`:shared`, environ 50
  usages de `NoteType.LIST` côté PC et `:shared`). Chaque `when` sur le type est à revoir.
- Pièces jointes : Android `filesDir/attachments` (`IOExtensions.kt`), sous-dossiers `Images/`, `Files/`, `Audios/`, empreintes
  `AttachmentHash` ; PC `AttachmentStore` (chiffré), copies en clair dans `PrivateTemp` seulement ; synchro des fichiers par empreinte,
  par morceaux de 256 Kio, reprise d'un fichier interrompu.
- Base Android : Room version **16** depuis la sous-étape 04 (D33 : colonne `BaseNote.pages`, table `PageTextIndex`, repères
  `SyncDevice.sentRevision` et `seenRevision`). L'ancienne décision « pas de version 16 » d'`AGENTS.md` est levée, et les deux
  limites connues de la synchro sont fermées (`SyncKnownLimitsTest`, `SyncPhoneMarksTest`).
- Base du PC : schéma **4** depuis 04 (`desktop/schemas/`, table `PageTextIndex`), migrations dans `Schema.MIGRATIONS`,
  écritures par `NotesWriter` seulement.
- Modèle des pages, API (`DocumentPages`, `PageTexts`) et états intermédiaires jusqu'à 06 et 07 :
  `docs/agent/documents-scan.md`, « Modèle des documents ».
- Format d'échange : `SyncFormat` (`VERSION = 4`, `READABLE_SINCE = 3` ; le 3 depuis la sous-étape 06, le 4 depuis 21f : information de progression seulement ; 2 et 1 avant).
- Compose sur Android : Commons (`klaver`) fournit un thème et des composants communs en Compose (`commons/src/main/kotlin/com/klaver/commons/compose/`).
  Un composant qui manque se fait dans Commons (commit à part sur `klaver`), jamais une copie dans Notes.

## Règles du chantier

En plus de `CLAUDE.md` et `AGENTS.md` :

- **Un bug, d'abord un test rouge**, y compris pour les défauts de FairScan trouvés en route.
- **Comportement des deux côtés** : ce que les deux apps font (modèle, fusion, format, recherche, fabrication du PDF, filtres) est dans le
  code commun ou porté avec ses tests, et testé des deux côtés.
- **Rien de FairScan qui contourne Notes** : pas de DataStore à part (préférences par `NotesPreferences`, réglages du PC par
  `SettingsStore`), pas de dossier de fichiers à part (les fichiers des documents sont des pièces jointes de Notes), pas d'écriture en
  base hors des chemins prévus (`SyncDao`, `NotesWriter`, `AndroidSyncStore`).
- **Code repris de FairScan** : en-têtes de copyright gardés dans chaque fichier repris, commit de départ noté (D19, D20) ; `ktfmt`
  s'applique aux fichiers repris ; adapté plutôt que réécrit sans raison.
- **Design** : les sous-étapes d'interface se conforment à `archive/document-scanning/design/design.md` et à `maquette.html` (01).
- **Réseau** : le seul accès hors du réseau local est le téléchargement d'une langue OCR, **à la demande** de l'utilisateur, en HTTPS,
  vers des URL fixées (commit de `tessdata_fast` épinglé) avec une empreinte SHA-256 vérifiée. Ce n'est jamais automatique, ni en fond,
  ni au démarrage. `Privacy-Policy.md`, le site et `AGENTS.md` (« only reaches paired devices of the local network ») le disent.
- **Permissions** : `CAMERA` demandée au premier scan seulement ; l'import passe par le sélecteur du système (pas de permission de
  stockage).
- **Notes masquées** : un document masqué suit les règles des notes masquées des deux côtés (jamais listé hors de son écran, miniatures
  jamais gardées en mémoire sur le PC : `Thumbnails`, `keep = false`).
- **PC** : le PDF en clair et les images en clair ne vont qu'à `PrivateTemp`. Les tests n'ouvrent ni un vrai dialogue de fichiers, ni
  une autre application (`LocalFilePicker`, `LocalFileOpener` en faux). OpenCV natif ne s'extrait pas dans `/tmp` (comme SQLite natif
  dans le paquet, `desktop-bureau-paquet`).
- **Pixel 7 de test, branché au PC (D35)** : les agents l'utilisent pour les tests sans demander. Ils vérifient toujours
  `adb devices -l` et passent la série (`ANDROID_SERIAL=$PIXEL7_SERIAL` ou `adb -s`), et ils ne touchent jamais au Pixel 9a.
  - **Un seul agent à la fois sur le Pixel 7.** L'orchestrateur ne lance jamais en même temps deux sous-étapes qui s'en servent : une
    sous-étape qui ne s'en sert pas peut tourner en parallèle (dans son worktree), mais jamais deux qui s'en servent. Un agent qui
    trouve le téléphone occupé (installation ou tests d'un autre en cours) attend, il ne force pas.
  - Si l'écran est verrouillé (le Pixel 7 a un code) ou si une autorisation est demandée sur le téléphone, l'agent demande à
    l'utilisateur de faire le geste, puis reprend.
  - Pas de capture d'écran, d'enregistrement ni de dump d'interface du téléphone sans l'accord de l'utilisateur pour chaque capture :
    la vérification visuelle passe par Roborazzi, par les journaux `logcat` filtrés sur l'app, et par des listes numérotées données à
    l'utilisateur.
- **Documentation** : une page `docs/agent/documents-scan.md` (créée en 02, ajoutée à la table de `CLAUDE.md`), mise à jour par chaque
  sous-étape ; `AGENTS.md` décrit les nouveaux modules et le type.

## Phases

Ordre décidé (D21, D37) : le design, puis les fondations, puis les écrans. Le détail de chaque phase est dans les fichiers des
sous-étapes ; chaque puce des phases d'origine s'y retrouve.

| Phase                                                  | But                                                                                         | Sous-étapes                         |
| ------------------------------------------------------ | ------------------------------------------------------------------------------------------- | ----------------------------------- |
| P1 Design (artefact HTML, itérations avec l'utilisateur) | un design validé de chaque écran, app mobile et app PC, avant toute ligne d'interface     | 01                                  |
| P2 Intégration du code de FairScan (fondations du build) | Compose, dépendances, module d'images, ressources embarquées ; rien de visible            | 02, 03                              |
| P3 Modèle et bases (**critique**)                      | type `DOCUMENT`, pages, bases, recherche ; comportements qui dépendent du type              | 04 (`fable`), 05                    |
| P4 Synchronisation (**critique**)                      | format, fichiers des pages, fusion des pages, « OCR à refaire »                             | 06 (`fable`)                        |
| P5 Sauvegardes (**critique**)                          | documents entiers dans les sauvegardes des deux apps                                        | 07 (`fable`)                        |
| P6 Android : flux de scan                              | caméra, recadrage, revue, OCR, imports et partage                                           | 10, 11, 12, 13                      |
| P7 Android : onglet, éditeur et export                 | segment « Documents », éditeur, fabrication du PDF, export                                  | 08, 09, 14, 15                      |
| P8 Android : réglage des langues OCR                   | langues téléchargeables à la demande                                                        | 16                                  |
| P9 PC : documents, visionneuse, export, import         | menu, colonne, import, visionneuse, export (fabrication du PDF commune avec Android)        | 17, 14, 18                          |
| P10 PC : retravail des pages                           | recadrage et filtres sur le PC ; OpenCV natif dans le `.deb`                                | 03 (OpenCV du PC), 19               |
| P11 Crédits et documentation                           | crédits de FairScan, site, documentation des agents                                         | 20, 20b                             |
| P12 Essais de bout en bout                             | essais Pixel 7 ↔ PC et liste de vérifications finale                                        | 21                                  |
| Revue                                                  | revue complète sans contexte                                                                | 22                                  |

## Hors périmètre et évolutions possibles

- Scanner à plat ou multifonction sur le PC (SANE, `scanimage`) : plus tard (D23).
- OCR sur le PC (D13).
- Détection automatique par le modèle sur le PC (D10).
- Chiffrement des pièces jointes sur Android (D16).
- Suivi des nouvelles versions de FairScan (D19).
- Conversion entre note et document (D27), document dans un widget (D28).

## Risques

- **Versions du build** (compileSdk 36 de Commons contre lifecycle 2.11 et Compose récents) : montée à 37 dans Commons si nécessaire
  (D32), avec le risque de changer le comportement des autres apps à targetSdk 37.
- **Taille de l'APK** et bibliothèques natives, même en `arm64-v8a` seulement (D26).
- **Natifs `arm64` (LiteRT, Tesseract, OpenCV Android)** : ils ne se chargent pas sous Robolectric ; la logique se teste avec des faux,
  le reste par des tests instrumentés sur le Pixel 7.
- **Modèle des pages** (04) : toute la suite en dépend (fusion, synchro, sauvegardes, PDF, écrans).
- **Pixel 7 partagé** entre les sous-étapes : l'orchestrateur sérialise celles qui s'en servent (D35).
- **Volume synchronisé** : originaux et pages traitées, sur un partage de connexion lent (voir
  `archive/app-linux-synchro/07b-depannage-synchro-lente.md`).
- **Base 16** et limites connues de la synchro (voir Contexte).
- **Rendu identique Android / PC** des filtres et de la perspective (versions d'OpenCV différentes : 4.12 sur Android, 4.9 sur JVM).
- **Nombre d'arrêts** pour l'utilisateur (environ dix) : le chantier avance au rythme de ses vérifications.

## Reprise de l'orchestration (2026-11-28)

État pour reprendre avec `/orchestrateur archive/document-scanning/document-scanning.md` dans une nouvelle session :

- **Faites** : 01 à 20 (`done`). **En cours** : 21, deuxième passage fini (commits `fb43d8d2`, `bba1c6fc`) ; essais automatiques
  faits (`backup-e2e.sh` vert, `sync-e2e.sh --usb` 148/148, D15 passé après la correction de `SyncFormat.decode`). **À faire** : 22.
- **L'utilisateur fait la liste finale** de `21-essais-bout-en-bout.md` (« Liste de vérifications finale », 108 points). Données
  prêtes : `/tmp/notes-essai-21` (PC, appairé au Pixel 7), « Bail essai 09 » et fichiers dans `Download/essai-notes-21/` et
  `essai-notes-13/` sur le Pixel 7. Il répond par les numéros qui diffèrent.
- **À la réponse** : reprendre 21 (agent neuf `opus` / `high` si l'ancien n'est plus joignable ; tout est dans son fichier) avec ses
  résultats : relancer « Tout vérifier » (coupée faute de mémoire après la correction ; `./gradlew --stop` d'abord), lancer
  `DocumentScanInstrumentedTest#theCameraOfADocument` (l'utilisateur doit avoir rétabli l'accès à l'appareil photo du Pixel 7),
  oublier le PC d'essai sur le téléphone, corriger ce que la liste révèle (test rouge d'abord), documenter, 21 à `done`. Puis 22.
- **Question en attente** : Q1 de 20 (crédits D20 : écrans « À propos » et licences). Recommandation donnée : A, pas d'écran tant que
  les apps restent personnelles (la GPL v3 §5(d) et Apache 2.0 §4 ne s'appliquent qu'à une distribution) ; si l'app est un jour
  distribuée, ajouter « Crédits et licences » (option B). Corriger D20 dans la spec selon la réponse.
- **Q2 de 21** (non bloquante) : `scripts/backup-e2e.sh --reset-phone`, refusé à l'agent par le garde-fou (`pm clear`), à lancer par
  l'utilisateur s'il le souhaite.
- **Consignes de l'utilisateur en vigueur** : sous-agents autonomes, qui testent eux-mêmes (pas d'arrêt pour des vérifications à la
  main) ; réseau instable (câble) ; un sous-agent ne relance jamais une commande refusée par le garde-fou ; `ktfmtFormat` avant
  `git commit -- <chemins>` ; jamais `am instrument` sur une classe `UiTestBase` (21 a abîmé les données du Pixel 7 ainsi).
- **Pour 22** : la revue reprend aussi les « Points relevés en route » ci-dessus et les « Choix à vérifier » de chaque sous-étape,
  à présenter à l'utilisateur.
- **Demande de l'utilisateur (2026-11-28)** : à la fin, un nouveau document `.md` des **tests manuels qu'il doit faire**
  (`archive/document-scanning/tests-manuels.md`), autonome et ordonné : la liste « Ce qui reste à l'utilisateur » de 21b (téléphone,
  caméra, scan réel, design), la partie PC de la liste de 21 (points 62 à 96, sauf ce qu'une éventuelle boucle d'agents sur le PC aura
  couvert), la partie « les deux appareils » (97 à 107) non couverte par les scripts, les commandes `! …` pour lancer l'app PC d'essai
  et effacer les dossiers, et la façon de répondre (numéros qui diffèrent). À confier au sous-agent qui finit 21, après 20b.
- **Réponses de l'utilisateur (2026-11-30)** : copyright des crédits avec son pseudonyme « Klaver » (Q1 de 20b). **Le Pixel 7 était
  occupé par un agent d'une autre session : rien dessus sans l'accord de l'utilisateur**, il préviendra. Essais du PC (points 62 à 96) :
  une boucle d'agents comme 21b, **lancée seulement quand l'utilisateur le dit** (il ne doit pas se servir du laptop en même temps).
  `:desktop:checkArdoiseSources` rouge à cause des commits du design de Commons d'une autre session (`2be9c188d`, `c628f3c51`) : pas
  encore décidé qui les reporte sur le design du PC.
- **2026-12-03** : l'utilisateur a rebranché le Pixel 7 et le rend aux agents du chantier (tous les droits, comme avant). La boucle
  du PC attend toujours son signal.
- **2026-12-04** : boucles 21b (A1 à A21), 21c (P1 à P5, points 62 à 107) et 21d (écarts MA et MP) convergées, passées à `done`.
  Quatrième passage de 21 : « Tout vérifier » sur le dernier commit (résultats dans le fichier de 21) et
  [`tests-manuels.md`](tests-manuels.md). **À la réponse de l'utilisateur** : corriger ce que ses tests révèlent (test rouge d'abord),
  appliquer ses réponses aux questions, 21 à `done`, puis 22.

## Reprise de l'orchestration (2026-12-04, remplace la précédente)

Pour reprendre : `/orchestrateur archive/document-scanning/document-scanning.md`, dans une nouvelle session. État au commit `b591acef` :

- **Faites** : 01 à 20, 20b (crédits et licences, copyright « Klaver »), 21b (boucle d'essais Android par les agents : A1 à A21),
  21c (boucle d'essais du PC : P1 à P5, points 62 à 107), 21d (conformité à la maquette : écarts MA et MP corrigés et vérifiés, sauf
  ceux en question). « Tout vérifier » vert au commit `3b356d3b`, sauf `:desktop:checkArdoiseSources` (Q14 ci-dessous).
- **21 reste `ongoing`** : il attend les tests manuels de l'utilisateur et ses réponses, tout est dans
  **`archive/document-scanning/tests-manuels.md`** (29 points : téléphone 13, PC 8, les deux appareils 6, design 2 ; 17 questions Q1 à
  Q17). L'utilisateur répond par les numéros de points qui diffèrent et par ses réponses aux questions.
- **À la réponse de l'utilisateur** :
  1. ajouter ses retours comme anomalies (Android dans 21b, PC dans 21c, numérotées à la suite : A22…, P6…) et ses réponses aux
     questions dans les fichiers concernés (21b, 21c, 21d-ecarts-*, 20b) ;
  2. boucle comme 21b / 21c : tour de correction `opus` / `high` (test rouge d'abord), puis tour d'essai `sonnet` / `high`, jusqu'à ce
     qu'un tour d'essai ne trouve plus rien ; Android et PC peuvent tourner en parallèle (fichiers disjoints, voir les règles ci-dessous) ;
  3. « Tout vérifier » vert ; 21 à `done` ; puis **22 Revue finale** (`opus` / `high`), qui reprend aussi les « Points relevés en
     route », les « Choix à vérifier » de chaque sous-étape et les défauts relevés en 21 (message des notes masquées vides du PC et page
     `hidden-notes.mdx` du site qui oublient les documents ; tests instables `MainModelSettingsTest`, `DocumentTabTest` ; fuite mémoire
     des éditeurs sous Robolectric ; barre « Ajout des fichiers » des pièces jointes du PC ; document restauré sous une autre identité
     après une suppression définitive, point 107).
- **Règles apprises en route, à garder dans les prompts des sous-agents** :
  - Pixel 7 de test (`ANDROID_SERIAL=$PIXEL7_SERIAL`) : tous les droits aux agents (captures, `uiautomator`, `input`, caméra), code de
    l'écran donné dans le prompt seulement (jamais dans le dépôt) ; un seul agent à la fois dessus ; jamais le Pixel 9a ; jamais
    `pm clear` ; jamais `am instrument` sur une classe `UiTestBase` ; ne pas se servir du mode root d'adbd ; n'importer que des fichiers
    d'essai (une capture personnelle a été importée par erreur une fois) ; remettre le téléphone en état (mode avion coupé, Wi-Fi).
    Demander à l'utilisateur s'il est libre : une autre session s'en sert parfois.
  - PC : **« ne fais que des captures de l'app, ne regarde jamais le reste de l'écran »** (`--capture` / `:desktop:captureWindow`
    seulement) ; dossiers d'essai neufs `--trial`, port 47231 ; demander à l'utilisateur avant une boucle qui lance des fenêtres (il ne
    doit pas se servir du laptop en même temps).
  - Agents en parallèle : **jamais `./gradlew --stop`** (il tue les builds des autres et ceux d'autres sessions) ; commits en nommant les
    chemins, `ktfmtFormat` avant ; dans un fichier partagé (`strings.xml`, `documents-scan.md`), ne committer que ses lignes.
  - Réseau Wi-Fi instable : `ping`, puis le câble (`--usb`, `NOTES_E2E_PORT=47231`) ; la mesure des 20 pages en Wi-Fi reste à refaire
    sur un réseau sain (point 27 de `tests-manuels.md`) ; **faite le 2026-12-06** : 68,0 s du téléphone vers le PC (création comprise), 36,6 s du PC vers le téléphone.
  - Un point d'avancement à l'utilisateur à chaque fin de sous-agent.
  - Agents en parallèle et hook pre-commit : le hook reformate et **réindexe le fichier `.kt` entier** ; un `git add -p` peut donc
    emporter les lignes de l'autre agent dans le même fichier (vu en 21f). Vérifier `git show --stat` et le diff après le commit.
  - `tests-manuels.md` : l'utilisateur répond sous chaque point (`> OK`…). Un nouveau point s'ajoute **après la dernière réponse** de
    la section, jamais entre un point et sa réponse ; ne modifier ni déplacer aucune ligne `>` ; lire tout le document avant (vu en
    21g : un point inséré avant le `> OK` du point précédent).
  - Mémoire juste (30 Go, deux builds tués en 21e) : `--max-workers=2`, tests ciblés pendant les lots, « Tout vérifier » groupe par
    groupe à la fin (`scratchpad/tout-verifier.sh`).
  - Boucles d'attente des sous-agents : `until ! pgrep -f "<motif>"` se trouve lui-même et ne finit jamais ; six boucles de ce genre
    ont tourné 8 h et ont été arrêtées le 2026-12-04. Préférer attendre la fin d'une commande lancée en arrière-plan.

## Reprise de l'orchestration (2026-12-10, la plus récente)

Pour reprendre : `/orchestrateur archive/document-scanning/document-scanning.md`, dans une nouvelle session. Les règles de la reprise du
2026-12-04 (ci-dessus, « Règles apprises en route ») valent toujours. État :

- **Faites** : 01 à 22 (`done`), dont 21 (liste finale faite par l'utilisateur, neuf passages), 21b à 21g, et la revue 22
  (`22-rapport-revue.md`, contre-vérifiée par `22-verification.md` : 26 points confirmés, 0 bloquant).
- **22b `ongoing`** (corrections des 26 points, [22b](document-scanning/22b-corrections-revue.md)) : lots L1 (Android), L2 (PC et
  commun) et L3 (documentation : politique de confidentialité, site, spec, statuts, `design.md`, `choix-a-valider.md`) faits ; le
  lot **L4** (essais de bout en bout : `sync-e2e.sh` et `backup-e2e.sh --reset-phone` complets, mise à jour réelle depuis la
  version du Pixel 9a sur le Pixel 7, `DocumentReworkInstrumentedTest` rouge) reste à finir, puis « Tout vérifier » vert groupe par
  groupe, 22b à `done`.
- **Ensuite** : archivage de `archive/document-scanning` dans `archive/` (spec, sous-étapes, `design/`, `tests-manuels.md`,
  `choix-a-valider.md`), liens des pages de `docs/agent/` et d'`AGENTS.md` à corriger dans le même commit, et **Q17** : l'adresse du
  code source à remplir dans `Credits.SOURCE_URL` avant de publier.
- **Décisions de l'utilisateur de la revue** : 16.5 → A (le texte, pas le code : le téléchargement d'une langue continue tant que
  l'écran est ouvert) ; migrations d'Android avant la version 15 retirées (minimum = la version du Pixel 9a, base 15, voir D33 mis à
  jour) ; tout le reste de la revue est à corriger.
