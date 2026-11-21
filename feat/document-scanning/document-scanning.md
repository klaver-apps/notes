# Documents et scan

Un troisième type de note, **Document**, pour scanner des papiers avec le téléphone, importer des images ou des PDF, les ranger
comme des notes (labels, archive, corbeille, notes masquées, rappels, recherche), les synchroniser avec l'app PC et les exporter en
PDF. Le scan reprend le code de [FairScan](https://github.com/pynicolas/FairScan) (GPLv3, comme Notes), crédité, puis amélioré :
l'interface est refaite dans une phase de design dédiée.

Spec issue de l'interview du 2026-11-21. Aucun code écrit à ce stade. La découpe en sous-étapes se fera avec
`/diviser-taches feat/document-scanning/document-scanning.md` (dossier frère `feat/document-scanning/document-scanning/`), la
réalisation avec `/orchestrateur`, dans d'autres sessions.

## Décisions de l'utilisateur

Ces décisions sont prises : un agent ne les remet pas en cause sans demander.

| #   | Sujet                    | Décision                                                                                                                                                                                                                                                                                       |
| --- | ------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D1  | Modèle                   | Un document est une **note de type `DOCUMENT`** (troisième valeur de `Type` sur Android et de `NoteType` dans `:shared`), avec tout ce qu'a une note : titre, labels, couleur, épinglage, archive, corbeille, notes masquées, rappels, recherche.                                               |
| D2  | Contenu                  | Titre, **corps de texte** (mis en forme comme une note), **pages**.                                                                                                                                                                                                                            |
| D3  | Stockage d'une page      | Pour chaque page scannée : la **photo d'origine**, la **page traitée** et ses réglages (quadrilatère, rotation, mode de couleur…), le **texte OCR**. Le PDF n'est **pas stocké** : il est fabriqué à l'export ou à l'ouverture.                                                                 |
| D4  | PDF importé              | Gardé **tel quel** (octets d'origine, texte et liens compris). On peut y ajouter des pages scannées : l'export produit alors un PDF fusionné.                                                                                                                                                  |
| D5  | Navigation Android       | Troisième segment **« Documents »**, à droite de « Notes » et « Listes », dans le sélecteur de la vue d'ensemble (`overview_tabs.xml`, `MaterialButtonToggleGroup`, préférences `overviewTab` / `hiddenOverviewTab`). Il n'y a pas de menu latéral sur Android.                                |
| D6  | Navigation PC            | Entrée « Documents » dans le menu de gauche (`NavigationMenu`), après « Listes ».                                                                                                                                                                                                              |
| D7  | Sources                  | Appareil photo, images de la galerie, PDF existants, **partage vers l'app** (intent `SEND` / `SEND_MULTIPLE` d'images et de PDF), **import sur le PC** (images, PDF).                                                                                                                         |
| D8  | Export Android           | Partager, enregistrer dans un dossier (SAF), ouvrir avec une autre app, exporter les pages en images (JPEG).                                                                                                                                                                                   |
| D9  | PC                       | **Visionneuse dans l'app par défaut** (un onglet de l'éditeur : pages, texte, labels), bouton « Ouvrir avec l'app par défaut » (PDF fabriqué dans `PrivateTemp`, puis `xdg-open`), exporter le PDF, **retravailler les pages** (ordre, suppression, rotation, filtres, recadrage à la main). |
| D10 | Traitement sur PC        | Recadrage **manuel** et filtres avec le module de traitement d'images commun (OpenCV sur JVM). Pas de détection automatique par le modèle TFLite sur le PC : il propose un quadrilatère (image entière, ou détection OpenCV classique) à ajuster.                                             |
| D11 | OCR                      | Tesseract, **sur Android seulement**. Le texte reconnu est gardé avec la page, **synchronisé**, utilisé par la **recherche** de l'app sur les deux appareils et comme **couche de texte** du PDF exporté.                                                                                    |
| D12 | Langues OCR              | Français et anglais **embarqués** dans l'APK. Un **réglage Android permet de télécharger d'autres langues** (modèles `tessdata_fast`, comme FairScan) : l'app a déjà la permission réseau (synchro locale), le téléchargement se fait seulement à la demande de l'utilisateur.              |
| D13 | OCR sur PC               | Aucun. Voir D25 pour une page retravaillée sur le PC.                                                                                                                                                                                                                                          |
| D14 | Synchro                  | Originaux **et** pages traitées synchronisés (fichiers par empreinte, comme les pièces jointes).                                                                                                                                                                                                |
| D15 | Compatibilité            | Le format d'échange monte avec **`READABLE_SINCE`** : un appareil qui n'est pas à jour refuse la session avec un message « mettez à jour l'app » ; rien ne se perd. L'utilisateur met à jour les deux apps.                                                                                    |
| D16 | Sécurité Android         | Fichiers des documents stockés **comme les pièces jointes actuelles** (`filesDir/attachments`, ou le dossier public si l'utilisateur l'a choisi). Pas de chiffrement en plus. Sur le PC, chiffrés comme toutes les pièces jointes (`AttachmentStore`).                                       |
| D17 | Sauvegardes              | Documents **inclus en entier**, originaux et texte OCR compris, dans le format de Notes Android, lu et écrit par les deux apps.                                                                                                                                                                 |
| D18 | Interface du scan        | En **Compose** dans `:android`, pour les seuls écrans des documents et du scan, habillés en Ardoise avec le thème et les composants Compose de Commons (`commons/…/compose/theme`, `compose/components/ardoise`). Le reste de l'app reste en Views.                                          |
| D19 | Code de FairScan         | **Copié une fois** dans de nouveaux modules, sans suivi de l'amont : le traitement d'images (`imageprocessing`, JVM pur) devient un module commun à Android et au PC, les écrans vont dans `:android`. Départ : FairScan v2.4.0, commit `1f0fce5` (2026-11-18), noté dans les crédits.        |
| D20 | Crédits                  | En-têtes de copyright FairScan gardés dans chaque fichier repris ; écrans « À propos » et licences (Android et PC) ; `README.md` et `CONTRIBUTORS.md` ; page Documents du site Docusaurus.                                                                                                     |
| D21 | Ordre                    | **Le design d'abord** (phase P1), avant toute intégration, pour ne pas intégrer une interface qu'on jettera.                                                                                                                                                                                    |
| D22 | Design                   | L'agent de la phase de design fait un **artefact HTML avec plusieurs designs différents** de chaque écran, pour itérer avec l'utilisateur jusqu'au design voulu. La carte d'un document dans les listes est décidée là.                                                                       |
| D23 | Scanner à plat sur PC    | **Plus tard** : noté dans « Évolutions possibles », pas planifié.                                                                                                                                                                                                                              |

### Réponses aux questions ouvertes (2026-11-21)

Les questions ouvertes de la première version de la spec ont reçu une réponse : les agents sont autonomes sur ces points.

| #   | Phase  | Sujet                     | Décision                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| --- | ------ | ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D24 | P4     | Conflits sur les pages    | L'agent du protocole **choisit lui-même** la meilleure fusion des pages (ajouts, suppressions, ordre, réglages d'une page changés des deux côtés) et la documente. Il suit les règles de la fusion actuelle : rien ne se perd en silence, le même résultat quel que soit l'ordre d'arrivée, et `SyncSessionSimulationTest` reste vert avec des documents.                                                                                                                                 |
| D25 | P4, P6 | OCR d'une page du PC      | Une page recadrée ou filtrée sur le PC garde son ancien texte (la recherche continue de la trouver) et est marquée **« OCR à refaire »**. Le téléphone refait l'OCR quand il la reçoit, en fond, **sans notification ni service de premier plan** (même règle que `SyncManager`), puis renvoie le texte par la synchro. Si la page a encore changé pendant l'OCR (son empreinte n'est plus la même), le résultat est jeté et la page reste à refaire.                                 |
| D26 | P2     | Taille de l'APK           | APK **`arm64-v8a` seulement** (`abiFilters`). Robolectric et les tests JVM ne sont pas touchés ; l'émulateur x86_64 n'est plus pris en charge (à dire dans `docs/agent/`).                                                                                                                                                                                                                                                                                                                 |
| D27 | P3     | Conversion                | **Aucune** conversion entre note et document, dans aucun sens. Les menus « Convertir » ne proposent pas le type Document.                                                                                                                                                                                                                                                                                                                                                                  |
| D28 | P3     | Widgets                   | Les widgets Android **ne proposent pas de document**. Un document ne peut pas être choisi, et un widget existant ne pointe jamais vers un document.                                                                                                                                                                                                                                                                                                                                         |
| D29 | P3, P9 | Exports de notes          | Pour un document, les exports TXT, Markdown, HTML et JSON des deux apps contiennent le **titre, le corps et le texte OCR** des pages, et **le PDF du document à côté** (dans le dossier choisi, ou dans l'archive quand l'export en fait une).                                                                                                                                                                                                                                              |
| D30 | P2     | Modèle TFLite et langues  | Le modèle de segmentation (release `v1.2.0` de `pynicolas/fairscan-segmentation-model`) est **téléchargé au build, gardé en cache et contrôlé par une empreinte SHA-256** : le réseau ne sert qu'au premier build, et le dépôt ne contient aucun binaire. Même chose pour les langues embarquées `fra` et `eng` (`tessdata_fast`, commit épinglé). L'agent vérifie et note la licence du modèle.                                                                                       |
| D31 | P6, P7 | Qualité des pages         | Les pages sont gardées en **haute qualité fixe** : la page traitée en `HIGH` de FairScan, et l'original dans le JPEG d'origine de la caméra (ou l'image importée telle quelle). À l'**export**, on choisit Basse, Équilibrée ou Haute, avec une valeur par défaut dans les réglages (Android et PC).                                                                                                                                                                                       |
| D32 | P2     | SDK                       | **Seulement si les dépendances l'exigent**, l'agent monte **compileSdk et targetSdk à 37** dans Commons (version catalog `commonsLibs`), dans un commit à part sur `klaver`. Il relit les changements de comportement de l'API 37 pour Notes (permissions, réseau local, arrière-plan), et les autres apps de `~/projects/android-apps` qui dépendent de Commons doivent toujours compiler. Sinon, rien ne change.                                                                          |
| D33 | P3     | Base Room 16              | **L'agent s'arrête et demande à l'utilisateur** avant de créer la version 16 de la base Room. `AGENTS.md` dit en effet qu'on a décidé de ne pas faire de version 16, à cause des limites connues de la synchro (`SyncKnownLimitsTest`). Il lui présente les choix possibles : une version 16 pour les documents seulement, ou une version 16 qui lève aussi ces limites, ou une autre solution. Il attend la réponse. C'est le **seul arrêt prévu** en dehors du design (P1) et des vérifications à la main. |
| D34 | P2–P10 | Composants dans Commons   | Un composant Compose (ou une ressource) qui manque à Commons, l'agent **l'ajoute lui-même** sur `klaver`, dans des commits à part, avec les samples à jour, sans casser les autres apps.                                                                                                                                                                                                                                                                                                    |
| D35 | toutes | Pixel 7 de test           | Le **Pixel 7 de test est branché au PC** (`ANDROID_SERIAL=$PIXEL7_SERIAL`). Les agents s'en servent **sans demander** pour installer l'app debug, lancer les tests instrumentés et les essais de bout en bout (`sync-e2e.sh`, `backup-e2e.sh`). **Un seul agent à la fois sur le Pixel 7** (voir « Règles du chantier »).                                                                                                                                                                 |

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

### Notes

- Le type d'une note : `Type` (Android, `data/model/Type.kt`, environ 40 usages de `Type.LIST`) et `NoteType` (`:shared`, environ 50
  usages de `NoteType.LIST` côté PC et `:shared`). Chaque `when` sur le type est à revoir.
- Pièces jointes : Android `filesDir/attachments` (`IOExtensions.kt`), sous-dossiers `Images/`, `Files/`, `Audios/`, empreintes
  `AttachmentHash` ; PC `AttachmentStore` (chiffré), copies en clair dans `PrivateTemp` seulement ; synchro des fichiers par empreinte,
  par morceaux de 256 Kio, reprise d'un fichier interrompu.
- Base Android : Room version 15. `AGENTS.md` note une décision « pas de version 16 de la base » liée aux limites connues de la synchro
  (`SyncKnownLimitsTest`). Ce chantier demandera sans doute une version 16 : l'agent de la P3 relit cette décision et ses
  conséquences, puis **s'arrête et demande à l'utilisateur** (D33).
- Base du PC : schéma 3 (`desktop/schemas/`), migrations dans `Schema.MIGRATIONS`, écritures par `NotesWriter` seulement.
- Format d'échange : `SyncFormat` (`VERSION = 2`, `READABLE_SINCE = 1`).
- Compose sur Android : Commons (`klaver`) fournit un thème et des composants Ardoise en Compose (`commons/src/main/kotlin/com/klaver/commons/compose/`).
  Un composant qui manque se fait dans Commons (commit à part sur `klaver`), jamais une copie dans Notes.

## Règles du chantier

En plus de `CLAUDE.md` et `AGENTS.md` :

- **Un bug, d'abord un test rouge**, y compris pour les défauts de FairScan trouvés en route.
- **Comportement des deux côtés** : ce que les deux apps font (modèle, fusion, format, recherche, fabrication du PDF, filtres) est dans le
  code commun ou porté avec ses tests, et testé des deux côtés.
- **Rien de FairScan qui contourne Notes** : pas de DataStore à part (préférences par `NotesPreferences`, réglages du PC par
  `SettingsStore`), pas de dossier de fichiers à part (les fichiers des documents sont des pièces jointes de Notes), pas d'écriture en
  base hors des chemins prévus (`SyncDao`, `NotesWriter`, `AndroidSyncStore`).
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
- **Documentation** : une page `docs/agent/documents-scan.md` (ajoutée à la table de `CLAUDE.md`), mise à jour au fil des phases ;
  `AGENTS.md` décrit les nouveaux modules et le type.

## Phases

Ordre décidé (D21) : le design, puis les fondations, puis les écrans. Chaque phase se termine sur un build et des tests verts des
modules touchés. Les phases marquées **critique** reviennent à `fable` (règle de `diviser-taches`).

### P1 Design (artefact HTML, itérations avec l'utilisateur)

But : un design validé de chaque écran avant d'écrire une ligne d'interface.

- Lire les écrans de FairScan (code de `app/src/main/java/org/fairscan/app/ui/screens/`, captures de `metadata/en-US/images/`), les
  écrans de Notes concernés (vue d'ensemble Android et son sélecteur, éditeur de note, menu de gauche, colonne et onglets du PC :
  `archive/design/app-linux/maquette.html`) et les tokens d'Ardoise de Commons.
- Faire **un artefact HTML** avec, pour chaque écran, **plusieurs designs différents** (deux à quatre), côte à côte, aux tokens
  d'Ardoise, en clair et en sombre, à la largeur d'un téléphone pour Android :
  1. le sélecteur Notes | Listes | Documents et la **carte** d'un document (vignette, nombre de pages, labels…) dans la grille ;
  2. le flux de scan : caméra (détection, déclenchement, compteur de pages), recadrage avec loupe, revue des pages (ordre, rotation,
     mode de couleur, suppression, ajout) ;
  3. l'éditeur de document : titre, texte, pages, ajout de pages (caméra, galerie, PDF), menu d'export (D8) ;
  4. le réglage des langues OCR (embarquées, téléchargeables, taille, progression, suppression) ;
  5. le PC : entrée du menu, carte, visionneuse dans l'onglet de l'éditeur, retravail d'une page (recadrage, filtres), import ;
  6. les états : document vide, PDF importé, page en cours de traitement, OCR en cours, document masqué, erreur (caméra refusée,
     langue non téléchargée).
- Itérer avec l'utilisateur (commentaires sur l'artefact, nouvelles versions publiées à la même URL) jusqu'à sa validation.
- Livrable : `feat/document-scanning/design/` avec la maquette retenue (`maquette.html`), une page `design.md` des choix (écran par
  écran, avec ce qui a été écarté et pourquoi) et le lien de l'artefact. Les phases d'interface suivantes s'y conforment.

### P2 Intégration du code de FairScan (fondations du build)

- Nouveau module JVM commun (nom à choisir, par exemple `:scan-core`) avec le contenu d'`imageprocessing` et ses tests, utilisé par
  `:android` (OpenCV Android) et `:desktop` (OpenCV JVM). Il a les règles de `:shared` : pas d'Android, pas de PC. Peut-il être dans
  `:shared/jvmCommonMain` plutôt que dans un module à part ? À trancher selon le poids d'OpenCV pour `:shared`.
- Compose activé dans `:android` (plugin et dépendances), thème Ardoise Compose de Commons branché, écran vide de démonstration testé
  par Roborazzi en clair et en sombre.
- Dépendances de FairScan ajoutées au catalogue et accordées avec celles de Notes et Commons (CameraX, LiteRT, OpenCV, PDFBox,
  Tesseract, `reorderable`, `zoomable`). L'écart de compileSdk et de lifecycle (voir Contexte) se règle ici : SDK 37 dans Commons
  seulement si c'est nécessaire (D32).
- Modèle TFLite et langues `fra` + `eng` embarquées (`tessdata_fast`, licence Apache 2.0), téléchargés au build avec cache et
  SHA-256 (D30).
- APK `arm64-v8a` seulement (D26) : mesurer la taille avant et après, et la noter.
- En-têtes de copyright de FairScan gardés, commit de départ noté (D19, D20). `ktfmt` s'applique aux fichiers repris.
- Rien de visible pour l'utilisateur à la fin de la phase : le build, les tests des trois modules et les tests repris de FairScan sont
  verts.

### P3 Modèle et bases (**critique**)

- `Type.DOCUMENT` et `NoteType.DOCUMENT`. Modèle des pages dans `BaseNote` et `Note` (`:shared`) et leurs conversions : identité
  stable de chaque page (nécessaire à la fusion, D24), fichier d'origine et fichier traité (pièces jointes par empreinte), réglages
  du traitement, texte OCR et marque « OCR à refaire » (D25), page d'un PDF importé (D4 : le fichier PDF d'origine gardé à l'identique, ses pages référencées dans l'ordre du document).
  Le sous-agent conçoit le modèle et le documente.
- Migration Room (version 16 probable : **arrêt et question à l'utilisateur avant de la créer**, D33), triggers de `SyncTracking`, `AttachmentHash`,
  schéma exporté ; migration du schéma du PC (`Schema.MIGRATIONS`, `desktop/schemas/4.sql`). Tests de migration, base chiffrée
  comprise.
- Recherche : le texte OCR compte dans la recherche des deux apps.
- Tout ce qui fait un `when` sur le type, des deux côtés : fusion (`mergeNote`), corbeille et suppression des fichiers, doublons
  (`DuplicateNotes`), notes masquées, rappels, widgets (aucun document, D28), exports (texte, OCR et PDF à côté, D29 : le PDF
  lui-même vient en P7 et P9), conversion (aucune, D27).

### P4 Synchronisation (**critique**)

- Format d'échange : `VERSION` et `READABLE_SINCE` augmentés (D15) ; message « mettez à jour l'app » sur les deux écrans
  « Appareils » quand l'autre appareil est trop ancien ou trop récent ; anciennes versions toujours lues.
- Fichiers des pages (originaux et traités, D14) par empreinte, avec reprise. Mesurer le temps d'une synchro d'un document de 20 pages
  en Wi-Fi.
- Fusion des pages : choisie, réalisée et documentée par l'agent (D24).
- Marque « OCR à refaire » (D25) transportée et fusionnée ; le texte refait par le téléphone revient au PC.
- `SyncSessionSimulationTest` vert, avec des documents dans les simulations ; `SyncKnownLimitsTest` relu ; `scripts/sync-e2e.sh`
  étendu aux documents (Pixel 7 ↔ PC).

### P5 Sauvegardes (**critique**)

- Documents dans les sauvegardes d'Android et du PC (D17) : base Room 16 lue et écrite par `AndroidDatabase`, fichiers des pages dans
  l'archive (nouveau sous-dossier ou existant, au choix du sous-agent, compatible dans les deux sens).
- Restauration qui ajoute sans jamais remplacer, comme aujourd'hui ; deux sauvegardes de référence enregistrées de nouveau
  (`DesktopBackupCompatibilityTest`, `AndroidBackupFixtureTest`, `NOTES_RECORD_FIXTURES=1`) ; `scripts/backup-e2e.sh` étendu.
- Les langues OCR téléchargées ne vont pas dans les sauvegardes (elles se retéléchargent).

### P6 Android : flux de scan

- Écrans de scan en Compose selon le design de P1 : caméra (CameraX, segmentation, stabilisation), recadrage avec loupe, revue des
  pages (ordre, rotation, mode de couleur, suppression, ajout). Code de FairScan repris et adapté, pas réécrit sans raison.
- OCR après traitement, hors du fil principal, annulable ; le document est utilisable avant la fin de l'OCR.
- OCR refait en fond pour les pages marquées « à refaire » par le PC (D25) : tâche WorkManager ou à l'ouverture de l'app, sans
  notification ni service de premier plan ; résultat jeté si la page a changé entre-temps.
- Pages gardées en haute qualité fixe (D31).
- Import d'images de la galerie (même traitement que la caméra) et de PDF (gardés tels quels), partage vers l'app (D7).
- Reprise d'un scan interrompu (FairScan `ResumeScanScreen`) : à garder ou non, à voir avec le design.
- Tests unitaires de la logique, Roborazzi des écrans, essai sur le Pixel 7 avec une liste de vérifications pour l'utilisateur.

### P7 Android : onglet, éditeur et export

- Segment « Documents » (D5), préférences `overviewTab` / `hiddenOverviewTab` étendues, grille et cartes selon le design, recherche,
  écran des notes masquées.
- Éditeur de document : titre, texte (mise en forme de l'éditeur de note), pages, labels, couleur, rappels, archive, corbeille,
  masquage, enregistrement qui fusionne comme `NoteModel.write` (une version reçue de l'autre appareil se montre aussitôt).
- Fabrication du PDF : pages scannées avec leur couche de texte OCR, pages des PDF importés reprises à l'identique, ordre du document.
  Export (D8) : partager, enregistrer (SAF), ouvrir avec, pages en JPEG, avec le choix de la qualité et sa valeur par défaut dans
  les réglages (D31). PDF à côté dans les exports de notes (D29). Fichiers temporaires effacés après usage.
- Tests (fabrication du PDF : nombre de pages, ordre, texte cherchable), Roborazzi, essai sur le Pixel 7.

### P8 Android : réglage des langues OCR

- Section des réglages (D12) : langues embarquées (`fra`, `eng`, non supprimables), liste des langues téléchargeables (nom, taille),
  téléchargement avec progression et annulation, suppression, choix des langues utilisées pour l'OCR.
- Téléchargement selon les règles du chantier (HTTPS, URL d'un commit épinglé, SHA-256 vérifié, à la demande seulement) ; tests avec un
  faux serveur, jamais le vrai réseau dans les tests.
- `Privacy-Policy.md` et le site : ce qui part sur le réseau (une requête à GitHub, donc l'adresse IP), quand, et que rien d'autre ne
  sort.

### P9 PC : documents, visionneuse, export, import

- Entrée « Documents » du menu (D6), colonne et cartes selon le design, recherche (texte OCR compris), notes masquées.
- Visionneuse dans un onglet de l'éditeur (D9) : pages (miniatures, pleine page), titre, texte, labels ; état dans un modèle testé
  sans interface, comme `NoteEditorState`. Affichage des pages des PDF importés (rendu par Apache PDFBox ou autre, au choix de
  l'agent).
- Fabrication du PDF sur le PC, **même résultat** qu'Android (code commun si possible, sinon tests qui comparent) ; « Ouvrir avec l'app
  par défaut » (`PrivateTemp`, `LocalFileOpener`), « Exporter en PDF » (`LocalFilePicker`), avec le choix de la qualité (D31). PDF
  à côté dans les exports de notes du PC (D29).
- Import d'images et de PDF (D7), glisser-déposer compris.
- Chaînes du PC dans `android/src/main/res/values*/strings.xml` (clés `desktop_*`), dates et nombres par `SystemFormats`.

### P10 PC : retravail des pages

- Ordre, suppression, rotation, mode de couleur, recadrage manuel avec loupe sur la photo d'origine (D10), avec le module commun de P2.
  Une page recadrée ou filtrée garde son texte et est marquée « OCR à refaire » (D25).
- Résultat identique à Android pour les mêmes réglages (tests sur des images de référence des deux côtés).
- OpenCV natif embarqué dans le `.deb` (`:desktop:packageDebian`), chargé hors de `/tmp`. L'installation du paquet reste à
  l'utilisateur.

### P11 Crédits et documentation

- Crédits (D20) : écrans « À propos » et licences d'Android et du PC, `README.md`, `CONTRIBUTORS.md`, site.
- Site Docusaurus : page Documents (scan, import, export, synchro, langues OCR), pages de l'app Linux concernées ; `npm run build`
  dans `documentation/`.
- `docs/agent/documents-scan.md` complète, `AGENTS.md` (modules, type, réseau), table de `CLAUDE.md`.

### P12 Essais de bout en bout

- `scripts/sync-e2e.sh` et `scripts/backup-e2e.sh` avec des documents (Pixel 7 ↔ PC).
- Liste de vérifications numérotée pour l'utilisateur : scanner un vrai document de plusieurs pages, OCR et recherche des deux côtés,
  export et ouverture du PDF, retravail sur le PC et retour sur le téléphone, document masqué, sauvegarde et restauration, ancienne
  version de l'autre app qui refuse la session.

La revue finale sans contexte (`opus`) est ajoutée par `/diviser-taches` en dernière sous-étape.

## Hors périmètre et évolutions possibles

- Scanner à plat ou multifonction sur le PC (SANE, `scanimage`) : plus tard (D23).
- OCR sur le PC (D13).
- Détection automatique par le modèle sur le PC (D10).
- Chiffrement des pièces jointes sur Android (D16).
- Suivi des nouvelles versions de FairScan (D19).

## Risques

- **Versions du build** (compileSdk 36 de Commons contre lifecycle 2.11 et Compose récents) : montée à 37 dans Commons si nécessaire
  (D32), avec le risque de changer le comportement des autres apps à targetSdk 37.
- **Taille de l'APK** et bibliothèques natives, même en `arm64-v8a` seulement (D26).
- **Pixel 7 partagé** entre les sous-étapes : l'orchestrateur sérialise celles qui s'en servent (D35).
- **Volume synchronisé** : originaux et pages traitées, sur un partage de connexion lent (voir `07b-depannage-synchro-lente.md`).
- **Base 16** et limites connues de la synchro (voir Contexte).
- **Rendu identique Android / PC** des filtres et de la perspective (versions d'OpenCV différentes : 4.12 sur Android, 4.9 sur JVM).
