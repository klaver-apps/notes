# Documents et scan

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Chantier en cours : un troisième type de note, **Document** (scan au téléphone, import d'images et de PDF, export PDF), qui reprend
le code de [FairScan](https://github.com/pynicolas/FairScan) v2.4.0 (commit `1f0fce5`). Spec, décisions (D1 à D37) et une page par
sous-étape : `archive/document-scanning/document-scanning.md` et `archive/document-scanning/document-scanning/`. Chaque sous-étape met
cette page à jour.

La page suit l'ordre des sous-étapes, pas celui des sujets : build et module d'images (02, 03), modèle (04), écrans d'Android
(08 à 16), synchro (06) et sauvegardes (07), PC (17 à 19), comportements par type (05, tableau de fin), crédits (20). Pour un
sujet : le tableau « État » dit quelle sous-étape l'a fait, sa section dit le code, les choix, les tests et les commandes.

## État

| Sous-étape | Ce qui existe                                                                                                       |
| ---------- | ------------------------------------------------------------------------------------------------------------------- |
| 02 Build   | Compose et thème commun de Commons dans `:android`, dépendances de FairScan au catalogue, modèle TFLite et langues `fra` / `eng` téléchargés au build, APK `arm64-v8a` seulement. Rien de visible pour l'utilisateur. |
| 03 Images  | Module `:scan-core` (traitement d'images de FairScan, JVM pur, ses tests), OpenCV Android 4.12.0 dans `:android`, OpenCV JVM 4.9.0 dans `:desktop`, chargé sur le PC depuis un fichier (jamais `/tmp`) et mis dans le `.deb`. Rien de visible pour l'utilisateur. |
| 04 Modèle  | Type `DOCUMENT` et modèle des pages (`NotePage` de `:shared`) sur les deux apps, base Room 16 (pages, index du texte, repères de synchro), schéma 4 du PC, recherche dans le texte des pages, API `DocumentPages`. Rien de visible pour l'utilisateur : aucun écran ne crée de document. |
| 05 Types   | Ce que fait un document à chaque endroit qui dépend du type : exports texte avec le texte des pages (D29), pas de PDF de note, import JSON en note, pas de « Convertir » (D27), pas de widget (D28), doublons, copie trouvée par son texte, rappels, notes masquées. Rien de visible tant qu'aucun écran ne crée de document. |
| 06 Synchro | Les documents se synchronisent entre le téléphone et le PC : format d'échange 3 puis 4 (lisible depuis 3 : une app d'avant refuse la session, « mettez à jour » sur les deux écrans « Appareils » : « Synchronisation arrêtée » et un bandeau `warning`, « À mettre à jour » dans le menu du PC, C4 de 21e), fichiers des pages par empreinte, pages fusionnées (une page retravaillée des deux côtés : la plus récente, C1 de 21e), « OCR à refaire » et texte relu. Rien de visible tant qu'aucun écran ne crée de document. |
| 07 Sauvegardes | Les sauvegardes des deux apps contiennent les documents en entier (pages, réglages, photos d'origine, pages traitées, PDF importés, textes lus) et les restaurent, dans le format de Notes Android, dans les deux sens ; une restauration ajoute et ne change jamais un document déjà là. Rien de visible tant qu'aucun écran ne crée de document. |
| 08 Onglet  | Android : segment « Documents » de la vue d'ensemble et des notes masquées, carte d'un document (haut de la page 1, nombre de pages, « PDF », texte reconnu en gris), recherche par le texte des pages avec son extrait, bouton « Nouveau document » et sa feuille (Scanner, Images, PDF). Premier écran visible du chantier. |
| 09 Éditeur | Android : éditeur de document (`EditDocumentActivity`) : bande des pages en haut (ordre par appui long puis glisser), titre et texte mis en forme de l'éditeur des notes, texte reconnu repliable, page ouverte en grand (« Modifier », qui ouvre la revue sur elle depuis A23 de 21b ; texte reconnu copiable), feuille « Ajouter des pages » ; ouvert par tous les points qui ouvrent un document. Ajouter des pages de la galerie ou d'un PDF et retravailler une page (pivoter, recadrer, couleur) sont branchés en 11 et 13. |
| 10 Caméra  | Android : « Scanner » ouvre la caméra sur l'éditeur (M2 C, toujours sombre) : aperçu CameraX, cadre de la page trouvé par la segmentation (LiteRT) et stabilisé, « Page détectée », déclencheur, torche, bande des pages prises, « Terminer · N » ; `CAMERA` demandée à l'ouverture de la caméra, refus selon M11. Chaque photo est une page du document dès qu'elle est prise (Q1), traitée en fond (« traitement… »), en haute qualité. La revue (M4) et le recadrage viennent en 11. |
| 11 Revue   | Android : « Terminer » de la caméra ouvre la revue des pages (M4 A : page en grand, Gauche, Droite, Recadrer, Couleur, Supprimer, bande de toutes les pages à réordonner, « + », « Scanner encore », « Terminé ») ; recadrage avec loupe sur la photo d'origine (M3 B, toujours sombre : poignées aux coins et au milieu des bords, loupe dans le coin opposé, Pivoter, Détecter, Image entière) ; choix du mode de couleur. Les mêmes outils sur la page ouverte de l'éditeur (Q3). Une page changée est refaite depuis sa photo (`reworkPage` de `:scan-core`, commun avec le PC), son texte devient « à refaire ». Pas de reprise de scan (Q1). |
| 12 OCR     | Android : le texte des pages est lu par Tesseract (français et anglais embarqués) dès qu'une page est prête : après le traitement de la caméra, après un retravail (ici ou sur le PC), à l'arrivée d'une page par la synchro, pages sans texte d'un PDF importé ; en fond de l'app, puis par un travail WorkManager sans notification quand elle n'est pas à l'écran. Texte et place de chaque mot écrits seulement sur la page telle qu'elle a été lue. Dans l'éditeur : « N · lecture du texte » sous la page, « Texte : 1 page sur 3 », « Annuler » et une barre sous la bande (M10 B). |
| 13 Imports | Android : « Images de la galerie » (sélecteur de photos du système) et « Fichier PDF » (sélecteur de documents), sans permission de stockage ; images et PDF partagés à l'app (`SEND`, `SEND_MULTIPLE`, cible « Document Notes ») : un nouveau document. Une image est gardée telle quelle et traitée comme une photo de la caméra, puis la revue s'ouvre ; un PDF est copié à l'octet près, en un bloc, son texte extrait (pdfbox-android) pour la recherche, ses pages sans texte laissées à l'OCR. Pages des PDF dessinées (`PdfRenderer`) dans la bande, la page ouverte, la revue et la carte. |
| 14 PDF     | Fabrication du PDF d'un document, la même sur les deux apps : pages dans l'ordre du document, images à la qualité choisie (Basse, Équilibrée, Haute ; noir et blanc à un bit par pixel), texte lu par le téléphone en couche invisible mot à mot (ou sans places pour une page retravaillée depuis), pages des PDF importés reprises telles quelles (texte, liens), un document qui n'est qu'un PDF importé : depuis P8 de 21c, ce PDF fusionné seul, sans ses métadonnées ; depuis C3 de 21e, octet pour octet seulement s'il est signé. Un seul code pour les deux apps, PDF identiques à l'octet près dans les tests. Rien de visible : l'export (15) et le PC (18) l'appelleront. |
| 15 Export  | Android : écran « Exporter » d'un document (M6 B2), ouvert par l'icône « partager » de l'éditeur ou « Partager » d'une liste : aperçu (première page, pages, « texte reconnu inclus », taille), nom du fichier, format PDF \| Images JPEG, qualité dans un menu (Basse, Équilibrée, Haute, taille et usage de chacune), « Partager », « Enregistrer » (sélecteur du système), « Ouvrir avec une autre app ». Réglage « Qualité d'export par défaut » (section Documents, M8 A). PDF du document à côté de ses exports TXT, Markdown, HTML, JSON (D29) ; l'export « PDF » d'un document est son PDF. |
| 16 Langues | Android : réglage « Langues de reconnaissance du texte » (section Documents) et son écran (M7 A) : « Dans l'app » (français, anglais, jamais supprimées), « Téléchargées » (taille, ⋮ › Supprimer), « À télécharger » (118 langues de `tessdata_fast`, taille, téléchargement avec barre et « Annuler », échec et « Réessayer » sur la ligne et en bas, M11). Téléchargement seulement au toucher, en HTTPS, URL fixe au commit épinglé, SHA-256 vérifié ; seule sortie de l'app hors du réseau local. Toutes les langues présentes servent à l'OCR. |
| 17 PC : colonne et import | PC : entrée « Documents » du menu (après Listes, avec son compte, Ctrl+3), colonne « Documents » et son bouton « Importer… » (sélecteur de fichiers du système, Ctrl+N), carte A en grille (haut de la page 1, nombre de pages, « PDF », texte reconnu en gris) et lignes C en liste, documents mêlés aux notes ailleurs (Q6), recherche par le texte des pages, onglet Documents des notes masquées ; import d'images (gardées telles quelles, traitées par `processCapture` sur l'image entière, texte à lire par le téléphone) et de PDF (gardés à l'octet, texte extrait, pages sans texte laissées au téléphone) ; glisser-déposer à deux zones (« Nouveau document » sur la colonne, « Ajouter à « titre » » sur l'onglet d'un document). |
| 18 PC : visionneuse et export | PC : un document s'ouvre dans un onglet, toujours en mode lecture (P2 L) : pages l'une sous l'autre comme dans un lecteur de PDF (pages de PDF importé dessinées par PDFBox), zoom « − 100 % + » (clic sur la valeur : ajuster à la largeur), bouton « Modifier les pages » (icône qui s'étend au survol et au focus), panneau de la note à droite (dates et pages, titre, étiquettes, texte modifiable, « Texte reconnu des pages » replié, copiable) ; mode édition (P2 É, crayon sur l'onglet) : bande des pages groupée PDF / Scannées, page en grand, texte en deux onglets, « Ajouter des pages… », « Terminé » ; menu ⋮ : « Exporter en PDF… » (Ctrl+Maj+E depuis 21e, dialogue de la qualité en segments avec la taille mesurée), « Enregistrer les pages en JPEG… », « Ouvrir avec l'app par défaut » (Ctrl+Maj+O, PDF dans `PrivateTemp` puis `xdg-open`), archiver, masquer, corbeille ; section « Documents » des paramètres (qualité par défaut, clé d'Android ; « Demander la qualité à chaque export ») ; PDF du document à côté de ses exports TXT, Markdown, HTML, JSON (D29). Le retravail des pages vient en 19. |
| 19 PC : retravail | PC : outils de la page dans le mode édition (P2 É : pivoter à gauche et à droite, « Retravailler la page… », couleur Auto / Couleur / Gris / N&B, supprimer, confirmé ; sur un PDF importé, la page seule depuis P9 de 21c : PDF réécrit sans elle), menu du clic droit de la bande (dont « Placer en premier »), ordre par glisser dans la bande (Alt+↑ / ↓) ; « Retravailler la page » dans l'onglet (P3 A) : photo d'origine sur fond sombre, cadre à poignées (coins et milieux des bords, comme le téléphone), loupe près du pointeur, flèches au pixel, « Détecter » (OpenCV classique, sans modèle, D10), « Image entière », rotation, couleur avec un aperçu de chacune, résultat. Page refaite depuis sa photo par le même code que le téléphone (`scan-core/src/crop/`), son texte gardé et « à refaire » (D25). Même page que le Pixel 7 sur les photos de référence (écart moyen de 0,013 sur 255). |
| 20 Crédits | Crédits de FairScan et licences dans `README.md` et `CONTRIBUTORS.md`, page Documents du site (`documentation/docs/features/documents.mdx`) et pages de l'app Linux à jour ; en-têtes de FairScan vérifiés. Écrans de licences : voir 20b. |
| 20b Crédits et licences | Écran « Crédits et licences » dans les réglages des deux apps (Android : `CreditsActivity` de Commons ; PC : `CreditsSettingsSection`), contenu tiré d'une seule source, `Credits` de `:shared`, et textes de `shared/credits/` ; tableau « Components » de `CONTRIBUTORS.md` écrit par `CreditsTest` ; chaque module Maven des deux apps couvert (`CreditsModulesTest`). Voir « Crédits et licences ». |
| Lignes lisibles (après la clôture) | Les cartes et les panneaux du texte reconnu des deux apps ne montrent que les lignes lisibles du texte lu par Tesseract (confiance de Tesseract et forme des mots, `readableLines` de `:shared`) : « Tout afficher » montre le reste ; une carte sans ligne lisible montre son titre, ou sans titre le nom de son PDF ou « Scanné le 3 déc. ». Recherche, index, exports, PDF, synchro, sauvegardes inchangés. Voir « Lignes lisibles du texte reconnu ». |

## Build Android (sous-étape 02)

### Compose dans `:android`

- Plugin `org.jetbrains.kotlin.plugin.compose` (`commonsLibs.plugins.compose.compiler`, à la version de Kotlin de Commons) et
  `buildFeatures.compose = true`. Compose sert aux écrans des documents et du scan (D18), et, par décision de l'utilisateur, à `ViewPdfActivity` (A26 de 21b : la visionneuse des PDF joints aux notes) et au bandeau « Mettez à jour » de `DevicesFragment` (C4 de 21e, `ArdoiseBanner` dans un `ComposeView`) : le reste de l'app reste en Views.
- Bibliothèques : `commonsLibs.bundles.compose` et `commonsLibs.bundles.lifecycle` (celles de Commons), `compose.preview` en debug.
- Thème : `com.klaver.commons.compose.theme.AppTheme` (design commun : couleurs, Figtree, accent, contraste élevé), jetons par
  `ArdoiseTheme` (`colors`, `spacing`, `textStyles`…), composants `com.klaver.commons.compose.components.ardoise` (`ArdoiseButton`,
  `ardoiseTopAppBarColors`, `ArdoiseFab`…). Un composant qui manque s'ajoute dans Commons (D34), jamais une copie dans Notes.
- Les API Material 3 expérimentales (`TopAppBar`…) demandent `@OptIn(ExperimentalMaterial3Api::class)` : pas d'opt-in global
  dans `:android`.
- Les écrans Compose ont leurs images Roborazzi (`captureRoboImage { }` de `roborazzi-compose`, en clair et en sombre, `+night`) :
  `CameraScreenScreenshotTest`, `DocumentEditorScreenshotTest`, `CropScreenScreenshotTest`… L'écran de démonstration de 02
  (`ComposeDemoScreen`) est retiré depuis 22b (choix 02.6).
- **Environnement des tests Robolectric** : tout test qui démarre l'application (un écran Compose aussi) prend la même
  configuration que les tests d'écrans de l'app : `shadows = [ShadowContextImplMedia::class]`, `FakeAndroidKeyStore.setup` en
  `@BeforeClass`, `@SQLiteMode(NATIVE)`. Les classes de test tournent dans une seule JVM, par ordre alphabétique : sans le faux
  dossier média, la première application de la JVM garde des préférences sans dossier de sauvegarde par défaut, et les images
  de `ScreenshotTests` (`settings`, `redesignHome*`) et d'`EditListUnindentSubtaskTest` ne correspondent plus (vu en 02 :
  `com.klaver.notes.debug` passe avant `com.klaver.notes.preference` et `presentation`).
- **Répartiteur de Compose bloqué par un test d'avant** (21, quatrième passage) : `AndroidUiDispatcher.Main` (et
  `CurrentThread`) est un statique du bac à sable de Robolectric, gardé d'une classe de test à l'autre, alors que la file du
  looper principal est vidée entre deux tests. Un test qui finit avec une coroutine ou une image de la composition en attente
  laisse le répartiteur attendre son message perdu : plus aucune coroutine d'une composition ne tourne ensuite dans la JVM
  (`produceState`, `LaunchedEffect`). Symptômes dans la suite complète seulement : pages des documents jamais dessinées dans
  les images (icône d'attente), cadre de la caméra absent, attentes qui expirent (« Timed out ») ; chaque classe passe seule,
  et un tas plus grand n'y change rien (essayé à 3 Go). Les classes de test des écrans des documents en Compose appellent
  donc `unstickComposeUiDispatchers()` (`test/TestUtils.kt`) au début de leur `@Before` ; preuve :
  `ComposeUiDispatcherTest`. Une nouvelle classe de test qui montre un écran en Compose fait de même.

### Versions (au 2026-11-21) et SDK (D32)

**compileSdk et targetSdk restent à 36** : aucune dépendance ne l'exige, Commons n'a pas changé. Ce qui borne les versions :

| Bibliothèque                       | Version Notes | FairScan | Raison                                                                                       |
| ---------------------------------- | ------------- | -------- | -------------------------------------------------------------------------------------------- |
| Compose (résolu)                   | 1.11.1        | BOM 2026.09 (1.12) | Compose 1.12 exige compileSdk 37 (`aar-metadata`). Tiré à 1.11.1 par `zoomable` (Commons déclare 1.7.6, Material 3 1.4.0 tirait 1.9.2). |
| Material 3                         | 1.4.0         | BOM      | celui de Commons                                                                              |
| lifecycle                          | 2.10.0        | 2.11.0   | 2.11 exige compileSdk 37 (Compose)                                                            |
| `activity-compose`                 | 1.12.4        | 1.13.0   | celui de Commons                                                                              |
| CameraX                            | 1.6.2         | 1.6.2    | exige compileSdk 36                                                                           |
| LiteRT (`litert`, `-support`, `-metadata`) | 1.4.1 | 1.4.1    | —                                                                                             |
| `pdfbox-android`                   | 2.0.27.0      | 2.0.27.0 | sans Bouncy Castle (exclu, comme FairScan)                                                    |
| `tesseract4android-openmp`         | 4.9.0         | 4.9.0    | —                                                                                             |
| `reorderable`                      | 3.1.0         | 3.1.0    | —                                                                                             |
| `zoomable`                         | **2.12.0**    | 2.16.0   | 2.13 et plus exigent compileSdk 37 ; 2.12.0 exige 36 et tire Compose 1.11 (Compose Multiplatform 1.11) |

Pour vérifier qu'une montée de version tient en compileSdk 36 : `./gradlew :android:checkDebugAarMetadata` (échoue en nommant la
dépendance qui exige plus). Le code de FairScan écrit pour Compose 1.12, Material 3 récent ou `zoomable` 2.16 peut demander de
petites adaptations.

Autres réglages pour ces bibliothèques :

- `gradle.properties` : `android.uniquePackageNames=false`, car `litert-support` et `litert-support-api` 1.4.1 ont le même
  namespace (`org.tensorflow.lite.support`) et la fusion des manifestes les refuse sinon (même réglage que FairScan).
- `android/proguard-rules.pro` : règles de FairScan (`-dontwarn` de JPEG 2000 et Bouncy Castle pour `pdfbox-android`, `-keep` du
  support de LiteRT) ; celle d'OpenCV (`-keep class org.opencv.core.** { *; }`, de FairScan) depuis 03.
- Pas de DataStore ni d'`aboutlibraries` (préférences par `NotesPreferences` ; crédits : voir « Crédits et licences »). OpenCV : voir « Module de traitement
  d'images ».

### Fichiers embarqués, téléchargés au build (D30)

Tâche `:android:downloadScanAssets` (`DownloadVerifiedFilesTask`, dans `android/build.gradle.kts`), branchée sur les assets de
chaque variante (`addGeneratedSourceDirectory`, sortie `android/build/generated/scanAssets/`) :

| Asset                                   | Source                                                                                          | SHA-256                    | Licence    |
| --------------------------------------- | ----------------------------------------------------------------------------------------------- | -------------------------- | ---------- |
| `fairscan-segmentation-model.tflite`    | release `v1.2.0` de `pynicolas/fairscan-segmentation-model` (4 921 040 octets)                   | `96e14d7e…400691d2`        | GPL-3.0    |
| `tessdata/fra.traineddata`              | `tesseract-ocr/tessdata_fast`, commit `87416418657359cb625c412a48b6e1d6d41c29bd` (1 130 365 octets) | `ced03756…3445ca`      | Apache-2.0 |
| `tessdata/eng.traineddata`              | même commit (4 113 088 octets)                                                                  | `7d4322bd…7170b2`          | Apache-2.0 |

- HTTPS seulement ; le fichier est vérifié par SHA-256 après le téléchargement : une empreinte différente **fait échouer le build**
  (essayé : voir les notes de la sous-étape 02).
- **Cache** : `~/.gradle/notes-build-downloads/<sha256>/<fichier>`, hors du dépôt et de `build/` : partagé par les checkouts et
  worktrees, il survit à `clean` ; le réseau ne sert qu'au premier build. Un build `--offline` sans le fichier en cache échoue avec
  un message clair. Pour forcer un nouveau téléchargement : effacer ce dossier.
- Changer de version : nouvelle URL et nouvelle empreinte dans la tâche (le cache étant rangé par empreinte, l'ancien fichier n'est
  jamais relu). Le modèle (GPL-3.0, comme Notes) et les langues (Apache-2.0) sont cités dans les crédits (`Credits` de `:shared`, `CONTRIBUTORS.md`).
- Le modèle est rangé **sans compression** dans l'APK (règle par défaut d'AGP pour `.tflite`) : `FileUtil.loadMappedFile` peut le
  lire en mémoire projetée. Les `.traineddata` sont compressés ; Tesseract lit des fichiers : les copier hors des assets (12).

### APK `arm64-v8a` seulement (D26)

`defaultConfig.ndk.abiFilters += "arm64-v8a"`. Robolectric et les tests JVM ne changent pas ; l'émulateur x86_64 n'est plus pris
en charge (`docs/agent/android-tests-instrumentes.md`).

Tailles mesurées le 2026-11-21 (APK de debug par `assembleDebug` ; release non signé par `:android:packageRelease`) :

| APK                                                       | Debug         | Release      |
| --------------------------------------------------------- | ------------- | ------------ |
| avant (main, 4 ABI)                                       | 104,2 Mo      | 21,5 Mo      |
| dépendances et assets, 4 ABI (mesure de contrôle)          | 178,0 Mo      | —            |
| après : dépendances, assets, `arm64-v8a` seulement        | 131,5 Mo      | 36,2 Mo      |
| avec OpenCV Android et `:scan-core` (03)                  | 157,1 Mo      | 61,1 Mo      |

Bibliothèques natives `arm64-v8a` après : 15,4 Mo (dont `libtesseract.so` 5,0 Mo, `libtensorflowlite_jni.so` 4,3 Mo,
`libleptonica.so` 2,9 Mo, `libsqlcipher.so` 2,1 Mo). Depuis 03 : 40,1 Mo, dont `libopencv_java4.so` 23,5 Mo et
`libc++_shared.so` 1,3 Mo (apporté par OpenCV), rangées sans compression dans l'APK et lues sur place (jamais extraites). En release, R8 retire encore le code Java des
bibliothèques que rien n'appelle : la taille montera quand les écrans s'en serviront.

## Module de traitement d'images (sous-étape 03)

### `:scan-core`

- Dossier `scan-core/`, module Gradle `:scan-core` (plugin `org.jetbrains.kotlin.jvm`, JVM 17 de Commons, `ktfmt`) : le module
  `imageprocessing` de FairScan v2.4.0 (commit `1f0fce5`) copié une fois (D19), **package `org.fairscan.imageprocessing` gardé**,
  en-tête de copyright de FairScan gardé dans chaque fichier repris (`ktfmt` le laisse : vérifié après `ktfmtFormat`). Code :
  `DocumentDetection`, `quad/`, `Perspective`, `PostProcessing`, `ColorDetection`, `BitonalPacking`, `Ocr`, `Geometry`, `Utils`.
- Un module à part plutôt que `:shared/jvmCommonMain` : le jar d'OpenCV d'openpnp pèse 110 Mo (natifs de tous les systèmes) et la
  cible Android de `:shared` devrait l'exclure et ses tests JVM le charger ; `:shared` reste sans OpenCV. Mêmes règles que
  `:shared` : jamais de code Android ni de code PC dans `:scan-core`.
- Tests repris de FairScan (33, dont 1 ignoré par FairScan : « known bug: Retinex… ») : `./gradlew :scan-core:test`. Seul
  changement : `BlackAndWhiteTest` charge OpenCV par `OpenCvTestLibrary.load()` (Notes, `scan-core/src/test/kotlin/com/klaver/notes/scancore/`)
  au lieu de `nu.pattern.OpenCV.loadLocally()` : la bibliothèque native sort du jar dans `scan-core/build/opencv-native/`
  (tâche `:scan-core:extractOpenCvNative`, propriété `notes.opencv.library` passée aux tests). Les images de débogage des tests vont
  dans `scan-core/build/test-images/`.

### Versions d'OpenCV

| Côté    | Artefact                     | Version  | Pourquoi                                                                                      |
| ------- | ---------------------------- | -------- | --------------------------------------------------------------------------------------------- |
| Android | `org.opencv:opencv` (AAR)     | 4.12.0   | comme FairScan ; bibliothèques alignées sur des pages de 16 Kio (4.9.0 ne l'est pas : `0x1000`) |
| PC      | `org.openpnp:opencv` (jar)    | 4.9.0-0  | seul artefact JVM avec la bibliothèque native de Linux ; openpnp n'a rien publié après 4.9.0  |

**Pas alignées** : aligner Android sur 4.9.0 rendrait l'app inutilisable sur les téléphones à pages de 16 Kio ; aucun artefact JVM
4.12 n'existe pour Linux. `:scan-core` compile contre l'API Java 4.9.0 et tourne sur 4.12 côté Android (test instrumenté vert).
**Vérifié en 19** : même rendu des filtres et de la perspective des deux côtés, à une tolérance définie près (mêmes tailles,
écart moyen de 0,0001 à 0,013 sur 255 mesuré sur le Pixel 7) : voir « Retravail des pages sur le PC », « Même page sur les deux
apps ».

### Android

- `:android` : `implementation(project(":scan-core")) { exclude(group = "org.openpnp", module = "opencv") }` et
  `implementation(libs.opencv.android)` (comme FairScan). Charger par `OpenCVLoader.initLocal()` avant tout appel à OpenCV.
- Natifs `arm64-v8a` seulement : ils ne se chargent pas sous Robolectric (D26). Test instrumenté
  `android/src/androidTest/kotlin/com/klaver/notes/scan/OpenCvLoadTest.kt` : chargement, version 4.12, et une opération de
  `:scan-core` (redimensionner, encoder en PNG, décoder).
- Règle R8 : `-keep class org.opencv.core.** { *; }` (`android/proguard-rules.pro`).

### PC : chargement de la bibliothèque native

- `desktop/src/main/kotlin/com/klaver/notes/desktop/scan/OpenCvNative.kt` : `OpenCvNative.load()` charge une fois
  `System.load(<fichier>)` depuis la propriété système `notes.opencv.library`, et refuse un fichier absent ou du dossier temporaire
  (`java.io.tmpdir`, `/tmp`). **Jamais `nu.pattern.OpenCV.loadLocally()`** (extraction dans `/tmp` à chaque lancement). Chargée au
  premier usage seulement (65 Mo), par l'import (17), le PDF et les exports (18) et le retravail des pages (19).
- Lancement par Gradle : `:desktop:extractOpenCvNative` sort `nu/pattern/opencv/linux/x86_64/libopencv_java490.so` du jar vers
  `desktop/build/native/` ; `run`, `launcher`, `captureWindow` et `test` reçoivent `-Dnotes.opencv.library=<ce fichier>`.
- Paquet : `packageInput` copie le jar d'openpnp **sans** `nu/pattern/opencv/` (370 Ko au lieu de 110 Mo) et met la bibliothèque
  dans `lib/app/native/libopencv_java490.so` (à côté de `libsqlitejdbc.so`) ; le lanceur reçoit
  `-Dnotes.opencv.library=$APPDIR/native/libopencv_java490.so`. Elle ne dépend que de `libc6`, `libgcc-s1`, `libstdc++6` (déjà dans
  `Depends`). Le `.deb` fait 83,8 Mo (la bibliothèque : 65,3 Mo installés).
- Test : `desktop/src/test/kotlin/com/klaver/notes/desktop/scan/OpenCvNativeTest.kt` : la bibliothèque vient de `build/native`,
  pas du dossier temporaire, et `/proc/self/maps` ne montre qu'elle ; `:scan-core` tourne dessus ; un fichier absent ou de `/tmp`
  est refusé.

### Worktree

Les fondations (02, 03) se font dans le worktree `../Notes-fondations` (D37). La tâche `installLocalGitHooks` ne tourne que si
`.git` est un dossier : dans un worktree, `.git` est un fichier et les hooks sont ceux du dépôt principal.

### Commandes

```bash
export JAVA_HOME=~/android-studio/jbr
# Modèle des documents (04) : règles communes, fusion, session ; Android ; PC
./gradlew :shared:jvmTest --tests '*NotePagesTest*' --tests '*PagesMergeTest*' --tests '*SyncKnownLimitsTest*'
./gradlew testDebugUnitTest --tests '*DocumentPagesTest*' --tests '*Migration16Test*' --tests '*SyncPhoneMarksTest*'
./gradlew :desktop:test --tests '*.data.DocumentPagesTest*' --tests '*SchemaTest*' --tests '*AndroidDatabaseTest*'
# Synchronisation des documents (06) : format 3, fusion des pages, session, simulation ; Android ; PC ; Pixel 7 ↔ PC
./gradlew :shared:jvmTest --tests '*PagesMergeTest*' --tests '*SyncDocumentsTest*' --tests '*SyncFormatTest*' \
  --tests '*SyncDeletionCrossedTest*' --tests '*SyncSessionSimulationTest*'
./gradlew testDebugUnitTest --tests '*DocumentSyncTest*' --tests '*SyncManagerTest*'
./gradlew :desktop:test --tests '*SyncSynchronisationTest*' --tests '*ControlSocketTest*'
scripts/sync-e2e.sh --build appairage documents document-20-pages   # quitter d'abord l'app PC installée (port 47231)
# Sauvegardes des documents (07) : règle commune ; Android ; PC ; les deux sauvegardes de référence ; Pixel 7 ↔ PC
./gradlew :shared:jvmTest --tests '*NotePagesTest*'
./gradlew testDebugUnitTest --tests '*utils.backup.DocumentBackupTest*' --tests '*DesktopBackupCompatibilityTest*' \
  --tests '*BackupFuzzTest*' --tests '*FullBackupRoundTripFuzzTest*' --tests '*UnicodeBackupRoundTripFuzzTest*'
./gradlew :desktop:test --tests '*backup.DocumentBackupTest*' --tests '*AndroidBackupFixtureTest*' --tests '*AndroidDatabaseTest*'
scripts/backup-e2e.sh --build                # et --reset-phone (vide Notes sur le Pixel 7, puis lui rend ses notes)
# Comportements par type (05) : exports, import JSON, doublons, conversion, widgets, rappels
./gradlew :shared:jvmTest --tests '*DocumentTextTest*'
./gradlew testDebugUnitTest --tests '*DocumentBehavioursTest*'
./gradlew :desktop:test --tests '*backup.DocumentExportTest*' --tests '*NoteEditorListTest*' --tests '*ReminderListTest*'
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.data.Migration16EncryptedTest
./gradlew :android:downloadScanAssets                       # télécharger ou reprendre du cache les fichiers embarqués
./gradlew :android:checkDebugAarMetadata                    # les dépendances tiennent-elles en compileSdk 36 ?
unzip -l android/build/outputs/apk/debug/Notes-*.apk | grep -E ' lib/|tflite|traineddata'
./gradlew :scan-core:test                                   # tests repris de FairScan
./gradlew :desktop:test --tests '*OpenCvNativeTest*'        # OpenCV du PC, hors de /tmp
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.OpenCvLoadTest
./gradlew :desktop:packageDebian && dpkg-deb -c desktop/build/package/notes-desktop_*_amd64.deb | grep native/
# Visionneuse et export sur le PC (18) : modèle, onglet, exports, PDF à côté, écran, images DocumentViewer_*
./gradlew :desktop:test --tests '*DocumentViewerStateTest*' --tests '*DocumentTabTest*' \
  --tests '*DocumentPdfBesideTest*' --tests '*backup.DocumentExportTest*' --tests '*DocumentViewerScreenTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*DocumentViewerScreenshotTest*'   # (verifyRoborazziJvm : vérifier)
# Retravail des pages sur le PC (19) : recadrage commun, détection classique, même page qu'Android, outils, écran, images
./gradlew :scan-core:test --tests '*PageDetectionTest*' --tests '*PageReworkFixturesTest*' --tests '*PageReworkTest*'
./gradlew :desktop:test --tests 'com.klaver.notes.documentcrop.*' --tests '*DocumentReworksTest*' \
  --tests '*PageReworkStateTest*' --tests '*DocumentPageToolsTest*' --tests '*DocumentViewerScreenTest*'
# Gestes des documents dans la fenêtre (21c) : touches, molette, survol, clic droit, glisser, poignées, copier
./gradlew :desktop:test --tests '*DocumentGesturesTest*'
# Lignes lisibles du texte reconnu : règle commune ; cartes et panneaux d'Android ; du PC ; images
./gradlew :shared:jvmTest --tests '*ReadableTextTest*'
./gradlew testDebugUnitTest --tests '*DocumentsTabTest*' --tests '*DocumentPageViewerTest*' \
  --tests '*DocumentEditorTest*' --tests '*DocumentEditorScreenshotTest*'
./gradlew :desktop:test --tests '*DocumentsModelTest*' --tests '*DocumentsScreenTest*' --tests '*DocumentHiddenLinesTest*'
./gradlew verifyRoborazziDebug :desktop:verifyRoborazziJvm   # garbage_*, *_hidden_lines_*, Documents_garbage_*
# Une page retirée d'un PDF importé (P9 de 21c) : PDF réécrit, entrée, fusion ; PC ; Android
./gradlew :shared:jvmTest --tests '*NotePagesTest*' --tests '*PagesMergeTest*'
./gradlew :desktop:test --tests '*PdfPageRemovalTest*' --tests '*DocumentPageToolsTest*'
./gradlew testDebugUnitTest --tests '*PdfPageRemovalTest*' --tests '*DocumentPdfPageDeleteTest*'
./gradlew testDebugUnitTest --tests 'com.klaver.notes.documentcrop.*' --tests '*document.crop.*'   # les mêmes, sur Android
./gradlew :desktop:recordRoborazziJvm --tests '*DocumentViewerScreenshotTest*'   # DocumentViewer_rework_*, _edit_tools_*…
NOTES_RECORD_FIXTURES=1 ./gradlew :scan-core:test --tests '*PageReworkFixturesTest*'   # pages de référence, après un changement
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug installDebugAndroidTest
adb -s $PIXEL7_SERIAL shell am instrument -w -e class com.klaver.notes.scan.PageReworkDeviceTest \
  com.klaver.notes.test/androidx.test.runner.AndroidJUnitRunner && adb -s $PIXEL7_SERIAL logcat -d -s PageReworkDevice
```

## Modèle des documents (sous-étape 04)

> Dans le code depuis la sous-étape 04. D33 : l'utilisateur a choisi une version 16 de la base Room qui porte les documents **et**
> les deux repères de synchro du téléphone (`SyncDevice.sentRevision`, `seenRevision` : [synchronisation](synchronisation.md)).
> Code : `shared/…/model/NotePages.kt` ; Android `data/document/` (`DocumentPages`, `PageTexts`) ; PC `desktop/…/data/`
> (`DocumentPages`, `PageTexts`, par `NotesStorage.documents` et `pageTexts`).

### En bref

- Un document est une note de type `DOCUMENT` (`Type` sur Android, `NoteType` dans `:shared`) : titre, corps de texte mis en
  forme, étiquettes, couleur, rappels… comme une note (D1, D2), plus une liste ordonnée **`pages`**.
- **Une seule classe des deux côtés** : `NotePage` de `:shared` (`shared/…/model/NotePages.kt`). `Note.pages` sur le PC et dans
  les échanges ; `BaseNote.pages` sur Android (même classe, même JSON : pas de jumeau Android, pas de conversion à tenir).
- **Tout ce qui est lourd est un fichier**, jamais une colonne : la photo d'origine, la page traitée, le PDF importé **et le texte
  reconnu** (un petit fichier JSON par page, « fichier de texte »). Ce sont des pièces jointes de Notes (D16) : mêmes dossiers,
  même synchro par empreinte (D14), mêmes sauvegardes. La liste `pages` ne tient que des noms de fichiers et des réglages :
  environ 400 octets par page.
- La recherche lit un **index local** du texte des pages (table `PageTextIndex`, des deux côtés), dérivé des fichiers de texte :
  il n'est ni échangé ni sauvegardé pour lui-même, et se refait à partir des fichiers.

### Une entrée de `pages`

`pages` est dans l'ordre du document. Une entrée est **une page image** (photo scannée ou image importée) ou **un PDF importé
entier** : le PDF est une seule entrée de `pageCount` pages, donc un bloc indivisible par construction (Q5) : on le déplace en
entier, rien ne se glisse entre ses pages, la fusion ne peut pas le couper. On peut en retirer une page (P9 de 21c) : le PDF
est réécrit sans elle, sous un nouveau nom (voir « Supprimer une page d'un PDF importé »). Le nombre de pages d'un document est
la somme des `pageCount` (`Note.pageCount`), **jamais `pages.size`**.

| Champ        | Page image (`kind = IMAGE`)                                                                 | PDF importé (`kind = PDF`)                                  |
| ------------ | ------------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| `id`         | identité stable de l'entrée : 32 caractères hexadécimaux au hasard, donnée à la création, jamais changée (fusion D24, API) | idem |
| `original`   | `NoteFile` de la photo d'origine (JPEG de la caméra) ou de l'image importée telle quelle (D31), dossier `Images/` | `NoteFile` du PDF, octets d'origine (D4), dossier `Files/` ; `originalName` est le nom montré (M9) |
| `processed`  | nom du fichier de la page traitée (`Images/`), **exactement ce qui est montré et exporté**, tous les réglages appliqués, rotation comprise ; `null` tant que le traitement n'est pas fait (M10 « traitement… ») ou pour une image gardée telle quelle : on montre alors `original` | — |
| `settings`   | `PageSettings` : ce qui a produit `processed` à partir d'`original`, pour reprendre le recadrage où il en était | — |
| `pageCount`  | 1                                                                                           | nombre de pages du PDF, lu à l'import (badge et « pages 1 à 12 » sans ouvrir le fichier) |
| `text`       | `PageTextRef` : le fichier de texte de la page et l'image dont il a été lu ; `null` si rien n'a encore été lu | idem, un seul fichier de texte pour tout le PDF |

- **`PageSettings`** (repris de `PageV2` de FairScan) : `quad` (quatre points normalisés de 0 à 1 sur l'original, avant
  rotation ; `null` : image entière), `rotation` (0, 90, 180 ou 270, total : orientation de la prise de vue plus les rotations
  de l'utilisateur), `colorMode` (choix de l'utilisateur : `COLOR`, `GRAYSCALE`, `BLACK_AND_WHITE` ; `null` : automatique),
  `autoColorMode` (ce que l'automatique a donné à la prise de vue), `sourceWidth`, `sourceHeight`, et les mesures optiques qui
  donnent la taille physique de la page dans le PDF (`focalLength`, `sensorWidth`, `subjectDistance`, 14). Des types simples de
  `:shared`, convertis vers `Quad`, `ColorMode`, `OpticalMeasures` de `:scan-core` dans les apps (`:shared` n'a pas OpenCV).
- **Un fichier ne change jamais** : écrit une fois sous un nom au hasard (règle des pièces jointes). Retravailler une page
  (recadrage, rotation, couleur, sur le téléphone ou sur le PC) écrit un **nouveau** fichier `processed` sous un nouveau nom,
  à partir d'`original` ; l'ancien est supprimé quand plus rien ne le nomme.
- Classe plate avec `kind`, pas de classe scellée : une valeur inconnue d'une version plus récente se lit comme le défaut au
  lieu de rendre la note illisible (`coerceInputValues` de `SyncFormat.json`).

### Texte reconnu : empreinte, « OCR à refaire », couche de texte du PDF

- **Empreinte d'une page** (`NotePage.fingerprint`) : le **nom du fichier dont le texte se lit**, soit `processed` (ou
  `original` sans page traitée) pour une image, le fichier PDF pour un PDF. Les fichiers ne changeant jamais, le nom change si
  et seulement si l'image change. Pas de SHA-256 à calculer, et l'empreinte se lit dans la note même quand le fichier n'est pas
  encore arrivé.
- **Fichier de texte** (`PageTextFile`, JSON, dossier `Files/`, classe `@Serializable` de `:shared`) : `version`, `source`
  (l'empreinte lue), `engine`, `languages`, `timestamp`, et une liste `pages` (une seule pour une image, une par page pour un
  PDF). Chaque page : `text` (texte brut, pour la recherche, la copie et les exports D29), `origin` (`OCR`, `PDF` pour le texte
  extrait du PDF, `NONE` : pas encore lu), `width` et `height` de l'image lue, et `words` : chaque mot avec sa boîte et sa ligne
  (`OcrTextBox` de FairScan : gauche, haut, droite, bas, hauteur et bas de la ligne), ce qu'il faut à `OcrCoordinateConverter`
  pour une couche de texte alignée (D11). Environ 25 Ko par page dense, contre 3 Ko pour le texte seul.
- **`PageTextRef`** (dans la note) : `file` (nom du fichier de texte), `source` (l'empreinte dont il a été lu), `partial`
  (`true` : des pages du PDF n'ont pas encore de texte).
- **« OCR à refaire » n'est pas un champ, c'est un calcul** (`NotePage.needsText`) : `text == null`, ou `text.source` différent
  de l'empreinte, ou `text.partial`. Une marque calculée ne peut pas se désaccorder de l'image. Conséquences :
  - page retravaillée sur le PC (D25) : `processed` change, `text` reste : l'ancien texte sert toujours à la recherche, et la
    page est « à refaire » sans que personne ait à poser la marque ;
  - image ou PDF sans texte importé sur le PC (D36) : `text == null` ou `partial`, donc à lire par le téléphone ;
  - page sans aucun texte (page blanche, photo) : un fichier de texte vide, de bonne `source` : pas relue sans fin ;
  - poser la marque à la main (`markTextStale`) : vider `text.source` ; la retirer sans relire : y remettre l'empreinte.
- **L'OCR écrit sous condition** : il part d'une empreinte, et son résultat n'est gardé que si la page a encore cette
  empreinte au moment d'écrire, dans la même transaction ; sinon il est jeté et la page reste à refaire (D25).
- **Couche de texte du PDF (14)** : positionnée mot à mot seulement si `text.source` est l'empreinte de la page exportée.
  Pour une page retravaillée dont le texte n'est pas encore relu, les positions ne correspondent plus : l'ancien texte est mis
  sans position (ligne après ligne depuis le haut de la page, invisible : le PDF reste cherchable, la sélection n'est pas sur
  les mots). Un PDF importé est repris tel quel (D4) : le texte lu par le téléphone pour ses pages sans texte ne sert qu'à la
  recherche (D36). Fait ainsi en 14 : voir « Fabrication du PDF ».

### Pourquoi le texte est dans un fichier

Une ligne de plus de 2 Mo environ ne se lit plus sur Android (`SQLiteBlobTooBigException`, déjà rencontrée : `NoteRepairUtils`
tronque les corps trop longs), et la vue d'ensemble charge toutes les colonnes de toutes les notes à chaque changement. Le texte
avec ses positions pèse environ 25 Ko par page : dans la ligne de la note, un document de 80 pages la rendrait illisible, et la
même limite vaut pour la base de fusion gardée par appareil (`SyncNoteBase.content`). En fichier, la note reste légère quelle que
soit la taille du document, la synchro et les sauvegardes le transportent sans rien de neuf, et un résultat d'OCR est immuable
comme une image. Écartés : texte et positions dans `pages` (taille) ; texte dans `pages` et positions en fichier (un PDF de
plusieurs centaines de pages atteint encore la limite, il faudrait un plafond au-delà duquel la recherche se tait) ; une table
échangée à part (un message de plus dans le protocole).

### Stockage

| Quoi                         | Android (Room, version 16)                                                          | PC (schéma 4)                                                    |
| ---------------------------- | ----------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| Liste des pages              | colonne `BaseNote.pages` (`TEXT NOT NULL DEFAULT '[]'`, JSON de `List<NotePage>`), ajoutée par `ALTER TABLE` si elle manque | dans le JSON de la note (`Note.content`), rien à migrer : `pages` vide n'est pas écrit, le contenu des notes existantes ne change pas |
| Fichiers                     | `Images/` et `Files/` des pièces jointes (`filesDir/attachments` ou dossier public), empreintes dans `AttachmentHash` | `AttachmentStore`, chiffrés, `AttachmentKind.IMAGE` et `FILE`, empreintes dans `Attachment` |
| Index du texte               | table `PageTextIndex (name, page, text)`, clé (`name`, `page`) : `name` est le nom du fichier de texte, une ligne par page | même table, dans la base chiffrée, écrite par `NotesWriter` seulement |
| Suivi des changements        | triggers de `SyncTracking` : refaits à l'ouverture à partir des colonnes, `pages` est suivie sans rien changer | `NotesWriter.putNote`, comme toute note                          |

- **Un seul endroit dit quels fichiers une note nomme** : `Note.attachmentKeys()` de `:shared` (pages comprises : `original`,
  `processed`, fichier de texte), et son pendant sur `BaseNote`. Tout ce qui liste les fichiers passe par là : empreintes
  (`AttachmentHashes.referenced`), synchro (`named`, `attachmentFiles`), suppression (`referencedAttachments` des deux côtés,
  `AttachmentStore.deleteUnused`), sauvegardes. Un fichier de page oublié par une de ces listes serait pris pour un fichier
  sans note et supprimé : c'est le risque principal de la sous-étape, couvert par un test par liste.
- **Index du texte** : sa clé est le nom d'un fichier qui ne change jamais, donc une ligne n'est jamais fausse ; elle manque ou
  elle est en trop. Il est rempli quand un fichier de texte est écrit (OCR, import) ou reçu (synchro, restauration), et
  `PageTexts.refresh()` (comme `AttachmentHashes.refresh`) ajoute ce qui manque et retire les lignes des fichiers que plus
  aucune page ne nomme. Une ligne par page : aucune ligne ne grossit avec le document.
- **Recherche** : un document est trouvé par son titre, son corps, ses étiquettes (comme une note) ou si l'index contient le mot
  pour un de ses fichiers de texte. Texte à jour ou « à refaire », peu importe (D25). Les documents masqués suivent la règle des
  notes masquées : la requête des notes filtre d'abord, l'index ne liste jamais rien lui-même.
- **Corbeille** : supprimer un document pour de bon supprime les fichiers de ses pages par le chemin des pièces jointes
  (`deleteAttachments`, `AttachmentStore.delete`), qui garde tout fichier encore nommé par une autre note ou une autre page.
- **Migrations** : la plus ancienne base qu'Android met à jour est la **15** (celle de la plus ancienne version installée, le
  Pixel 9a ; décision de l'utilisateur, 22b) : les migrations d'avant et leurs tests sont retirés, avec les schémas 1 à 14. Une
  base plus ancienne n'est ni migrée ni effacée (jamais de migration destructive) : son ouverture échoue en nommant la migration
  qui manque (`Migration16Test`). Android 15 → 16 (`Migration16`) n'ajoute qu'une colonne avec un défaut, une table vide et deux colonnes vides
  à `SyncDevice` ; elle ne réécrit aucune ligne et aucune note ne prend de révision (`Migration16Test`, sur une base 15 faite
  d'après `android/schemas/…/15.json` ; base chiffrée : `Migration16EncryptedTest`, instrumenté). Une colonne n'est ajoutée que
  si elle manque. PC 3 → 4 ajoute une table vide (copie `notes.db.v3.bak` faite par `Schema.migrate`,
  `SchemaTest.theVersion4…`). `AndroidDatabase` du PC écrit le schéma 16 (`AndroidDatabaseTest`).

### API des pages

Les règles pures sont dans `:shared` (`NotePages.kt` : ajouter, retirer, déplacer, remplacer la page traitée, écrire le texte
sous condition, `needsText`, `pageCount`), les mêmes des deux côtés. Chaque app les applique dans **une transaction qui lit puis
écrit** (`DocumentPages`) :

| Opération                                                        | Android                                                                 | PC                                              |
| ---------------------------------------------------------------- | ----------------------------------------------------------------------- | ----------------------------------------------- |
| créer un document, ajouter, retirer, déplacer des entrées (`create`, `add`, `remove`, `move`) | `DocumentPages(context, database)` sur `BaseNoteDao` (`withTransaction`, écriture de la seule colonne `pages` et de la date : `updatePages`), fonctions `suspend` | `storage.documents` sur `database.writeBlocking { }` (`NotesWriter.putNote`), fonctions bloquantes |
| remplacer `processed` et `settings` d'une page (`replaceProcessed`) | idem ; l'ancien fichier est supprimé après l'écriture                    | idem                                            |
| écrire le texte d'une page (`writeText(note, page, source, PageTextFile, partial, byEditor)`) | écrit le fichier de texte sous un nouveau nom, puis rend `PageTextWrite.WRITTEN`, `CHANGED` (l'empreinte n'est plus `source`, ou la page n'est plus là : résultat jeté, fichier supprimé), `HELD` (un éditeur tient la note : réessayer quand il la rend, `NotesBeingEdited.addListener`) ou `MISSING` (plus de document) ; `byEditor = true` pour l'éditeur qui tient lui-même la note | idem avec `database.editing` (le PC n'a pas d'OCR : sert à l'import d'un PDF et aux essais) |
| poser ou retirer « à refaire », lire les pages et leur texte     | `markTextStale`, `pages(note)`, `BaseNoteDao.observe`, `PageTexts.of(context, pages)`, `PageTexts.read` (le fichier, avec les positions) | `markTextStale`, `pages`, `observeNote`, `storage.pageTexts.of(pages)`, `read` |
| ce qui est reçu d'un autre appareil                              | `AndroidSyncStore` et `SyncDao` seulement                                | `DesktopSyncStore` et `NotesWriter`             |

- Un écrivain en fond (l'OCR) **n'écrit jamais dans une note tenue par un éditeur** : il garde son résultat et réessaie. Les
  gestes de l'éditeur sur ses propres pages (page ajoutée dès la photo prise, Q1) s'appliquent tout de suite à ce que la base
  tient, comme ses pièces jointes (`NoteModel.changeInDatabase`).
- Deuxième protection : l'enregistrement d'un éditeur fusionne (`mergeNote`) avec la version écrite depuis sa lecture, pages
  comprises ; il n'écrase donc jamais un texte écrit entre-temps.
- La date de modification suit la règle des notes : ajouter, retirer, déplacer ou retravailler une page est une modification ;
  écrire le texte reconnu n'en est pas une (c'est le téléphone qui lit, pas l'utilisateur qui change).

### Supprimer une page d'un PDF importé (P9 de 21c)

Demandé par l'utilisateur (« Supprimer » sur une page d'un PDF supprimait tout le PDF, après « Supprimer le PDF et ses N
pages ? », et laissait un document sans page) : **les deux apps ne retirent que cette page**.

- **Le PDF est réécrit sans elle**, sous un nouveau nom (un fichier ne change jamais) : `PdfPageRemoval.write`
  (`scan-core/src/pdfbox/`, une source pour les deux apps, sur pdfbox-android et Apache PDFBox ; le même PDF des deux côtés).
  Les autres pages restent telles quelles (texte, liens, polices) ; le dictionnaire de la page retirée est vidé une fois
  hors de l'arbre des pages, pour qu'un signet, un lien ou la structure d'un PDF balisé qui la nomment encore n'emportent pas
  son contenu dans le fichier (`PdfPageRemovalContract.whatOnlyThePageTakenOutHeldIsNotInTheFile`). Un PDF protégé par un mot
  de passe du propriétaire est écrit en clair, comme son export. La dernière page d'un PDF n'est jamais « retirée » : elle
  emporte l'entrée.
- **L'entrée garde son identité et sa place** (`withPdfPageRemoved` de `:shared`) : `original` nomme le nouveau fichier (même
  `originalName`), `pageCount` baisse de un, le texte est celui d'avant sans cette page (`PageTextFile.withoutPage`, écrit
  sous un nouveau nom, `source` = nouveau fichier, `partial` recalculé par `isPartial`) ; si le texte d'avant n'est pas là, il
  est repris du nouveau PDF (`PdfDocumentText`, comme à l'import). L'ancien PDF et son texte sont supprimés, l'index de la
  recherche suit. Écrit **seulement si l'entrée est encore celle lue** (`PageTextWrite.CHANGED` sinon : une page retirée, un
  texte écrit entre-temps par la synchro ou l'OCR ; l'appelant supprime son fichier et recommence, trois fois au plus).
- **Où** : PC `DocumentReworks.removePdfPage` → `DocumentPages.removePdfPage` ; Android `DocumentScanner.removePdfPage`
  (dit « en traitement » pendant ce temps : l'OCR ne lit pas l'entrée) → `DocumentPages.removePdfPage`, le PDF écrit par
  `PdfReader.writeWithoutPage`. Essai : `document pdf-page-delete <id> <entrée> <index>` (`--control`).
- **Écrans** : la même question qu'une page scannée (« Supprimer cette page ? ») ; PC : la page choisie dans la bande
  (`ViewerPage.pdfIndex`) ; Android : dans la revue, la page du PDF la plus visible de la colonne (`mostVisibleItem`), dont le
  numéro est sur la pastille « N / total » (`ScanReview`, `PageViewerActions.deletePdfPage`). Un document dont on a retiré
  toutes les pages reste un document : état « Aucune page » (P7 sur le PC, M9 sur Android).
- **Synchro et sauvegardes** : rien de neuf, c'est un changement de l'entrée comme un autre (nouveau fichier par empreinte,
  ancien supprimé quand plus rien ne le nomme). Fusion : voir « Fusion des pages » (ce qui est fait d'un PDF ne change
  jamais d'un seul côté : la version changée en dernier tranche).
- Tests : `PdfPageRemovalTest` (les deux apps, contrat commun), `NotePagesTest` et `PagesMergeTest` (`:shared`, dont le test à
  changements au hasard), `DocumentPageToolsTest.aPageOfAPdfIsDeletedAlone…`, `aDocumentLeftWithoutPagesIs…` (PC),
  `DocumentPdfPageDeleteTest` (Android, revue réelle sous Robolectric).

### États intermédiaires

- **Synchro** : faite en 06, voir « Synchronisation des documents ».
- **Sauvegardes** : faites en 07, voir « Sauvegardes des documents ».
- **Écrans** : sur Android, l'onglet, la carte (08) et l'éditeur (09) sont faits ; sur le PC, l'entrée, la colonne, la carte et
  l'import (17), puis la visionneuse d'un document dans son onglet (18 : « Visionneuse et export sur le PC ») ; son
  enregistrement garde son type et ses pages (`NoteEditorState` copie la note), un dépôt de fichiers sur son onglet les ajoute à
  ses pages, pas en pièces jointes. Le retravail des pages sur le PC est fait en 19 (« Retravail des pages sur le PC »). Jamais de conversion (D27 :
  `NoteModel.convertTo`, `NoteActionHandler.convertTo` et `NoteEditorState.convert` ne font rien pour un document, les menus ne le
  proposent pas, et un éditeur garde le type de la note qu'il a lue : `NoteModel.setState`, voir « Éditeur de document sur
  Android »).
- **Partager** : depuis 15 sur Android, « Partager » d'un document ouvre son écran « Exporter » (PDF ou images), voir
  « Export sur Android ».
- **PDF à côté des exports** : fait sur Android en 15 (voir « Export sur Android ») et sur le PC en 18 (voir « Visionneuse et
  export sur le PC »).

## Onglet et cartes sur Android (sous-étape 08)

> Dans le code depuis la sous-étape 08. Design : M1 et M11 de `archive/document-scanning/design/`. Code :
> `res/layout/overview_tabs.xml`, `NotesOverviewFragment`, `OverviewPageFragment`, `NotesViewModel`, `MainActivity`
> (`setFabType`, `startNewNote`, `startNewDocument`), `presentation/view/main/` (`BaseNoteVH`, `DocumentCards.kt`,
> `NewDocumentBottomSheet`), `res/layout/recycler_base_note.xml`. Test : `DocumentsTabTest` (images Roborazzi
> `android/src/screenshots/DocumentsTabTest/`, en clair et en sombre).

### Onglet

- Troisième segment **Documents** (`OverviewTabDocuments`) à droite de Notes et Listes (D5), dans la vue d'ensemble et dans
  l'écran des notes masquées (M11 : un document masqué n'est listé que là, dans son onglet Documents, sa recherche, ses
  archives et sa corbeille). Chaque segment garde son compte. La barre du haut des notes masquées (et de leurs archives et
  corbeille) a un **cadenas** après la loupe (M11 1, A2 de 21e) : il les verrouille tout de suite et revient à l'écran d'où
  elles ont été ouvertes (`MainActivity.lockHiddenNotes`). Test : `HiddenNotesPadlockTest`.
- **Plus de coche** sur le segment choisi : trois libellés avec leurs comptes et une coche ne tiennent pas dans la largeur
  d'un téléphone ; le segment choisi se voit à sa couleur (comme dans la maquette). Marges des segments réduites à
  `ardoise_space_2` dans `overview_tabs.xml`.
- **Préférences** : `overviewTab` et `hiddenOverviewTab` gardent le nom du type (`NOTE`, `LIST`, et maintenant `DOCUMENT`) ;
  les anciennes valeurs se lisent comme avant, une valeur inconnue ouvre les notes (`NotesViewModel.toOverviewType`).
- Le bouton flottant suit l'onglet : **« Nouveau document »** (icône `add`) ouvre la feuille `NewDocumentBottomSheet`
  (Scanner, Images de la galerie, Fichier PDF, avec leur ligne d'aide : `Action.summaryResId` d'`ActionBottomSheet`). L'appui
  long du bouton propose aussi « Nouveau document ». Indication de la barre de recherche : « Rechercher dans vos documents »
  (la recherche porte sur tous les types, comme pour les listes).
- **Point d'entrée unique d'un nouveau document** : `MainActivity.startNewDocument(source: DocumentSource)` (`SCAN`,
  `GALLERY`, `PDF`) ouvre l'éditeur de document (09) sur un nouveau document, la source dans
  `EditActivity.EXTRA_DOCUMENT_SOURCE` ; l'éditeur la passe à `EditDocumentActivity.addPages` une fois le document créé, où
  le scan (10, 11) et les imports (13) se branchent. Un document laissé vide n'est pas gardé (règle des notes vides).
- **Note vide laissée par un éditeur tué** (A6 de 21e, 21b.5 ; A5 de 21b) : l'éditeur crée toute nouvelle note, liste ou
  document dans la base à son ouverture et ne supprime une note vide qu'à sa fermeture (`checkSave`) ; l'app tuée avant
  (système, arrêt forcé) laissait une carte « Empty note ». `EditorNewNotes` (`data/`) note l'id de chaque note créée par un
  éditeur (`NoteModel.createBaseNote`, fichier `noBackupFilesDir/editor-new-notes.txt`, les ids seuls) jusqu'à la fin de son
  éditeur (`NoteModel.onCleared`, ou une autre note chargée) ; au premier écran principal de chaque processus
  (`MainActivity`, après les migrations), celles qui sont restées vides (même règle que `NoteModel.isEmpty` : ni titre, texte,
  élément écrit, pièce jointe ni page ; lue et supprimée dans une transaction) sont supprimées, sauf la note d'un éditeur
  ouvert dans ce processus (restauré après la mort du processus, ouvert depuis un widget : `EditorNewNotes.opened`). Limite :
  un éditeur d'une autre tâche pas encore recréé (ouvert par un partage) perd sa note vide si l'écran principal s'ouvre avant
  lui ; il en crée alors une neuve (toast « Can’t find note »). Test : `EmptyNotesLeftByEditorsTest` (les trois types).
- Un document ouvert dans l'éditeur des notes reste un document quand l'éditeur est recréé (rotation, thème) :
  `EditActivity.onCreate` ne donne le type de l'éditeur au `NoteModel` que tant qu'aucune note n'est lue (défaut trouvé en
  08, test rouge avant la correction ; règle étendue en 09 à une note dans l'éditeur de document).

### Carte (M1, carte A)

- `BaseNoteVH`, sans nouvelle vue : à la place de l'image d'une note, le **haut de la page 1** (16:9, `TopCrop`, une
  transformation Glide qui garde le haut de l'image), chargé hors du fil principal par Glide comme les images des notes,
  jamais gardé en mémoire pour un document masqué (`skipMemoryCache`). L'image est le fichier montré de la page
  (`processed`, sinon `original` : `List<NotePage>.cardImage()`).
- **Badges** : en bas à gauche, icône `description` et nombre de pages (`List<NotePage>.pageCount` : les pages d'un PDF
  comptent chacune), sur le voile sombre (`page_count_badge`, teint du `scrim` du thème sombre dans les deux thèmes :
  `pageCountBadgeColor`, 64 % de la maquette `.cnt`, comme le PC, A3 de 21e ; c'était le voile léger des badges d'images,
  32 %) ; en bas à droite, « PDF » (`pdf_badge`) si le
  document contient un PDF importé : rouge aux mots blancs dans les deux thèmes, le `danger` / `on-danger` du thème clair
  (`pdfBadgeColors`, aussi pour l'étiquette « PDF » des pages ; la page dessous est toujours claire : MA32 de 21d, comme le PC).
- **PDF en première page** (13) : la première page du PDF, dessinée par `PdfRenderer` hors du fil principal, par Glide
  (`PdfPageModel`, `PdfCardImages` : un modèle et un décodeur ajoutés à chaque instance de Glide ; le dessin passe par le
  `PdfPageRenderer` de Koin, un faux dans les tests). Une page dont le fichier n'est pas encore arrivé garde la place
  `colorSurfaceContainerHighest` avec ses badges.
- **Texte** : celui du document s'il en a un ; sinon le début des **lignes lisibles** du texte reconnu des pages, en gris
  (`textColorTertiary`, ou la couleur du texte de la note atténuée sur une note colorée), lu par `DocumentCardTexts` dans les
  fichiers de texte (leurs mots disent les lignes lisibles), hors du fil principal ; gardé en mémoire (cache par noms des
  fichiers de texte, qui ne changent jamais), sauf pour un document masqué. Aucune ligne lisible : rien de plus avec un titre ;
  sans titre, le nom de son PDF ou « Scanné le 3 déc. » (voir « Lignes lisibles du texte reconnu »).
- **Recherche** : un document trouvé par le texte d'une page montre l'extrait de cette page autour du mot, surligné (comme le
  corps d'une note). Requêtes de 04 (`BaseNoteDao.getByKeyword`), inchangées. La carte d'un document qui a des pages est
  refaite à chaque mot (`BaseNoteAdapter.matchesKeyword` : le texte des pages n'est pas dans la note), même quand le mot
  donne la même liste de résultats, que `SearchResult.results` ne redonne pas (`SearchResult.keyword`, suivi par
  `SearchFragment`) : sans quoi une carte sans titre ni texte, liée avant le mot, gardait le début de la page 1 (A12 de
  21b, `DocumentsTabTest` « …without title nor text… »).
- Les autres listes (étiquettes, archives, corbeille, résultats de recherche) montrent la même carte, mêlée aux notes et aux
  listes (Q6). Les rappels gardent leurs lignes.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*DocumentsTabTest*'
./gradlew recordRoborazziDebug --tests '*DocumentsTabTest*'   # (verifyRoborazziDebug : vérifier)
```

- Glide et Koin sont des singletons d'une JVM de tests : `DocumentsTabTest` appelle `Glide.tearDown()` avant et après chaque
  test, et écrit les images des pages dans les dossiers de l'application que tient Koin (celle du premier test), pas dans
  ceux du contexte du test (sinon les cartes ne trouvent plus leurs pages à partir du deuxième test).
- La transition en fondu des images ne commence qu'au premier dessin : le test dessine l'écran une fois, puis avance
  l'horloge, avant la capture.

## Éditeur de document sur Android (sous-étape 09)

> Dans le code depuis la sous-étape 09. Design : M5 B, D, E, M9, M10 de `archive/document-scanning/design/`. Code :
> `presentation/activity/note/EditDocumentActivity.kt`, `presentation/view/note/document/` (`DocumentPagesUi.kt`,
> `DocumentPageViewer.kt`, `DocumentEditorTexts.kt`), `presentation/view/note/action/AddPagesBottomSheet.kt`. Tests :
> `DocumentEditorTest` (modèle, synchro, actions), `DocumentEditorScreenshotTest` (images Roborazzi
> `android/src/screenshots/DocumentEditorScreenshotTest/`, en clair et en sombre).

### Choix de construction (D18)

- **`EditDocumentActivity` étend l'éditeur des notes** (`EditNoteActivity`, ouvert pour lui, `EditActivity(Type.DOCUMENT)`) : le
  titre, le texte mis en forme (spans, « Aa », `FormattingActionModeCallback`, liens), les étiquettes, la couleur, les rappels,
  l'épinglage, l'archive, la corbeille, le masquage, la recherche dans la note, l'historique « Annuler », les règles de la synchro
  (tenir la note avant de la lire, seulement tant qu'il reste à enregistrer, `showStoredChange`, `NoteModel.write`) sont ceux
  des notes, sans copie. Les pages sont en **Compose dans l'écran en Views** (`ComposeView`) : la bande des pages en tête de
  `NoteHeader`, le texte reconnu sous `EnterBody`, la page ouverte par-dessus l'éditeur, dans la même fenêtre (celle d'une note
  masquée reste hors des captures ; pas de `Dialog` Compose, qui ouvrirait une autre fenêtre).
- **Thème** : `AppTheme(systemBars = false)` de Commons (paramètre ajouté en 09) : les barres système suivent la couleur de la
  note (`setColor`), pas le thème Compose. Sur une note colorée, les parties Compose prennent l'encre de la note
  (`DocumentInk`, `documentInk(noteInk)`), comme les contrôles en Views.
- Barre du haut : retour, épingler, « partager » (exporter, D8 : le partage du titre et du texte jusqu'à 15), plus d'options
  (`topActions`). Barre du bas : celle d'une note (ajouter, « Aa », couleur | annuler, rétablir) ; « ajouter » ouvre la feuille
  « Ajouter des pages » (M5 E). L'indication du texte est « Texte ».
- **Titre en gras** (graisse 700, `.edt` de la maquette ; A1 de 21e, Q3 réponse C) dans l'éditeur des trois types
  (`activity_edit.xml`, `textFontWeight` = `ardoise_weight_bold` sur le style `title` du design commun, qui est en 650) ; la puce
  « + Label » et la barre du bas restent. Test : `EditorTitleTest`. Le PC avait déjà son titre en gras (`documentTitle`, 700).

### Pages

- **Écrites tout de suite** par `DocumentPages` (`NoteModel.documentPages`, dans le contexte du modèle) : `movePage`,
  `deletePage`, et ce que 10 à 13 ajouteront (`changePages { add(it, pages) }`), puis montrées par `showStoredChange` : la
  version de la base est fusionnée avec ce que l'éditeur montre, son texte pas encore enregistré compris. Une page est dans
  le document dès qu'elle est ajoutée (Q1) ; l'enregistrement du texte fusionne avec elle (`NoteModel.write`), il ne l'écrase
  jamais. `NoteModel.pages` est porté par `NoteModel.shownPages` (`StateFlow`), que les parties Compose observent.
- **Fermeture** : `checkSave` relit d'abord la base (`showStoredChange`) : un document fermé juste après l'ajout d'une page
  n'est jamais pris pour un document vide (supprimé). Testé : rouge sans cette relecture.
- **Bande (M5 B)** : pages en grand (210/306 de la largeur comme la maquette, au plus 280 dp, format A4, haut de la page ; une
  page en paysage entière, avec des marges, A10 de 21b, comme dans la bande de la revue : `PageSheet`). Une page est une
  feuille de papier partout (`Modifier.paper()` : coins de 1 dp, filet noir à 10 % et ombre légère, `.pg` de la maquette,
  MA14 de 21d), pas une carte arrondie ; « 1 / N » (les pages d'un
  PDF comptent chacune : `firstPageNumbers`) et « Ajouter des pages ». Toucher une page l'ouvre ; **appui long puis glisser**
  change l'ordre (R2, `reorderable`) : l'ordre est écrit au lâcher (`DocumentPages.move`) ; au début du glisser,
  `requestDisallowInterceptTouchEvent` empêche la vue qui défile de prendre le geste.
- **PDF importé (M9)** : une entrée, un bloc (Q5) : une seule place dans la bande (icône PDF et étiquette « PDF », la page n'est
  sa première page dessinée depuis 13), son nom au-dessus de la bande (« contrat.pdf · pages 3 à 14 »). « Supprimer » de la
  revue retire la page du PDF montrée (confirmé, P9 de 21c : voir « Supprimer une page d'un PDF importé »). Ses outils de
  retravail sont grisés.
- **Indicateurs (M10 B)** : sous la page, « N · texte à refaire » (texte lu sur une autre image de la page : `needsText` avec
  un texte, D25), « N · traitement… » et « N · lecture du texte » (roue) : ces deux-là viennent de
  `EditDocumentActivity.pageWork`, calculé à partir de `DocumentScanner.processing` (10) et de
  `PageTextReader.readingPage` (12). Une page jamais lue ne dit rien.
- **Document vide (M9)** : zone en pointillés « Aucune page », « Scanner » (`addPages(SCAN)`) et « Importer » (la feuille
  « Ajouter des pages »).
- **Images** : décodées hors du fil principal, réduites à la taille montrée (`decodePage`, par flux : `BitmapFactory.decodeFile`
  sur un fil d'arrière-plan faisait tomber Robolectric en natif), gardées seulement dans la composition (rien d'un document
  masqué ne reste en mémoire). L'orientation EXIF n'est pas lue : la page traitée est déjà tournée (10).

### Page ouverte (M5 D) et texte reconnu

- « Page 2 sur 4 », **« Modifier »** (icône crayon de la barre du haut, juste à gauche de « partager » : A25 de 21b,
  demande de l'utilisateur ; A23 l'avait mis sous la page, à la place des outils), « partager » l'image de la page, la
  page (zoom à deux doigts, `zoomable`, page suivante d'un glissement, `HorizontalPager`), puis le
  panneau « Texte reconnu » (copiable, « Copier », langues et date de la lecture ; « Texte du PDF » pour un PDF). Retour ferme
  la page. « Modifier » (`EditDocumentActivity.editPage`) ouvre **la revue** (M4 A, la même qu'à la fin d'un scan) sur la
  page montrée, avec ses outils Gauche, Droite, Recadrer, Couleur, Supprimer (`PageTools`) et la bande de toutes les pages ;
  chaque outil écrit la page tout de suite (rien à enregistrer). En sortant de la revue (« Terminé », ×, Retour), on
  revient à la page ouverte, sur la dernière page montrée par la revue (`ScanReview(onPageShown)`, la page ouverte refaite
  même si c'est la même : `openedPageShown`), ou à l'éditeur si la page modifiée a été supprimée. Un PDF importé a aussi
  « Modifier » (sans « partager » : c'est alors la dernière icône de la barre). Les outils de la revue sont blancs (icône
  `ink`, libellé `ink-2`, `PageTool`, A20 de 21b ; « Couleur » ouvert sur `accent-soft`). Tests :
  `DocumentPageViewerTest.aPageOpenedHasEditInItsTopBarLeftOfShare`,
  `DocumentReviewTest.editOfAPageOpenedOpensTheReviewOnItThenComesBack` ; images `06_page_open_*`, `02_pdf_opened_*`.
  La page est posée sur le fond de l'écran (`bg`, le `well` de la maquette), pas sur une bande de `surface` (MA10 de 21d ;
  tests de 21d : `DocumentDesignTest`).
- **Titre, texte replié, barres de défilement** (A30 de 21b, demandes de l'utilisateur) : sur un PDF importé, le titre est
  son nom (coupé avec « … ») et dessous « Page X sur N », la page du document la plus visible (comme la visionneuse d'un PDF
  joint ; avant, « nom · pages 2 à 4 » sur une ligne, coupé en « nom… · pa… » par un nom long). Le panneau « Texte
  reconnu » est **replié à l'ouverture** (titre et chevron ; toucher le titre le déplie ou le replie, état
  gardé d'une page à l'autre, `rememberSaveable`) ; « Copier » n'est que dans le panneau déplié, sous le texte, à droite
  des langues et de la date, hors du défilement (A32 de 21b : « trop voyant » à côté du titre replié ;
  `DocumentPageViewerTest.copyIsInTheTextOfAPageUnfoldedOnly`) ; déplié, son texte (200 dp au plus) défile au doigt **depuis tout le
  panneau**, titre compris (`Modifier.scrollable` sur le panneau, sur le même `ScrollState` que le `verticalScroll` du
  texte). Barres de défilement discrètes (`Modifier.verticalScrollbar` de Commons, `ArdoiseScrollbar.kt` depuis 22b, pour un
  `LazyListState` ou un `ScrollState` : pouce de 4 dp, `ink-2` à 30 % au repos, 70 % pendant le défilement et 0,8 s après, jamais tenu) sur
  les pages d'un PDF (`PdfPagesColumn`, aussi dans la revue), sur la visionneuse d'un PDF joint et sur le texte déplié.
  Les pages (image ou PDF) sont dessinées pour la place qu'elles avaient d'abord, tant que la largeur ne change pas
  (`remember(maxWidth)`) : le panneau qui se déplie change la hauteur des pages à chaque image de son animation, et
  chaque page visible était redessinée pour chacune, grise entre deux (comme le clavier d'A29).
  Tests : `DocumentPageViewerTest` (`theTextOfAPageOpenedIsFoldedAtFirst`, `theWholePanelOfTheTextOfAPageScrollsIt`,
  `thePagesOfAPdfAndTheTextOfAPageHaveAScrollbar`, `aLongNameOfAPdfNeverCutsThePageShown`,
  `theTextOfAPdfUnfoldedDrawsNoPageAgain`),
  `PdfAttachmentViewerTest.theViewerHasAScrollbar` ; images `13_page_text_unfolded_*`. Sous Robolectric, le panneau déplié
  (taille animée par `animateContentSize`) n'est mis en page qu'à une entrée (un glisser) ou par
  `ViewRootForTest.measureAndLayoutForTest()`.
- **Page refaite puis relue** (A18 de 21b) : pendant que la page est refaite, la roue est sur la page ; pendant que son
  texte est relu, elle est dans le titre du panneau « Texte reconnu » (`PAGE_TEXT_WORKING_TAG`). Le panneau garde le texte
  montré (un peu estompé) tant que le nouveau n'est pas lu, fichier compris (la page nomme son nouveau texte avant que
  l'éditeur ait lu le fichier : le panneau disparaissait un instant et tout l'écran bougeait) ; le nouveau arrive en fondu
  et le panneau change de taille en douceur. Une page lue pour la première fois (sans panneau) garde la roue sur la page.
  Tests : `DocumentPageViewerTest`.
- **Lignes lisibles** (après la clôture) : le panneau de la page ouverte et le texte reconnu des pages ne montrent que les
  lignes lisibles, « Tout afficher » le reste (voir « Lignes lisibles du texte reconnu ») ; « Copier » copie ce qui est montré.
- **Texte reconnu des pages** (M5 B, sous le texte) : replié, le nombre de pages lues et les langues (codes de Tesseract
  traduits par `languageNames`) ; déplié, le texte de chaque page (« Page 3 »), en lecture seule et sélectionnable (Q4).
  Absent quand aucune page n'a de texte. Ouvert depuis un résultat de recherche dont les mots sont dans ce texte, il est
  déplié.
- **Recherche de la barre** (A2 de 21b, Q3) : elle compte et surligne aussi le texte reconnu des pages, après les résultats
  du texte du document (`EditDocumentActivity.highlightSearchResults`, `PageTextSearch`, `occurrencesOf`) ; le texte reconnu
  se déplie dès qu'il contient les mots, le résultat choisi y est surligné en plein (les autres en léger, comme dans le texte)
  et l'éditeur défile jusqu'à lui (`scrollToRecognizedText`, refait tant que la section se déplie, et quand l'écran change
  de hauteur tant que l'éditeur n'a pas pu défiler jusque-là : un résultat à la fin des pages, ouvert depuis la recherche de
  la liste, reste visible quand le clavier de la recherche s'ouvre ensuite, A11 de 21b ; oublié dès que l'utilisateur touche
  l'écran). Le titre n'est pas compté,
  comme dans une note. Image `10_search_in_pages_*`. Les fichiers de texte sont lus une fois (`NoteModel.readPageText`, ils ne changent jamais) ; un fichier pas encore arrivé
  par la synchro est relu au changement suivant des pages.

### Points d'entrée pour 10 à 13

- `EditDocumentActivity.addPages(source: DocumentSource)` : feuille « Ajouter des pages », zone « Aucune page », et la source
  d'un nouveau document (`EXTRA_DOCUMENT_SOURCE`, appelée une fois le document créé). Un écran posé sur l'éditeur (caméra,
  revue, page ouverte, recadrage) ferme le clavier et ôte le focus du texte (`hideKeyboardUnder`) : ouvert depuis la
  feuille, le clavier était à elle, et le système le rendait au texte resté focalisé quand elle partait, par-dessus la
  caméra (A31 de 21b ; test sur le Pixel 7, vrai clavier :
  `DocumentScanInstrumentedTest#theKeyboardIsClosedWhenTheScanOpens`, par `am instrument`). `SCAN` ouvre la caméra depuis 10 ;
  `GALLERY` et `PDF` ouvrent les sélecteurs du système depuis 13 (voir « Imports et partage sur Android »).
- `changePages { … }` pour écrire les pages, `rotate` / `crop` / `setColorMode` pour le retravail (faits en 11 :
  « Recadrage et revue sur Android ») ; les indicateurs viennent du scanner et du lecteur du texte (12 : « OCR sur
  Android »).
- **Sauvegarde « en quittant une note » (relevé de 07)** : pas de sauvegarde à chaque page ajoutée (un scan de 20 pages en
  lancerait 20). En quittant l'éditeur, `checkSave` lance de toute façon la sauvegarde partielle (`checkBackupOnSave`, même sans
  changement du texte), qui prend les fichiers des pages qui lui manquent (`toBackupFiles`).

### Correction (test rouge d'abord)

- **Supprimer pour de bon depuis l'éditeur** (`NoteModel.deleteBaseNote`) laissait les fichiers des pages (photo, page traitée,
  PDF, texte) : ils sont maintenant supprimés avec ceux des pièces jointes (`asAttachments`, pages de la base comprises ; un
  fichier qu'une autre note nomme reste). `DocumentEditorTest` : rouge avant, vert après.
- **Jamais de conversion par l'éditeur** : `NoteModel.setState` donne au modèle le type de la note lue dès que l'un des deux est
  un document ; une note ouverte dans l'éditeur de document reste une note (rouge avant).

### Essai sur le téléphone

```bash
# Une seule chaîne pour le shell du téléphone : les textes avec des espaces entre apostrophes
adb -s $PIXEL7_SERIAL shell "am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC \
  --es do document --es title 'Bail essai 09' --es body 'Signé le 3 octobre' --es pages 3 --es paper true \
  --es text 'Bail de location' --es pdf 4 --es tag essai"
adb -s $PIXEL7_SERIAL shell run-as com.klaver.notes cat files/sync-debug/result.json   # id, pages
```

`paper` = true dessine de vraies pages (sinon des octets au hasard, que seule la synchro lit) ; `pdf` est toujours un vrai
PDF de ses pages, complété jusqu'à `pdf-bytes` par un flux que rien ne dessine (`SyncDebugPdf`, A28 de 21b : des octets
au hasard, que le système ne lit pas, écrivaient `Parse Document failed` à chaque vue de ses pages) ; `page-rework` accepte aussi
`paper` (page « texte à refaire »).

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*DocumentEditorTest*' --tests '*DocumentEditorScreenshotTest*' --tests '*DocumentsTabTest*'
./gradlew recordRoborazziDebug --tests '*DocumentEditorScreenshotTest*'   # (verifyRoborazziDebug : vérifier)
```

- Les images d'une page ouverte demandent deux passages de `idle()` après `openPage` : la page s'affiche au premier, le
  panneau du texte au second.
- **Koin et les dossiers des tests** : Koin garde l'application du premier test de la JVM qui l'a démarré (ou de
  `WorkerFactoryTest`, qui le redémarre) ; les modèles des éditeurs liraient et supprimeraient alors les fichiers dans ses
  dossiers, avec ses ombres (« Cannot cast ShadowContextImpl to ShadowContextImplMedia » à la suppression d'un fichier, vu dans
  la suite complète). `koinOnThisApplication()` (`test/TestUtils.kt`) redémarre Koin sur l'application du test quand ce n'est
  pas elle : à appeler dans le `@Before` d'un test d'éditeur qui touche aux fichiers. Les images attendent aussi que les
  textes des pages soient lus (`EditDocumentActivity.pageTexts`).

## Caméra sur Android (sous-étape 10)

> Dans le code depuis la sous-étape 10. Design : M2 C (caméra), M11 (caméra refusée), M10 (« traitement… »), Q1. Code :
> `data/document/scan/` (`DocumentScanner`, `ScanJournal`, `ScanEngine.kt`, `ImageSegmentation.kt`,
> `PageSettingsConversions.kt`), `presentation/view/note/document/scan/` (`CameraScreen`, `CameraModel`, `CameraPreview`,
> `CameraPermission`, `QuadStabilizer`), `EditDocumentActivity` (`openCamera`, `closeCamera`, `finishScan`) ; dans
> `:scan-core`, `com.klaver.notes.scancore.PageCapture.kt` (`processCapture`, `decodeOriginal`, `ScanQuality`). Repris de
> FairScan : `CameraScreen`, `CameraViewModel`, `CameraPreview`, `CameraPermission`, `QuadStabilizer`, `ImageSegmentation`,
> `ImageProcessor` (en-têtes gardés, adaptations dites en tête de chaque fichier).

### Flux

1. « Scanner » (feuille « Ajouter des pages », zone « Aucune page », feuille « Nouveau document ») appelle
   `EditDocumentActivity.addPages(SCAN)`, qui ouvre la caméra **par-dessus l'éditeur, dans sa fenêtre** (`ComposeView`
   au-dessus de la page ouverte ; une note masquée reste hors des captures, le verrou de l'app reste celui de l'éditeur).
   Toujours sombre : `AppTheme(systemBars = false, dark = true)` de Commons (paramètre `dark` ajouté en 10, les couleurs lues
   dans un contexte de nuit) ; barres système claires sur fond sombre tant qu'elle est ouverte. Retour ferme la caméra, pas
   l'éditeur.
2. `CAMERA` est demandée **à l'ouverture de la caméra** (`rememberCameraPermissionState`), jamais avant (ni au démarrage, ni à
   l'ouverture d'un document). En attendant la réponse : écran noir avec « fermer ». Refusée : M11 (« Pas d'accès à l'appareil
   photo », « Autoriser l'accès », « Importer des images à la place ») ; refusée pour de bon (le système ne montre plus son
   dialogue : `shouldShowRequestPermissionRationale` faux après un refus, `cameraAccessAfterAnswer`) : « Ouvrir les réglages »
   (page de l'app dans les réglages du système). Relue au retour à l'écran. La caméra rouverte redemande (le système répond
   tout de suite « non » quand le refus est définitif).
3. Aperçu CameraX en 4:3 (`CameraXScanCamera`, liaisons de FairScan : aperçu, analyse RGBA, capture 4400 × 3300 au plus,
   `MINIMIZE_LATENCY`), lié au cycle de vie de l'éditeur : arrêté quand l'éditeur s'arrête, rouvert à son retour, délié à la
   fermeture de la caméra. L'aperçu est une `TextureView` (`PreviewView` en mode « compatible », `scanPreviewView`) : CameraX
   garde sa surface jusqu'à ce que la caméra l'ait lâchée ; une `SurfaceView` (mode « performance », celui de FairScan)
   perdait la sienne avec la vue de la caméra, cachée avant l'arrêt de la caméra (« dequeueBuffer: BufferQueue has been
   abandoned » dans le journal, A22 de 21b, `CameraPreviewTest`). La caméra est liée **une fois** par ouverture
   (`CameraXScanCamera.BoundPreviewView` : l'effet lie la vue pour laquelle il a été lancé, jamais celle lue dans l'état
   depuis ; avant, à chaque ouverture sauf la première du processus, le fournisseur de CameraX déjà prêt, l'effet lancé
   avant la vue la trouvait faite et la liait, puis l'effet relancé pour la vue la reliait : trois `ImageReader` jetés
   aussitôt, une salve de lignes `ConsumerBase` à l'ouverture, A24 de 21b, `CameraPreviewTest`). Les trois lignes
   « ConsumerBase … abandonLocked: ConsumerBase is abandoned! » (`ImageReader-640x480f23…`, `…f1…`,
   `ImageReader-4080x3072f21…`) restent à chaque **fermeture**, et seulement là (celles de l'analyse parfois un instant
   plus tard, sur un autre fil) : elles viennent d'Android 17 (`ImageReader.close()` seul les écrit, une ligne par lecteur : mesuré
   avec trois `ImageReader` nus, sans CameraX ; A33 de 21b), pas de l'app. Journal de tout le cycle de la caméra, debug seulement :
   `CameraLog` (tag `NotesCamera`) ; référence minimale lancée par adb : `CameraReferenceActivity` (`src/debug`). Toucher l'aperçu fait la mise au point. L'aperçu est entier, jamais rogné ni étiré (il montre la
   photo qui sera prise) ; en portrait il est posé sur la bande des pages, et fermer, le titre, la torche, « Page détectée »
   et le déclencheur sont **par-dessus** lui, comme la maquette M2 C (A19 de 21b) ; la place qui reste sur un écran plus haut
   que l'aperçu est en haut, en noir. La bande et « Terminer · N » restent dessous, sur le fond sombre. Couleurs de la
   maquette : l'icône de « Page détectée » et la roue de la bande en blanc (`ink`), pas de l'accent (A20) ; le cadre de la
   page reste de l'accent, l'aperçu autour d'elle sous un voile noir de 18 % (la page ressort, MA5 de 21d) ; une page en
   traitement dans la bande est sous un voile de 55 % (MA3) ; « Terminer · N » est un bouton moyen
   (`ArdoiseButtonSize.Medium`, control-md, 40 dp : petit à MA7, agrandi à la demande de l'utilisateur, A34 de 21b) et le
   bouton rond de la galerie fait 56 dp (`ArdoiseSizes.fab`, fermer et la torche 48 dp). Tests : `CameraScreenTest`.
4. **Analyse en direct** (`CameraModel.liveAnalysis`, `OpenCvFrameAnalyzer`) : chaque image de l'analyse passe par la
   segmentation (LiteRT, `ImageSegmentationService`, modèle chargé à son premier usage) puis `detectDocumentQuad`
   (`LIVE_ANALYSIS`) ; le cadre est tourné comme l'aperçu et montré quand il est resté en place trois images
   (`QuadStabilizer`), avec « Page détectée ». Le cadre dessiné glisse vers le nouveau (comme FairScan) puis s'arrête.
5. **Déclencheur** : l'aperçu est figé le temps de la photo (`CaptureState.Capturing`), une seule photo à la fois, et
   s'assombrit un court instant (un éclair de 0,3 s, lancé à chaque photo par un `DisposableEffect` dans une portée à lui :
   la photo arrivée avant la fin ne l'arrête plus à mi-chemin ; avant, l'aperçu restait sombre jusqu'à la photo suivante, A17
   de 21b). La photo
   est le **JPEG de la caméra tel quel** (`ImageProxy`, plan JPEG ; un autre format serait encodé en JPEG 95), avec sa rotation
   (`imageInfo.rotationDegrees`) et les mesures optiques de FairScan (focale, capteur, distance de mise au point).
6. **La photo devient une page tout de suite** (`DocumentScanner.addCapture`) : fichier `Images/<uuid>.jpg` parmi les pièces
   jointes, page ajoutée à la fin du document par `DocumentPages.add`, **sans fichier traité** et avec ses réglages de prise
   de vue (`PageSettings` : `rotation`, `sourceWidth`, `sourceHeight`, focale, capteur, distance). L'éditeur la montre par
   `storedSignals` comme toute version écrite dans la base.
7. **Traitement en fond**, une page à la fois, dans une portée de l'application (pas celle d'un écran : il continue caméra et
   éditeur fermés, tant que l'app vit) : photo décodée **sans son orientation EXIF** (`decodeOriginal`), segmentation sur une
   copie réduite (1024 px), `processCapture` de `:scan-core` (cadre, perspective, amélioration dans le mode de couleur
   automatique, rotation), en **qualité haute** (`ScanQuality.HIGH` : 4 Mpx, JPEG 80, PNG en noir et blanc ; D31). Le
   fichier traité est posé par `DocumentPages.finishProcessing` (seulement si la page est là et n'a pas encore de fichier
   traité ; sinon il est supprimé), avec les réglages complétés : `quad` (normalisé, sur la photo, avant rotation ; `null`
   si aucune page n'est trouvée : la page est la photo entière, réduite et tournée), `autoColorMode` ; `colorMode` reste
   `null` (automatique). Pendant ce temps : « N · traitement… » sous la page dans l'éditeur (`pageWork`, suivi de
   `DocumentScanner.processing`) et une roue sur la page dans la bande de la caméra. **Une fois traitée**, la page (recadrée,
   redressée) s'affiche **en grand par-dessus l'aperçu** 1,5 s, puis descend dans la bande en rapetissant (A4 de 21e,
   10.2, « vignette agrandie brève » ; A2 de 21f : 1,5 s, entrée animée, aperçu assombri) : elle entre en grandissant
   depuis 85 % et en apparaissant (300 ms, courbe d'entrée du design commun) pendant que l'aperçu s'assombrit sous elle (`scrim`
   du design commun, qui s'efface quand elle descend) ; `CameraModel.onPagesProcessed` / `shownProcessed` (chaque page une fois, la
   dernière quand plusieurs finissent ensemble, effacée à la fermeture), `ProcessedPagePreview` de `CameraScreen` (sous les
   boutons : le déclencheur reste actif, rien n'attend l'aperçu). Tests : `CameraModelTest`, `CameraScreenTest` (dont
   `aPageProcessedComesIn` : chorégraphe en pause, sinon Robolectric passe toute l'animation d'un coup),
   `DocumentCameraTest`, images `CameraScreenScreenshotTest/08_processed_page_*`.
8. **« Terminer · N »** (N : pages prises depuis l'ouverture de la caméra) appelle `EditDocumentActivity.finishScan(pageIds)`
   et ferme la caméra ; « Terminer » est **grisé sans page** (A5 de 21e, 10.3 : il fermait alors la caméra ; × ferme). Fermer
   (×) ou Retour : les pages prises restent (Q1).
9. Le bouton d'import (`add_photo_alternate`) et « Importer des images à la place » appellent `addPages(GALLERY)`
   (sélecteur de photos du système depuis 13) ; les images choisies ferment la caméra et ouvrent la revue sur elles.

### Où vit un scan en cours, nettoyage

- **Pas de session de scan** (Q1) : le scan en cours, c'est le document lui-même. Une page prise et pas encore traitée est
  une page qui attend (`NotePage.awaitsProcessing` : image, `processed == null`, `settings != null`). Une image importée
  (13) en est une aussi : elle est traitée comme une photo. Une image gardée telle quelle, jamais traitée, n'a **pas** de
  `settings` (sinon elle serait prise pour une page à traiter).
- **Reprise** : une page qui attend (l'app arrêtée avant la fin de son traitement) est traitée de nouveau quand son document
  s'ouvre (`DocumentScanner.resume`, appelé par l'éditeur à chaque changement des pages). Un traitement qui échoue (photo
  illisible, mémoire, natifs) est journalisé sans contenu ; la page garde sa photo (montrée telle quelle) et n'est pas
  retentée avant le redémarrage de l'app.
- **Fichiers orphelins** : un fichier écrit avant qu'une page le nomme (photo avant `add`, page traitée avant
  `finishProcessing`) est inscrit dans un petit journal (`ScanJournal`, `noBackupFilesDir/scan-journal.txt`, des noms
  seulement) jusqu'à ce qu'une page le nomme ou qu'il soit supprimé. `DocumentScanner.cleanUp` (à la première photo de chaque
  lancement de l'app) supprime ceux du journal qu'aucune note ne nomme (`deleteAttachments`, qui garde tout fichier nommé),
  rien si la base n'est pas là. Écrire un fichier et le faire nommer se font sous un même verrou : le nettoyage ne voit
  jamais un fichier en cours.
- Un document supprimé pendant la prise : la photo n'est pas gardée (fichier supprimé, `addCapture` rend `null`, « La photo
  n'a pas pu être prise »). Une page retirée pendant son traitement : le fichier traité est supprimé.

### Orientation : jamais l'EXIF

`PageSettings.rotation` se compte **depuis les pixels du fichier d'origine**. Selon le téléphone, la caméra écrit aussi son
orientation dans l'EXIF du JPEG, ou tourne elle-même les pixels (`rotationDegrees` vaut alors 0) ; le test instrumenté
journalise ce que fait le Pixel 7 (« EXIF orientation »). La photo se décode toujours
**sans** l'appliquer (`decodeOriginal` de `:scan-core`, `IMREAD_IGNORE_ORIENTATION` ; `BitmapFactory` l'ignore déjà),
sinon elle serait tournée deux fois. `decodeJpegOrPng` de FairScan, lui, l'applique : **ne pas** l'utiliser pour une photo
d'origine (le PC en 19 non plus). La bande de la caméra montre une page en traitement tournée de `settings.rotation`.

### Passage vers 11 (recadrage, revue)

Fait en 11 : voir « Recadrage et revue sur Android ». `finishScan(pageIds)` ouvre la revue sur la première page prise ;
chaque page a dans ses `settings` le cadre trouvé sur sa photo (`quad`, `null` : aucun cadre trouvé), sa rotation, son
`autoColorMode` et ses mesures optiques (conversions : `PageSettingsConversions.kt`).

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :scan-core:test --tests '*PageCaptureTest*'                    # la page d'une photo, commune aux deux apps
./gradlew testDebugUnitTest --tests '*DocumentScannerTest*' --tests '*CameraModelTest*' --tests '*QuadStabilizerTest*' \
  --tests '*CameraPermissionTest*' --tests '*DocumentCameraTest*' --tests '*CameraScreenScreenshotTest*'
./gradlew recordRoborazziDebug --tests '*CameraScreenScreenshotTest*' --tests '*DocumentCameraTest*'   # (verify…)
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.DocumentScanInstrumentedTest
```

- Sur la JVM, LiteRT, OpenCV et CameraX sont des faux : `CaptureProcessor`, `FrameAnalyzer`, `ScanCamera` (et
  `ScanCameraControl`) sont des interfaces, données par Koin (`scanModule`) ; `DocumentCameraTest` les remplace par
  `loadKoinModules` et remet `scanModule` après chaque test. Ses scénarios tiennent dans peu d'éditeurs : un éditeur ouvert
  sous Robolectric reste en mémoire jusqu'à la fin de la JVM (environ 9 Mo ; cause non trouvée, à chercher en 22) : la suite
  complète dépassait le tas de 512 Mo par défaut, porté à 1 Go (`android/build.gradle.kts`, `unitTests.all`), puis à 1,5 Go avec les tests de 21d (`OutOfMemoryError` de
  `RestoreImportKilledTest` dans la suite complète à 1 Go ; les pages pas dessinées venaient sans doute du répartiteur de Compose
  bloqué, voir « Environnement des tests Robolectric »).
- Les roues « traitement… » (`WorkIndicator`) restent immobiles quand les animations du téléphone sont coupées ; les tests
  de la caméra les coupent (`ANIMATOR_DURATION_SCALE = 0`) : une roue qui tourne empêche le looper de Robolectric de se
  vider (test bloqué sans fin).
- `DocumentScanInstrumentedTest` (Pixel 7) : segmentation et traitement réels sur deux photos de référence de FairScan
  (`android/src/androidTest/assets/scan/`, réduites à 1050 × 1400), analyse en direct sur une image tournée, et la caméra de
  l'éditeur (ouverte, arrêtée puis reprise avec la torche, déclencheur pressé par UI Automator, page ajoutée puis traitée,
  « Terminer »). La photo est ce qu'il y a devant le téléphone : elle reste dans l'app, personne ne la regarde, et les
  données de l'app sont effacées après le test.

## Recadrage et revue sur Android (sous-étape 11)

> Dans le code depuis la sous-étape 11. Design : M3 B (recadrage), M4 A (revue), Q1 (pas de reprise), Q3 (les mêmes outils
> à la fin du scan et dans l'éditeur). Code : `:scan-core` `com.klaver.notes.scancore.PageRework.kt` (`reworkPage`,
> `detectPage`, `WHOLE_IMAGE`) ; Android `data/document/scan/` (`DocumentScanner.rework` et `detect`, `ReworkResult`,
> `PageReworker` et `OpenCvPageReworker` dans `ScanEngine.kt`), `DocumentPages.reworkProcessed`,
> `presentation/view/note/document/` (`ScanReview.kt`, `PageTools` et `PageTool` dans `DocumentPageViewer.kt`, `crop/` : l'écran,
> la loupe, `PageCrop` ; depuis 19, ce qui n'est pas l'écran est commun avec le PC dans `scan-core/src/crop/` : `PageFrame`,
> `QuadEditingHandler`, `QuadCoordinateUtils`, `CropScreenState`, `Rotation`, conversions des réglages, `reworkPhoto`,
> `awaitsProcessing`),
> `EditDocumentActivity` (`openReview`, `closeReview`, `rotate`, `setColorMode`, `crop`, `applyCrop`, `detectPage`,
> `closeCrop`). Repris de FairScan (en-têtes gardés, adaptations dites en tête de chaque fichier) : `CropScreen`,
> `CropScreenState`, `QuadEditingHandler`, `QuadOverlay`, `MagnifyingGlass`, `QuadCoordinateUtils`, `Rotation`, et
> `processedImage` (`ImageProcessor.kt`) pour `reworkPage`.

### Flux

1. « Terminer · N » de la caméra appelle `finishScan(pageIds)` : la caméra se ferme et la **revue** (M4 A) s'ouvre sur la
   première page prise, par-dessus l'éditeur, dans sa fenêtre (`ComposeView`, au-dessus de la page ouverte ; thème de
   l'app). Sans photo, la caméra se ferme seulement.
2. Revue : titre du document (« Nouveau document » sans titre), la page en grand sur le fond de l'écran (zoom, glisser vers
   la suivante), « 2 / 3 » en blanc sur une pastille sombre posée sur le haut de la page (numéros du document : un PDF compte
   toutes ses pages ; « N · traitement… » dans la même pastille et une roue tant qu'elle est traitée), les outils
   (`PageTools`), un filet, la bande de **toutes** les pages du document (toucher : choisir, la page choisie entourée à
   2 dp d'elle comme l'anneau de focus du design commun ; appui long puis glisser : l'ordre, écrit au lâcher par
   `DocumentPages.move` ; tuile « + » en pointillés : la feuille « Ajouter des pages »), puis « Scanner
   encore » (`openCamera`, la caméra par-dessus la revue ; « Terminer » rouvre la revue sur les nouvelles pages) et
   « Terminé » (ou ×, ou Retour) qui ferme la revue sur le document : les pages y sont déjà (Q1), rien à enregistrer.
3. Outils de la revue, atteints aussi par « Modifier » d'une page ouverte de l'éditeur (Q3 ; A23 de 21b : la page ouverte
   n'a plus que ce bouton) : Gauche et Droite (un quart de tour,
   icônes `rotate_90_degrees_ccw` / `_cw` de Commons comme la maquette, aussi au recadrage),
   Recadrer, Couleur (montre sous les outils le choix Auto | Couleur | Gris | N&B, `ArdoiseSegmentedControl` de Commons,
   le mode de la page choisi ; reste ouvert pour comparer jusqu'à un nouveau toucher ou un changement de page),
   Supprimer (confirmé). Un PDF importé n'a que Supprimer (Q5).
4. **Recadrage** (M3 B), toujours sombre, par-dessus la revue et la page ouverte : la photo d'origine (réduite à 2048 px,
   décodée sans son EXIF, comme `decodeOriginal`) tournée comme la page, le cadre, des poignées aux quatre coins et au
   **milieu des bords** (un bord se tire en entier, perpendiculairement à lui-même ; un coin passe avant un milieu
   proche), la **loupe** fixe dans le coin diagonalement opposé au doigt (réticule, cadre dedans ; elle reste une seconde
   après le lâcher, comme FairScan). Outils : Pivoter à gauche et à droite (la photo et le cadre tournent), Détecter
   (segmentation LiteRT puis `detectPage` ; « Aucune page trouvée sur la photo » sinon), Image entière. « Annuler » (ou ×,
   ou Retour) ne change rien ; « Appliquer » refait la page si le cadre ou la rotation a changé. Une page qui attend son
   premier traitement ne s'ouvre pas au recadrage (« Cette page est encore en traitement » : son cadre n'est pas encore
   trouvé).

### Une page refaite depuis sa photo

- **Toujours depuis l'original**, jamais depuis la page traitée : `DocumentScanner.rework(noteId, pageId, change)` lit la
  page dans la base, applique `change` à ses `settings` (une image gardée telle quelle part de `PageSettings()`), refait
  la page (`PageReworker`, OpenCV : `reworkPage` de `:scan-core`, `ScanQuality.HIGH`, D31), écrit le nouveau fichier
  sous un nom neuf (journal du scan, comme une photo) puis `DocumentPages.reworkProcessed` : **seulement si la page est
  encore celle qui a été lue** (même `processed`, mêmes `settings`), sinon le fichier est supprimé et tout recommence
  depuis la page telle qu'elle est maintenant (reçue d'un autre appareil entre-temps), trois fois au plus. L'ancien
  fichier traité est supprimé par `DocumentPages` (sauf s'il est encore nommé).
- **Une à la fois, dans l'ordre demandé**, dans la portée du scanner (elle continue si l'éditeur se ferme) : deux
  « Droite » de suite font un demi-tour, chacune partant de la page écrite par la précédente. Une photo qui attend son
  premier traitement est traitée d'abord, puis changée. Pendant le travail, la page est dans `DocumentScanner.processing`
  (« traitement… » sous la page, roue sur la page en grand).
- Résultat (`ReworkResult`) : `DONE` (l'éditeur montre la page), `UNCHANGED` (mêmes réglages), `GONE` (page ou document
  disparu, ou PDF), `NO_ORIGINAL` (« La photo de cette page n'est pas encore sur ce téléphone » : pas encore reçue par la
  synchro), `FAILED` (« La page n'a pas pu être retravaillée », journalisé sans contenu).
- **Règle de `reworkPage`** (la même sur le PC en 19) : cadre `quad` sur la photo avant rotation, `null` = aucun cadre ;
  mode = `colorMode` du réglage, sinon `autoColorMode`. Sans cadre **et** sans mode choisi, la page est la photo entière
  réduite et tournée, sans amélioration : exactement ce que `processCapture` donne sans cadre (test : mêmes octets). Avec
  un mode choisi, ou un cadre (« Image entière » écrit le cadre de toute la photo, `WHOLE_IMAGE`), la page passe par
  `extractDocument` et l'amélioration de ce mode. Mêmes réglages que la caméra = même page (`PageReworkTest`). Le
  recadrage d'une page sans cadre qui n'est que tournée garde `quad = null` (`PageCrop.change`).
- **Texte reconnu (12)** : rien à appeler. Le texte reste (la recherche trouve toujours la page) et la page est « à
  refaire » d'elle-même : son empreinte (`processed`) a changé (`NotePage.needsText`). `PageTextReader` la relit dès que
  le scanner l'a rendue (« N · texte à refaire » s'affiche d'ici là sous une page qui avait un texte).
- Les réglages changés sont synchronisés avec la page (`processed` et `settings` vont ensemble, voir « Fusion des
  pages »).

### Reprise d'un scan

Aucune (Q1) : chaque photo est une page du document dès qu'elle est prise (10). Pas d'écran `ResumeScanScreen`.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :scan-core:test --tests '*PageReworkTest*' --tests '*PageCaptureTest*'   # la page refaite, commune aux deux apps
./gradlew testDebugUnitTest --tests '*DocumentScannerTest*' --tests '*DocumentReviewTest*' \
  --tests '*document.crop.*' --tests 'com.klaver.notes.documentcrop.*' --tests '*ScanReviewScreenshotTest*' \
  --tests '*CropScreenScreenshotTest*'
./gradlew recordRoborazziDebug --tests '*ScanReviewScreenshotTest*' --tests '*CropScreenScreenshotTest*'   # (verify…)
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.DocumentReworkInstrumentedTest
```

- Tests repris de FairScan : `EditPageScreenStateTest` (les deux tests des bords tiennent de nouveau un bord, FairScan les
  avait retirés), `QuadEditingHandlerTest` (et les milieux des bords), `QuadCoordinateUtilsTest`, `MagnifyingGlassTest`
  (placement dans le coin opposé au lieu d'au-dessus du doigt), `RotationTest`. Depuis 19, tous sauf `MagnifyingGlassTest` sont
  dans `scan-core/src/cropTest/` (paquet `com.klaver.notes.documentcrop`, avec `PageFrameTest`, l'ancien `PageCropTest`) et
  tournent dans les tests des deux apps.
- `DocumentReviewTest` (Robolectric, un seul éditeur pour toute l'histoire : un éditeur reste en mémoire jusqu'à la fin de
  la JVM) ; les images (`ScanReviewScreenshotTest`, `CropScreenScreenshotTest`) composent les écrans seuls.
- `rememberPageBitmap` décode tout de suite en mode inspection (`LocalInspectionMode`, aperçus et images des tests) : un
  autre fil ne finirait pas avant la capture.
- Photos de référence (`fairscan-img01.jpg`, `fairscan-img02.jpg`) : depuis 19 dans `scan-core/src/fixtures/scan/`, assets des
  tests instrumentés (même chemin `scan/…`) et ressources des tests de `:scan-core` et du PC.
- `DocumentReworkInstrumentedTest` (Pixel 7, déverrouillé ; sans caméra) : OpenCV et LiteRT réels sur une photo de
  référence de FairScan (page refaite à l'identique, tournée, en N&B, « Détecter » ; environ 150 ms par page refaite,
  220 ms pour « Détecter »), puis la revue et le recadrage dans l'éditeur, une photo de référence ajoutée comme la caméra
  l'ajoute.

## OCR sur Android (sous-étape 12)

> Dans le code depuis la sous-étape 12. Design : M10 B (indicateurs sous la vignette, ligne « Texte : N page(s) sur M »,
> « Annuler », barre). Code : `data/document/ocr/` (`PageTextReader`, `PageTextWorker`, `TextRecognizer`, `OcrImage`,
> `TesseractTextRecognizer`, `OcrLanguages`), `DocumentPages.writeReadText`, `BaseNoteDao.getDocumentPages`,
> `SyncDao.observeAttachmentCount`, `EditDocumentActivity` (`textReading`, `cancelReading`, `pageWork`),
> `DocumentPagesHeader` (`TextReadingLine`). Repris de FairScan (en-têtes gardés, adaptations dites en tête de chaque
> fichier) : `OcrService` (→ `TesseractTextRecognizer`) et `OcrLanguageRepository` (→ `OcrLanguages`, sans DataStore).

### Langues (D12)

- `fra` et `eng` sont dans l'APK (`assets/tessdata/`, téléchargés au build, 02) ; Tesseract lit des fichiers : elles sont
  copiées une fois dans `noBackupFilesDir/ocr/tessdata/` (`OcrLanguages`), hors des pièces jointes (ni synchro, ni
  sauvegarde de Notes, 07) et hors de la sauvegarde du système. Copiées de nouveau quand l'app est mise à jour (repère
  `embedded-version` : `longVersionCode` et `lastUpdateTime`) ou quand un fichier manque ; copie dans un fichier
  temporaire puis renommage.
- Langues lues : toutes celles installées (embarquées et téléchargées en 16, seulement les codes que l'app connaît),
  **celle du téléphone d'abord** (Tesseract préfère sa première langue), puis les autres par leur code : `fra+eng` sur un
  téléphone en français. Pas de choix à part (design M7 A, voir « Langues téléchargées (sous-étape 16) »).

### Quelles pages, quand

`PageTextReader` (Koin, `scanModule`, démarré par `NotesApplication` dans le processus de l'app, comme `SyncManager`) lit
**toute page dont `needsText` est vrai** dans les documents hors de la corbeille (`BaseNoteDao.getDocumentPages`), une à la
fois :

- page traitée après la caméra (10), page retravaillée ici ou sur le PC (11, D25), deuxième image d'une page fusionnée
  (06), image importée telle quelle (13), pages sans texte d'un PDF importé (D36, voir plus bas) ;
- **jamais** une photo qui attend son traitement (`awaitsProcessing` : on ne lit pas l'original), ni une page sur laquelle
  le scan travaille (`DocumentScanner.processing`, retravail compris) : lue dès qu'il a fini ;
- seulement si le fichier montré est sur le téléphone (une page reçue avant ses fichiers est lue quand ils arrivent) ;
- le document de l'éditeur ouvert passe en premier (`attach`).

Le lecteur regarde de nouveau les pages à chaque changement des notes (`SyncDao.observeRevision`), à chaque fichier mis
en place (`observeAttachmentCount`, compte de `AttachmentHash`) et quand le scan rend une page (`busy`), au plus une fois
toutes les 300 ms. Une page enlevée ou changée pendant sa lecture, ou son document supprimé : la lecture est arrêtée
(`TessBaseAPI.stop`, voir « Tesseract »). Rien n'est écrit dans le journal sur le contenu (seulement le nombre de mots).

**En fond (D25)** : sans notification ni service de premier plan, la même règle que `SyncManager`. Tant que l'app vit, la
lecture continue dans sa portée (comme le traitement de la caméra). Quand l'app n'est pas à l'écran et qu'il reste des
pages (l'app quittée pendant une lecture, une page reçue par la synchro périodique), un travail WorkManager ordinaire
`PageTextWorker` (nom unique `com.klaver.notes.PageText`, `KEEP`, contrainte « batterie pas faible », créé par Koin :
`workerOf(::PageTextWorker)` dans `workerModule`) attend que tout soit lu, 9 min au plus, puis `retry` s'il en reste.
Ce n'est pas un travail « expedited » (pas urgent). `NotesApplication.onActivityStarted` / `onActivityStopped` disent au
lecteur si l'app est à l'écran.

### Écriture

- Le résultat est un `PageTextFile` (`engine = "tesseract"`, `languages = "fra+eng"`, une `PageTextContent` par page : le
  texte, `width` et `height` de l'image lue, les mots et leur boîte), écrit par **`DocumentPages.writeReadText(noteId,
  from, …)`** : seulement si la page a encore l'empreinte **et le texte** qu'elle avait quand la lecture a commencé. Sinon
  (`CHANGED`) le résultat est jeté, son fichier supprimé, et la page est relue si elle doit l'être (nouvelle empreinte).
  Un texte écrit entre-temps par un autre chemin (synchro, import d'un PDF en 13) n'est donc jamais écrasé.
- Écrire le texte ne date pas le document (04). Le fichier de texte est indexé tout de suite (recherche) et part par la
  synchro comme une pièce jointe (06).
- **Note tenue par un éditeur** (`NotesBeingEdited`) : si c'est l'éditeur de ce document, ouvert dans l'app (`attach`
  par `EditDocumentActivity`, jusqu'à `onDestroy`), le texte est écrit pour lui (`byEditor = true`) : l'éditeur le montre
  par `storedSignals` et son enregistrement fusionne avec lui (`NoteModel.write`), comme les pages qu'il ajoute
  lui-même. Sinon `HELD` : le résultat est gardé en mémoire et réécrit quand une note est rendue
  (`NotesBeingEdited.addListener`), avec les mêmes conditions.
- **PDF importé (D36)** : on lit seulement ses pages sans texte : celles dont la `PageTextContent` du fichier de texte a
  `origin = NONE` (ou manque) ; toutes s'il n'a pas encore de texte. Rendu par `PdfRenderer` à 300 ppp (4,2 Mpx au plus),
  sur fond blanc. Le texte pris dans le PDF est gardé tel quel, les pages lues ont `origin = OCR`, `partial` devient
  faux. La lecture du texte ne change jamais le PDF (D4 ; seule la suppression d'une de ses pages, P9 de 21c, le réécrit sans elle). Fait ainsi en 13 : le texte extrait à l'import a
  `origin = NONE` (texte vide) pour chaque page sans texte, et `partial = true`.
- Une page illisible (pas une image, natifs absents, mémoire) ou dont la lecture a été annulée n'est pas relue avant le
  prochain démarrage de l'app, sauf si son image change (`skipped`, par page et empreinte). Sans langue installée, rien
  n'est lu.

### Tesseract

- `TesseractTextRecognizer` : une seule `TessBaseAPI`, sur un fil à lui (`TessBaseAPI` n'est pas sûre entre fils),
  gardée entre deux pages et libérée quand il n'y a plus rien à lire (`release`). Annulée, la lecture appelle
  `TessBaseAPI.stop()` : la reconnaissance se lance par `getHOCRText(0)`, qui passe le moniteur que `stop()` annule
  (`getUTF8Text` ne le passe pas), puis le texte et les mots sont lus sur le résultat.
- Image donnée à Tesseract : 4,2 Mpx au plus (`inSampleSize` en puissance de 2) : une page en haute qualité (4 Mpx) entière,
  une page en noir et blanc (16 Mpx) ou une photo à moitié de sa taille, comme FairScan pour le noir et blanc ; en
  ARGB_8888. L'orientation EXIF n'est pas lue (la page montrée ne l'applique pas non plus).
- Texte : `getUTF8Text()` entier (tous les mots, lignes et paragraphes de Tesseract) ; mots de la couche de texte :
  ceux de confiance > 50, avec la boîte de leur ligne (règle de FairScan, `OcrTextBox`).
- Mesures sur le Pixel 7 : voir les notes de la sous-étape 12 (`archive/document-scanning/document-scanning/12-android-ocr.md`).

### Éditeur (M10 B)

- `pageWork` de `EditDocumentActivity` est calculé : `PROCESSING` pour les pages de `DocumentScanner.processing`,
  sinon `READING` pour la page que lit `PageTextReader` (`readingPage`) : « N · lecture du texte » et une roue. Une page
  en attente de lecture qui avait un texte garde « N · texte à refaire » ; une page jamais lue ne dit rien. Pas de
  message en plus pour « texte à refaire ».
- Sous la bande, pendant la lecture des pages du document (`PageTextReader.progress`, `TextReading`) : « Texte : 1 page
  sur 3 » (les pages d'un PDF comptent chacune, compte remis à zéro quand plus rien n'est à lire), « Annuler »
  (`cancelReading` → `PageTextReader.cancel` : les pages de ce document ne sont plus lues avant le prochain démarrage,
  sauf une page dont l'image change) et une barre (`ArdoiseProgressIndicator` linéaire : l'accent sur sa piste, sans l'écart
  ni le point d'arrêt de Material 3, changé dans Commons, MA19 de 21d).
- `setPageWork` (point d'entrée de 09) est retiré : l'état vient du scanner et du lecteur.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*PageTextReaderTest*' --tests '*OcrLanguagesTest*' --tests '*WorkerFactoryTest*' \
  --tests '*DocumentEditorTest*' --tests '*TextReadingScreenshotTest*'
./gradlew recordRoborazziDebug --tests '*TextReadingScreenshotTest*'   # (verifyRoborazziDebug : vérifier)
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.PageTextInstrumentedTest
```

- Sur la JVM, Tesseract est un faux (`TextRecognizer`) : `PageTextReaderTest` (quelles pages, écriture conditionnée,
  page changée ou enlevée pendant la lecture, éditeur qui tient la note, éditeur du document, PDF, annulation, travail
  en fond par `work-testing`, après le scan), `DocumentEditorTest` (lecture pendant que l'éditeur est ouvert, texte tapé
  gardé, « Annuler »), `TextReadingScreenshotTest` (bande et ligne de lecture, clair et sombre, composée seule).
- `PageTextInstrumentedTest` (Pixel 7) : pages dessinées au texte connu, lues pour de vrai en français et en anglais,
  place des mots comparée à l'endroit où ils ont été dessinés, page d'un PDF (`PdfDocument`), lecture annulée, et une
  page lue par l'app d'elle-même puis trouvée par l'index de la recherche.
- Dans les essais par le récepteur de debug, les pages « inventées » (octets au hasard) ne se décodent pas : leur
  lecture échoue une fois (journalisée) et rien n'est écrit, les scénarios de `sync-e2e.sh` et `backup-e2e.sh` ne
  changent pas ; avec `paper=true` (pages dessinées), la page est lue par l'app comme une vraie.

## Lignes lisibles du texte reconnu (cartes et panneaux)

> Après la clôture du chantier, décision de l'utilisateur du 2026-12-11 (maquette, variante C « retenue »). Tesseract écrit une
> ligne pour tout ce qui ressemble à de l'encre : une photo, de l'écriture manuscrite, un dessin, les touches d'une
> calculatrice donnent « EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa ». Les cartes et les panneaux du texte reconnu ne montrent que les
> lignes lisibles. Code commun : `shared/…/model/ReadableText.kt` (`readableLines`, `Readability`, `readableStart`,
> `linesByPage`, `documentCardFallback`).

### La règle (`Readability`)

- Une ligne est lisible quand la plupart de ses mots sont des mots dont Tesseract était sûr (les `words` de la page : confiance
  supérieure à 50, qui tient déjà compte des dictionnaires des langues choisies ; `TesseractTextRecognizer`) **et** ont la
  forme de mots. Le texte (`getUTF8Text`) et les mots viennent du même itérateur de Tesseract, dans le même ordre : les mots
  sûrs sont retrouvés dans le texte dans cet ordre (vérifié sur toutes les pages du Pixel 7), sinon comptés.
- Chaque mot (entre deux espaces, sans les marques autour : parenthèses, guillemets, ponctuation, « # », « № ») vaut :
  **fort** (mot latin de 4 lettres ou plus, nombre de 3 chiffres ou plus, code « FR76 », « N°84 », « n°12 », adresse e-mail,
  URL, mot d'une autre écriture), **mot** (3 lettres), **mot court** (les mots d'une ou deux lettres courants du français, de
  l'anglais et de quelques autres langues de Tesseract, et « n° », « km », « Mr »…), **petit nombre** (« 3 », « 1er »,
  « 10h30 »), **neutre** (ponctuation de la prose, majuscule seule « A », sigle de deux lettres, « x »), **symbole** (« | »,
  « ~ », « = » : un demi mauvais mot), **mauvais**. Un mot de bonne forme dont Tesseract n'était pas sûr est mauvais.
- Forme d'un mot latin : une casse de mot (« maison », « MAISON », « Maison », « McDonald », « iPhone », « PDFs » ; pas
  « SESanSESe », « bE ») ; jamais trois fois la même lettre de suite (sauf un chiffre romain) ; dès 3 lettres, une voyelle
  (sauf un sigle en capitales de 5 lettres au plus : « TTC », « SNCF »), pas que des voyelles (sauf « eau », « oui »…), au
  plus 6 consonnes de suite ; aucun symbole dedans (« ﬁ|| », « D\css », « Fu&ganger ») ; jamais deux écritures dans un mot
  (« Pαris »). Ces règles ne valent que pour les lettres latines : grec, cyrillique, CJK, arabe… n'ont que la confiance.
- Une ligne est lisible si : au moins un bon mot ; les bons font au moins 60 % de (bons + mauvais + ½ symboles) ; elle a un
  mot fort ou un mot, ou au moins trois mots courts (« Il y a un an ») ; seule dans sa ligne, un mot doit être fort
  (« TOTAL », « 128,40 € », « Mandragore » oui, « Out », « vyv » non) ; lettres et chiffres font au moins 60 % de ses
  caractères. Les lignes gardées le sont dans leur ordre ; une ligne vide entre deux d'entre elles (paragraphe) est gardée.
- Texte sans `words` (lu sans ses mots : jeux d'essai, `page text` du PC) : la forme seule. Texte d'un PDF
  (`origin = PDF`) : du vrai texte, jamais filtré.
- **Étalonnage** : sur ce que Tesseract a vraiment lu sur le Pixel 7 de test (2026-12-11, `run-as` dans `Files/` : 37 pages
  lues, notes manuscrites de physique, photos d'objets, calculatrice, couvertures et une page de magazine, un cours imprimé,
  factures et quittances d'essai) : 87 lignes gardées sur 461. La confiance seule gardait les suites de « | » et de « + »
  (Tesseract en est sûr) ; la forme seule, des mots d'écriture manuscrite dont il ne l'était pas. Perdu : les lignes de vrai
  texte dont la plupart des mots sont mal lus (noms propres, « présent numéro, notamment messieurs M. Atsanet… ») ; gardé à
  tort : une ligne d'un seul mot de capitales lu dans de l'écriture (« — GLED »). Les seuils sont en tête de `Readability`.

### Cartes

- Le début des lignes lisibles (`readableStart` : les fichiers de texte lus dans l'ordre des pages, jusqu'à 400 caractères),
  en gris comme avant. Les mots ne sont que dans les fichiers de texte, pas dans l'index de la recherche : la carte les lit
  (pas de changement de schéma ; un fichier de 25 Ko au plus par page, lu une fois puis gardé en cache).
- Android : `DocumentCardTexts.load` (`presentation/view/main/DocumentCards.kt`) donne un `DocumentCardText` : avec un mot
  cherché, le texte entier de la page qui le contient (index de la recherche, l'extrait autour du mot : la recherche n'est pas
  filtrée) ; sinon (ou pas trouvé dans les pages) le début lisible, lu dans le dossier `Files/` à côté des images de la carte
  (le même que celui de ses images et de son PDF : dans les tests, celui de l'application que tient Koin). Gardé par noms de
  fichiers (`LruCache`), jamais pour un document masqué. Sans aucun fichier de texte : tout de suite (pas de lecture).
- PC : `DocumentCardTexts` (`desktop/…/main/DocumentCards.kt`) donne `DocumentCardText(all, readable)` : le texte entier de
  l'index (recherche) et le début lisible lu dans les fichiers (`MainModel(pageTextFiles = storage.pageTexts::read)`, déchiffrés
  hors du fil de l'interface ; sans lecteur, tests d'autres écrans : l'index jugé sur la forme seule). `null` tant qu'il est lu.
- **Aucune ligne lisible** (ou aucun texte) : avec un titre, rien de plus (titre, page, nombre de pages, comme un document
  sans texte) ; sans titre, `documentCardFallback` : le nom d'origine du premier PDF importé (`originalName`, extension
  comprise), sinon la date de création du document : « Scanné le 3 déc. » pour des pages image, « Importé le 28 nov. » quand
  la première page est un PDF sans nom ; sans l'année si c'est l'année en cours, avec sinon ; en gris, comme le texte reconnu.
  Android : `documentCardFallbackText`, `DateUtils` (`FORMAT_ABBREV_MONTH`, puis `FORMAT_NO_YEAR` ou `FORMAT_SHOW_YEAR` choisi
  selon l'année : sous Robolectric, `DateUtils` écrit l'année même pour l'année en cours) ; PC : `formatCardDay`
  (`SystemFormats.shortDateFormat()` l'année de l'horloge du modèle, `dateFormat(MEDIUM)` sinon). Chaînes
  `document_scanned_on`, `document_imported_on` (anglais et français ; les autres langues prennent l'anglais).

### Panneaux

- Android : « Texte reconnu des pages » de l'éditeur (`RecognizedTextSection`, une page sans ligne lisible n'y est pas listée)
  et le panneau de la page ouverte (`PageTextPanel`) : les lignes lisibles ; dessous, `HiddenLines` : « 3 lignes illisibles
  masquées » (« Aucune ligne lisible » quand il n'en reste pas) et « Tout afficher » (`ArdoiseButton` `Plain`, `Small`), puis
  « Masquer les lignes illisibles ». « Copier » de la page ouverte copie ce qui est montré (absent quand rien ne l'est). État :
  `EditDocumentActivity.recognizedTextShowsAll` pour l'éditeur ; `rememberSaveable` pour la page ouverte, gardé d'une page à
  l'autre comme le pli. `PageText` (`DocumentEditorTexts.kt`) a `text` entier, `readable`, `hidden`, `shown(showAll)`.
- La recherche de la barre compte toujours le texte entier : un mot trouvé dans une ligne masquée fait tout afficher
  (`queryInHiddenLines`), de même les mots de la recherche qui a ouvert le document ; ses surlignages sont faits sur le texte
  montré.
- PC : le panneau de la note (`RecognizedText` de `DocumentViewer.kt`) : les mêmes lignes et le même `HiddenLines` (tag
  `DOCUMENT_HIDDEN_LINES_TAG`), « Copier » copie ce qui est montré ; le mode édition, onglet « Texte reconnu · page N » : les
  lignes lisibles de la page, « Tout afficher » à droite du texte (avant « Copier » ; dans la ligne des onglets, il coupait
  « Texte reconnu · page N ») quand la page a des lignes masquées, « Aucune ligne lisible » pour une page sans ; « Copier le texte reconnu » (clic droit de la bande) copie ce que l'onglet montre. Un seul
  état pour les deux : `DocumentViewerState.showAllLines`. Lignes par page : `DocumentExports.pageLines` (`linesByPage`).
- Chaînes : `unreadable_lines_hidden` (pluriel), `no_readable_line`, `show_all_lines`, `hide_unreadable_lines` (anglais et
  français, communes aux deux apps).
- **Inchangés** : la recherche et son index (`PageTextIndex`), la couche de texte des PDF, les exports texte (TXT, MD, HTML,
  JSON), le format de la synchro, les sauvegardes.

### Tests

- `ReadableTextTest` (`:shared`) : lignes de factures et de lettres (français, anglais), lignes courtes gardées si Tesseract en
  est sûr (« TOTAL », montant, date, IBAN, e-mail), lignes de déchets lues sur le Pixel 7 avec leurs mots sûrs, page
  mêlée (paragraphe gardé, lignes comptées), mot douteux, mots hors d'ordre, autres écritures (confiance seule, écritures
  mêlées), texte sans mots, texte d'un PDF, début de la carte (ordre, longueur, lecture arrêtée), ce qui remplace le texte.
- Android : `DocumentsTabTest` (`garbageLight`/`Dark`, images `08_garbage_*` : titre seul, « Scanned on Nov 28, 2025 », nom du
  PDF, « Imported on… », lignes lisibles d'une facture ; un document de cette année sans l'année ; un mot d'une ligne de
  déchets trouvé par la recherche), `DocumentPageViewerTest` (page ouverte : lignes lisibles, « Show all », retour, copie ;
  page sans ligne lisible), `DocumentEditorTest` (un mot d'une ligne masquée fait tout afficher), `DocumentEditorScreenshotTest`
  (`15`/`16_recognized_text_hidden_lines_*`, `17`/`18_page_text_hidden_lines_*`).
- PC : `DocumentsModelTest` (texte des cartes : lisible et entier), `DocumentsScreenTest` (cartes de déchets, recherche),
  `DocumentHiddenLinesTest` (panneau et onglet du mode édition, copie), images `Documents_garbage_light`, `_dark`,
  `_list_light`, `DocumentViewer_hidden_lines_light`, `DocumentViewer_hidden_lines_edit_dark`. Jeu d'essai des tests :
  `GarbageDocuments` (`desktop/src/test/…/main/`).
- Essai à la main sur le PC : le jeu d'exemple (`--sample-data`) n'a pas de déchets ; `--control "page text <id> <page>
  <texte>"` écrit un texte sans mots (jugé sur la forme) sur une page d'un dossier d'essai. Sur Android : les documents de
  notes manuscrites du Pixel 7.

## Imports et partage sur Android (sous-étape 13)

> Dans le code depuis la sous-étape 13. Design : M1 et M5 E (feuilles « Nouveau document » et « Ajouter des pages » :
> Scanner, Images de la galerie, Fichier PDF), M9 (PDF importé, un bloc), Q5, D4, D7, D36. Code : `data/document/imports/`
> (`DocumentImports.kt` : `ImportKind`, `importKindOf`, `ImportFile`, `ImportSource`, `Intent.sharedFiles` ;
> `PdfFiles.kt` : `PdfReader` / `PdfBoxReader`, `PdfPageRenderer` / `AndroidPdfPageRenderer`), `DocumentScanner`
> (`import`, `addImages`, `addPdf`), `EditDocumentActivity` (`addPages`, `import`, `handleSharedNote`, `pickImages`,
> `pickPdfs`), `PageImages.pdfPage` et `rememberPdfPageBitmap` (`DocumentPagesUi.kt`), `PdfPagesColumn`
> (`DocumentPageViewer.kt`), `PdfPageModel` et `PdfCardImages` (`DocumentCards.kt`), manifeste (filtres de
> `EditDocumentActivity`).

### Sources

- **Images de la galerie** : `ActivityResultContracts.PickMultipleVisualMedia` (sélecteur de photos du système, images
  seulement, plusieurs). **Fichier PDF** : `OpenMultipleDocuments` sur `application/pdf` (plusieurs PDF, un bloc chacun).
  Aucune permission de stockage (règle du chantier) : l'app lit ce que le système lui donne, le temps de le copier.
- **Partage vers l'app** (D7) : `EditDocumentActivity` est exportée avec deux filtres, `SEND` et `SEND_MULTIPLE`, sur
  `image/*` et `application/pdf`, libellé « Document Notes » (`share_as_document`). La feuille de partage du système montre
  donc cette cible à côté de celle d'une note (`EditNoteActivity`, `*/*`, qui garde son comportement : pièces jointes). Un
  partage fait **un nouveau document** (le design ne prévoit pas de choisir un document existant). Son sujet et son texte
  sont ceux du document (`handleSharedNote` sans les fichiers), ses fichiers deviennent des pages (`Intent.sharedFiles`),
  un titre qui finit par l'extension d'une image ou d'un PDF la perd (l'app Fichiers donne le fichier en `data` aussi, dont
  le nom fait le titre ; `documentTitleOf` de `:shared`, commun avec
  l'import du PC : « essai13-quittance.jpg » donne « essai13-quittance », exporté en « essai13-quittance.pdf », A14 de 21b),
  jamais des pièces jointes. Ce `data` d'un `SEND` / `SEND_MULTIPLE` n'est lu comme texte (`Intent.generateBaseNote`) que si
  c'est un fichier texte (`text/…`, JSON, XML : `isTextMimeType`) : une image ou un PDF partagé depuis Fichiers ne met pas ses
  octets dans le texte du document ni d'une note ; un fichier texte partagé à une note donne toujours son texte, en plus de la
  pièce jointe (A15 de 21b). Un fichier ouvert avec l'app (`VIEW`) est lu comme avant. Les fichiers qu'un document ne prend pas (vidéo, texte, SVG) sont laissés de côté et comptés
  (« 1 fichier laissé de côté : un document prend des images et des PDF ») ; un partage sans fichier (texte seul) ne dit rien
  (A16 de 21b). Type d'un fichier : le content resolver, sinon
  le type de l'intent (s'il n'est pas `x/*`), sinon le nom du fichier.
- Un nouveau document ouvert par « Nouveau document › Images » ou « › Fichier PDF » ouvre le sélecteur tout de suite ;
  les fichiers s'importent dans le document créé.

### Import (`DocumentScanner.import`)

- Dans la portée du scanner (il continue si l'éditeur se ferme), dans l'ordre des fichiers : les images qui se suivent
  ensemble (`addImages`), chaque PDF à part (`addPdf`). Ce qui n'a pas pu être lu est compté et dit (« N fichiers n'ont pas
  pu être importés »), journalisé sans contenu. Fichiers écrits sous le verrou et dans le journal du scan (`ScanJournal`),
  comme une photo : rien ne reste d'un import interrompu.
- **Image** : copiée telle quelle si c'est un JPEG, un PNG ou un WebP (D31) ; un autre format (HEIC, AVIF, GIF…) est
  décodé par `ImageDecoder` (droit) et écrit en JPEG 95, que les deux apps et OpenCV lisent. Sa page a des `settings`
  (`rotation` = orientation EXIF, comptée depuis les pixels comme une photo ; `sourceWidth`, `sourceHeight`) : elle attend
  son traitement (`awaitsProcessing`) et passe par le même traitement que la caméra (segmentation, cadre, perspective,
  amélioration, `processCapture`). L'éditeur ouvre ensuite **la revue** (M4 A) sur la première image importée, comme après
  un scan : Recadrer (« Image entière » si le cadre trouvé ne convient pas), Gauche, Droite, Couleur.
- **Cadre d'une image importée** (A9 de 21b, Q1 de l'utilisateur) : gardé seulement s'il est sûr, sinon la page est l'image
  entière (`processCapture(mode = Mode.IMPORT)` → `importedPageQuad`, `scan-core/…/ImportedPage.kt`) : cadre trouvé comme
  FairScan le fait pour un import (un seuil, pas de rectangle par défaut), puis `FrameConfidence` : au plus 85 % de l'image,
  probabilité moyenne de la page au moins 0,8 dedans et au plus 0,2 dehors (`ProbabilityMask`, les probabilités de la
  segmentation), et au moins 60 % de son contour sur des bords de l'image (`edgeSupportOnPhoto`, le même calcul que
  « Détecter » du PC). Mesuré sur le Pixel 7 : `seite-deutsch.jpg` (page seule) 22 % sur des bords, la quittance 13 % ;
  les photos d'une feuille sur une table de `scan-core/src/fixtures/scan/` 84 et 91 %. Une image importée se reconnaît à
  son nom (`originalName`, jamais vide pour un import : « image.jpg » sans nom connu ; vide pour une photo de la caméra) ;
  la caméra garde son cadre comme avant (l'utilisateur le voit en visant).
- **PDF** (D4, Q5) : copié à l'octet près dans `Files/` (`<uuid>.pdf`, `originalName` = le nom montré), compté par
  pdfbox-android, ajouté en **une entrée** de `pageCount` pages. Pendant que son texte est extrait (pdfbox-android,
  `PDFTextStripper` page par page), l'entrée est dans `DocumentScanner.processing` : « traitement… » sous elle, et le
  lecteur de l'OCR la laisse (`busy`). Le texte est ensuite écrit par `DocumentPages.writeText(byEditor = true)` :
  `engine = "pdf"`, une `PageTextContent` par page, `origin = PDF` avec son texte, ou `origin = NONE` et un texte vide pour
  une page sans texte, `partial` s'il y en a une. `PageTextReader` lit alors ces pages-là seulement (D36), pour la
  recherche ; le PDF ne change jamais. Un PDF que pdfbox ne lit pas (abîmé, protégé par certificat, pas un PDF) n'est pas
  ajouté ; un PDF dont le texte ne s'extrait pas est ajouté sans texte (l'OCR lit toutes ses pages).
- Ligne sous une page (M10) : « texte à refaire » seulement pour un texte lu sur une **autre** image de la page
  (`text.source` ≠ empreinte, D25) ; un PDF `partial` ne dit rien (corrigé en 13, test rouge d'abord).

### Pages des PDF dessinées

- `PdfPageRenderer` (Koin, `scanModule` : `AndroidPdfPageRenderer`, le `PdfRenderer` du système, page dessinée sur
  blanc, jamais sur le fil principal) ; `PageImages.pdfPage` le passe aux écrans en Compose (`rememberPdfPageBitmap`,
  gardé en mémoire tant que l'écran est ouvert par `PdfPageCache`, voir plus bas).
- **Bande** de l'éditeur et de la revue : l'entrée du PDF montre sa première page (badge « PDF » ; plus petit sur une
  tuile de moins de 72 dp, celle de la bande de la revue, 46 dp, où il passait sur deux lignes : A13 de 21b,
  `PdfBadgeTest`, images `ScanReviewScreenshotTest/04_review_pdf_*`). **Page ouverte** (et
  grande page de la revue) : les pages du PDF l'une sous l'autre (`PdfPagesColumn`, dessinées en arrivant à l'écran,
  zoom à deux doigts chacune) ; outils de retravail grisés (Q5). **Carte** : voir « Onglet et cartes ».
- Sous Robolectric, `PdfRenderer` n'a pas de natifs : `AndroidPdfPageRenderer` rend `null` (place grise), les tests qui
  montrent des pages de PDF mettent un faux dans Koin.
- **Un PDF que le système ne lit pas** (A28 de 21b : `E document: Parse Document failed (err=3).` sept fois à une
  suppression, c'était le faux PDF d'un document d'essai) : `AndroidPdfPageRenderer` = `UnreadablePdfsSkipped`
  (`SystemPdfPages`, `PdfPageDrawer`) ne redemande jamais au système un fichier qu'il n'a pas su ouvrir (même chemin,
  taille, date : un fichier ne change pas) ; une ligne au plus par fichier et par processus, celle de la première
  fois. Un fichier absent (en route depuis l'autre appareil) est redemandé. Test : `PdfPageRendererTest`.
- **Pages gardées pendant que l'écran est ouvert** (A29 de 21b : après « Aller à la page », la page restait grise un
  moment) : `PdfPageCache` (une par activité, `EditDocumentActivity` et `ViewPdfActivity`, branchée par
  `documentPageImages` / `attachedPdfImages`) garde les dernières pages dessinées telles quelles (un huitième de la
  mémoire, environ deux pages de 13 Mo sur le Pixel 7) et les autres en JPEG (un autre huitième, une soixantaine de
  pages), en mémoire seulement, vidée à `onDestroy` et à `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` (une note masquée ne
  laisse rien). `rememberPdfPageBitmap` prend d'abord `PageImages.shownPdfPage` (tout de suite, sur le fil principal),
  sinon `pdfPage` hors du fil principal ; « Aller à la page » prépare la page visée (`PageImages.goTo` :
  `keptPdfPage`, décodée du JPEG) avant de défiler, sans attendre une page jamais dessinée.
- **Pas de marge pour le clavier** sur la page ouverte et la visionneuse d'un PDF joint (A29 : la vraie cause du gris)
  : leur marge est `systemBars ∪ displayCutout`, pas `safeDrawing`. Le clavier du dialogue « Aller à la page », en
  s'effaçant, changeait la hauteur de l'écran à chaque image de son animation, donc la taille des pages, et chaque page
  visible était redessinée pour chaque hauteur (une vingtaine de rendus, la page déjà montrée comprise, grise entre
  deux). Tests (rouges avant, verts après) : `PdfAttachmentViewerTest` et `DocumentPageViewerTest`,
  `theKeyboardOfADialogOver…DrawsNoPageAgain`, `aPage…DrawnBeforeShowsAtOnceWhenGoneToByItsNumber`,
  `aPageKeptCompressedIsMadeReadyBeforeGoingToIt` ; `PdfPageCacheTest`.
- **Page dont le fichier arrive après elle** (A4 de 21f : après une synchro, une page changée restait grise avec l'icône
  PDF jusqu'à ce qu'on rouvre le document) : la synchro écrit l'entrée avant que son fichier arrive (les fichiers suivent
  les notes). `rememberPdfPageBitmap` et `rememberPageBitmap` regardent alors toutes les 500 ms si le fichier est là
  (`awaitFile`, seulement tant que la page est à l'écran, `PageImages.pdfFile`), puis la dessinent : éditeur, page
  ouverte, revue, visionneuse d'un PDF joint. Un fichier ne change jamais de contenu (nouveau nom à chaque changement) :
  rien d'autre à invalider dans `PdfPageCache`. Tests (rouges avant) : `DocumentPageViewerTest`
  `aPageOfAPdfWhoseFileComesAfterItIsDrawnOnceTheFileIsThere`, `aPageWhoseImageComesAfterItIsDrawnOnceTheImageIsThere`.
  Pas fait : la carte de l'onglet Documents (Glide) n'attend pas le fichier.
- **PDF joint à une note ou à une liste** (A26 de 21b, demande de l'utilisateur ; il s'ouvrait dans une autre app) :
  toucher sa pastille (`EditActivity.setupFiles`, `ViewPdfActivity.shows` : type `application/pdf` ou nom en `.pdf`)
  ouvre la visionneuse de Notes, `ViewPdfActivity` (une `LockedActivity` dont l'écran est en Compose,
  `PdfAttachmentViewer`) : dans la barre du haut le nom du fichier et « Page 1 sur N » (la page la plus visible),
  « Partager » (`SEND`) et « Ouvrir avec une autre app » (le `VIEW` d'avant) ; dessous les pages l'une sous l'autre,
  dessinées par le même `PdfPageRenderer` que celles d'un PDF importé, zoom à deux doigts chacune, avec une barre de
  défilement discrète (A30, `verticalScrollbar`). Le nombre de pages est
  lu par pdfbox (`PdfBoxReader`, hors du fil principal) ; un PDF que Notes ne lit pas (abîmé, mot de passe, fichier
  absent) dit « Impossible de charger le fichier… », « Ouvrir avec une autre app » reste. Le PDF d'une note masquée :
  `FLAG_SECURE` et déverrouillage des notes masquées (`EXTRA_HIDDEN`, comme `ViewImageActivity`). La pastille d'un PDF
  a l'icône PDF de l'onglet Documents (`picture_as_pdf`) ; les autres fichiers joints s'ouvrent toujours dans une autre
  app. Tests : `PdfAttachmentViewerTest` (pastille → visionneuse, autre fichier → autre app, pages et « Page 3 sur 3 »
  après défilement, partager, ouvrir avec, PDF illisible ; images `PdfAttachmentViewerTest/00_viewer_light`,
  `01_viewer_dark`). La partie PC est P10 de 21c.
- **Aller à une page par son numéro** (A27 de 21b, demande de l'utilisateur : « comme dans les visionneuses PDF de base ») :
  toucher le titre de la visionneuse d'un PDF joint (son nom et « Page X sur N ») ou celui d'une page ouverte d'un
  document (« Page 2 sur 5 », ou « contrat.pdf · pages 2 à 4 » sur un PDF importé ; seulement s'il a plus d'une page)
  ouvre le dialogue « Aller à la page » de l'activité (`showGoToPageDialog`, `GoToPageDialog.kt` : dialogue de Commons,
  `dialog_text_input`, « Page X sur N » au-dessus du champ, numéro de la page montrée sélectionné, chiffres seulement,
  autant que N en a ; « Aller » ou la touche « OK » du clavier). Un nombre hors de 1 à N est refusé sous le champ
  (« Entrez un nombre de 1 à N »), le dialogue reste. Visionneuse d'un PDF joint : `PdfAttachmentViewer(onGoToPage)`,
  défilement jusqu'à la page. Page ouverte : `PageViewerActions.goToPage` (fait par `EditDocumentActivity`), le
  `HorizontalPager` va à l'entrée qui contient la page (`firstPageNumbers`) et, dans un PDF importé, sa colonne défile
  jusqu'à elle (`PdfJump`, oublié quand on glisse ailleurs) ; la page d'un PDF dite au dialogue est celle de ce PDF la plus
  visible. Tests : `PdfAttachmentViewerTest.aPageNumberTypedGoesToThatPage` (dialogue réel : 9 refusé sur 5 pages, 4 →
  « Page 4 sur 5 »), `DocumentPageViewerTest.theTitleOfAPageOpenedGoesToAPageByItsNumber` (page 3 d'un document = page 2 de
  son PDF) ; images `PdfAttachmentViewerTest/02_go_to_page_light`, `03_go_to_page_refused_dark`. Partie PC : P13 de 21c
  (« Aller à une page » plus bas).

### Essai sur le téléphone

```bash
# Fichiers d'essai dans le cache de Notes (son FileProvider, « exported ») : Notes les lit sans permission
adb -s $PIXEL7_SERIAL push essai.pdf /data/local/tmp/ && adb -s $PIXEL7_SERIAL shell chmod 644 /data/local/tmp/essai.pdf
adb -s $PIXEL7_SERIAL shell "run-as com.klaver.notes sh -c 'mkdir -p cache/exported && cat /data/local/tmp/essai.pdf > cache/exported/essai.pdf'"
P=content://com.klaver.notes.provider/exported
# Un fichier, comme une autre app le partage
adb -s $PIXEL7_SERIAL shell am start -a android.intent.action.SEND -t application/pdf \
  --eu android.intent.extra.STREAM $P/essai.pdf -n com.klaver.notes/.presentation.activity.note.EditDocumentActivity
# Plusieurs (am ne sait pas passer une liste d'URI) : par le récepteur de debug, Notes à l'écran
adb -s $PIXEL7_SERIAL shell "am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC \
  --es do share --es uris '$P/a.pdf,$P/b.jpg' --es type '*/*' --es subject Essai"
```

Le shell ne peut pas donner à Notes l'accès à une URI de `MediaStore` (`--grant-read-uri-permission` est refusé) : d'où
le cache de Notes. Les sélecteurs du système ne s'automatisent pas sans lire l'écran : ils sont couverts par les tests
(réponses du système données à l'éditeur, `DocumentImportEditorTest`) et par l'essai final (21).

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*DocumentImportTest*' --tests '*DocumentImportEditorTest*' \
  --tests '*DocumentImportScreenshotTest*' --tests '*DocumentsTabTest*' --tests '*DocumentEditorTest*'
./gradlew recordRoborazziDebug --tests '*DocumentImportScreenshotTest*' --tests '*DocumentsTabTest*'   # (verify…)
```

- `DocumentImportTest` (JVM) : intents (un, plusieurs, types mêlés, type refusé, type deviné), texte d'un PDF fait par
  pdfbox-android dans le test (page avec et sans texte), PDF gardé à l'octet près en une entrée avec son texte et
  `partial`, « traitement… » pendant l'extraction, PDF illisible, images gardées telles quelles avec leur EXIF puis
  traitées, image illisible, ordre d'un import mêlé, document disparu.
- `DocumentImportEditorTest` : « Images de la galerie » (intent `ACTION_PICK_IMAGES`, réponse du système) puis la revue,
  « Fichier PDF » (`ACTION_OPEN_DOCUMENT`, `application/pdf`), fichier illisible dit, partage `SEND_MULTIPLE` mêlé en
  nouveau document (pages, pas de pièces jointes, fichier refusé dit), nouveau document « Images » qui ouvre le sélecteur.
- Images : `DocumentImportScreenshotTest` (éditeur avec un PDF dessiné, PDF ouvert ; clair et sombre),
  `DocumentsTabTest` (la carte du contrat montre la première page de son PDF).

## Fabrication du PDF (sous-étape 14)

> Dans le code depuis la sous-étape 14. Rien de visible : l'export d'Android (15) et le PC (18) l'appellent. Code : `:shared`
> `model/DocumentPdfPlan.kt` (`pdfPlan`, `colorModeOfPage`) ; `:scan-core` `com.klaver.notes.scancore.pdf` (`PdfImages`,
> `PdfPageSize.kt`, `PdfTextLayer`, `GlyphLessFont`, police `TesseractGlyphLessFont.ttf` dans ses ressources) ; l'écrivain
> `scan-core/src/pdfbox/kotlin/com/klaver/notes/documentpdf/DocumentPdfWriter.kt` ; les alias de PDFBox
> `android/src/main/java/com/klaver/notes/documentpdf/PdfBoxLibrary.kt` et `desktop/src/main/kotlin/com/klaver/notes/documentpdf/PdfBoxLibrary.kt` ;
> les points d'entrée `DocumentPdfs` (Android `data/document/pdf/`, PC `desktop/…/scan/`). Repris de FairScan (en-têtes
> gardés, adaptations dites en tête de chaque fichier) : `AndroidPdfWriter` (`OcrDocument`, CCITT G4, `constrainToMaxFormat`),
> `ExportPreparation` (`estimatedDimensions`, réduction), `packBitonal`, `AndroidPdfWriterTest`.

### Un seul code pour les deux apps

Le PDF d'un même document doit être le même sur le téléphone et sur le PC (P9). Android a pdfbox-android
(`com.tom_roush.pdfbox`, 2.0.27), le PC prend **Apache PDFBox 2.0.37** (`org.apache.pdfbox:pdfbox`, `libs.pdfbox`, ajouté à
`:desktop`) : la même branche 2.0, la même API, des paquets différents. Choix :

- **Ce qui ne dépend pas de PDFBox est commun et testé une fois** : les règles (`pdfPlan` de `:shared`, pur Kotlin, tests sur la
  JVM et la cible Android de `:shared`) ; les images, la taille des pages et les opérateurs de la couche de texte (`:scan-core`,
  OpenCV quand il le faut, testés par `:scan-core:test`).
- **L'écrivain (ce qui appelle PDFBox) est un seul fichier source compilé par les deux apps** :
  `scan-core/src/pdfbox/kotlin/` est un dossier de sources de `:android` (sur pdfbox-android) et de `:desktop` (sur Apache
  PDFBox), **pas de `:scan-core`** (qui n'a pas PDFBox). Il nomme les classes de PDFBox sans les importer (`PDDocument`,
  `COSName.DCT_DECODE`…) : chaque app les donne par des **alias de type** du paquet `com.klaver.notes.documentpdf`
  (`PdfBoxLibrary.kt`, un par app). Règle : **jamais d'`import` d'une classe de PDFBox dans ce fichier** ; une classe de plus
  s'ajoute aux deux fichiers d'alias.
- **Ses tests aussi** : `scan-core/src/pdfboxTest/kotlin/` (`DocumentPdfWriterContract`, alias des tests dans
  `android/src/pdfboxTest/` et `desktop/src/test/…/documentpdf/PdfBoxTestLibrary.kt`) est compilé par les tests JVM des deux
  apps et par les tests instrumentés d'Android ; chaque app le lance par une classe à elle (`DocumentPdfWriterTest` des deux
  côtés, `DocumentPdfWriterDeviceTest` sur le Pixel 7). Fixtures : `scan-core/src/pdfboxTest/assets/documentpdf/` (assets des
  tests instrumentés).
- **Comparaison** : `document-pdf.digest` (fixtures) décrit le PDF d'un document de référence (pages, tailles, contenus, images
  et leurs octets, polices, liens, texte) ; les deux apps (et le Pixel 7) doivent retrouver exactement ce relevé. Constaté en 14 :
  les PDF faits par les tests JVM des deux apps sont **identiques à l'octet près** (`android/build/test-pdf/` et
  `desktop/build/test-pdf/`). Le relevé ne compare pas les octets du fichier entier : la compression (zlib) du téléphone peut
  différer de celle du JDK sans rien changer au PDF.
- Écartés : deux écrivains écrits à la main (ils divergeraient) ; Apache PDFBox sur Android (il tire `java.awt`) ;
  pdfbox-android sur le PC (il tire `android.*`) ; une copie du fichier réécrite par Gradle pour le PC (plus fragile que les
  alias, que le compilateur vérifie).

### Ce que contient le PDF

`DocumentPdfWriter.write(pages, files, quality, output, info, onPage)` suit `pages.pdfPlan()`, dans l'ordre du document :

| Entrée | Dans le PDF |
| --- | --- |
| Page image traitée | `processed` à la qualité choisie ; en noir et blanc (mode de la page `BLACK_AND_WHITE`, `colorModeOfPage` : la règle de `reworkPage`), un bit par pixel, CCITT G4 ; sinon un JPEG (gris s'il est gris) |
| Photo qui attend son traitement | son original tourné de la rotation de sa prise de vue (comme l'app le montre), en couleur, sans cadre |
| Image gardée telle quelle | son original, ses pixels tels qu'ils sont rangés (jamais son EXIF) |
| PDF importé | ses pages telles quelles (`PDFMergerUtility.appendDocument` : contenu, ressources, texte, liens externes et internes, signets, noms), sans couche de texte ajoutée (D4, D36) |
| Document qui n'est qu'un PDF importé | **ce PDF seul**, ses pages telles quelles (D4), quelle que soit la qualité, fusionné comme les autres (en clair, sans ses métadonnées : P8 de 21c ; jusque-là octet pour octet) |
| Document qui n'est qu'un PDF importé **signé** | **ce PDF à l'octet près** (C3 de 21e, choix de l'utilisateur) : signature valide, métadonnées et protections d'origine gardées, quelle que soit la qualité ; les mêmes octets sur les deux apps. Signé : un champ de signature qui en tient une, ou une signature de `/Perms` (certification, droits du lecteur), chaque fois un dictionnaire `/Sig` avec la `/ByteRange` qu'il signe (`DocumentPdfWriter.isSigned`, lu par PDFBox ; illisible : pas signé, la fusion dit l'erreur). Mêlé à d'autres pages, il est fusionné comme les autres et sa signature ne tient plus |
| Entrée sans aucun fichier | sautée (la restauration n'en garde pas) |

- **Qualités (D31)** : `ScanQuality` de `:scan-core` (Basse 1 Mpx JPEG 60, Équilibrée 2 Mpx JPEG 75, Haute 4 Mpx JPEG 80 ; quatre
  fois plus de pixels en noir et blanc). **Haute** prend la page gardée **telle quelle, sans codec ni OpenCV** : le JPEG tel
  quel s'il tient dans 4 Mpx (en-tête lu par `jpegInfo`), le PNG gris du noir et blanc lu par un petit lecteur PNG pur
  (`greyPng`, comparé à OpenCV dans les tests) puis compacté. Basse et Équilibrée refont l'image par OpenCV (réduite, JPEG de la
  qualité ; noir et blanc réduit puis seuillé), comme une rotation ou un format que le PDF ne prend pas (PNG en couleur, WebP).
  Ce qui n'est pas une image est refusé avant de charger OpenCV. La valeur par défaut de la qualité est un réglage de 15 et 18.
- **Taille d'une page** : sa taille physique quand la photo la donne (cadre, focale, capteur, distance : `physicalPageSize`,
  calée sur un format de papier), sinon une feuille A4 sur son plus grand côté ; dans les deux cas ramenée dans une feuille A4 et
  une Letter (`constrainToMaxFormat`). Calculée sur l'image telle que l'app la montre, avant réduction : **la même taille de page
  à toutes les qualités**.
- **Couche de texte** (D11) : le fichier de texte de la page (`PageTextFile`, première `PageTextContent`). Mot à mot si
  `textPlaced` (le texte a été lu sur le fichier mis dans le PDF, `text.source` = ce fichier, sans rotation) : chaque mot de
  `words` (confiance > 50, 12) à sa boîte, ramenée de `width` × `height` (l'image lue, réduite à 4,2 Mpx) à la page, avec la
  hauteur et le bas de sa ligne ; police sans glyphe de Tesseract, `Identity-H`, `ToUnicode` identité, mode de rendu 3
  (invisible), comme FairScan. **Page retravaillée depuis la lecture (D25)** : texte sans places (`PdfTextLayer.unplaced`), ligne
  après ligne depuis le coin haut gauche (marge de 5 %), lignes de 14 points au plus, chacune étirée sur la largeur : le PDF
  reste cherchable, la sélection n'est pas sur les mots. Une page sans fichier de texte (pas encore reçu) n'a pas de couche.
- **Aucune métadonnée** (P8 de 21c, demande de l'utilisateur : « l'auteur est ImageMagick ; supprimer toute métadonnée ») : pas
  de propriétés (`/Info` retiré du trailer : ni titre, ni auteur, ni producteur, ni dates), pas de XMP ni de `/PieceInfo` au
  catalogue, sur les pages et sur ce qu'elles dessinent (images, formulaires et leurs formulaires ; `withoutMetadata`) : rien
  d'un PDF importé (la fusion de PDFBox reprend sinon ses propriétés et son XMP). Les JPEG des pages vont dans le PDF sans leurs
  métadonnées (`imageWithoutMetadata` de `:scan-core`, appelée par `PdfImages.image` en qualité haute : une photo gardée telle
  quelle avait son EXIF, lieu compris ; « Enregistrer l'image… » du PC aussi, WebP compris depuis 21c.8 de 21e : `EXIF`, `XMP `
  et tout autre bloc retirés, l'image, l'alpha, les trames et le profil ICC gardés, drapeaux de `VP8X` remis). `DocumentPdfInfo(title, date)` n'est plus écrit : il ne fait que l'`/ID`. Les fichiers
  gardés par l'app (PDF importé à l'octet, photo d'origine) ne changent pas. Un PDF importé signé perd la validité de sa
  signature à l'export s'il est mêlé à d'autres pages (il est refait) ; seul dans son document, il sort à l'octet près
  (C3 de 21e, tableau ci-dessus).
  `/ID` tiré des pages, des fichiers, de la date et de la qualité : **le même document donne le même fichier**.
- **Erreurs** : `MissingPageFilesException(files)` **avant d'écrire quoi que ce soit** quand des fichiers ne sont pas sur
  l'appareil (pas encore reçus par la synchro) ; `UnreadablePageException(pageId)` pour une image ou un PDF illisible ;
  `IllegalArgumentException` pour un document sans page. `onPage(n)` après chaque page (un PDF importé compte toutes ses
  pages) ; il peut lever une exception pour arrêter (Android : `ensureActive()` de la coroutine).
- Un PDF importé **chiffré par un mot de passe du propriétaire** (relevés de banque) : fusionné en clair (ses restrictions ne
  suivent pas dans le PDF fusionné), gardé tel quel s'il est tout le document.

### Fichiers, mémoire, PC

- PDFBox garde en mémoire 64 Mo au plus, le reste dans un dossier de travail donné par l'app, vidé après chaque PDF :
  **Android** `cacheDir/pdf-scratch/<uuid>` ; **PC** un dossier de `PrivateTemp` (mémoire de la session) : **aucun morceau
  d'un document en clair ne va ailleurs**, `/tmp` compris (règle du chantier). Les fichiers du PC sont lus déchiffrés en flux
  (`AttachmentStore.open`).
- Le PDF n'est jamais gardé (D3) : `DocumentPdfs.write(pages, title, quality, output, onPage)` l'écrit dans le flux donné.
  Android : fonction `suspend` sur `Dispatchers.IO`, OpenCV Android chargé seulement pour une qualité plus basse
  (`ScanNatives`), `PDFBoxResourceLoader.init` fait. PC : bloquante (jamais sur le fil de l'interface), OpenCV par
  `OpenCvNative.load()` au premier besoin.
- **Android (15)** : voir « Export sur Android ». **Pour 18** : « Ouvrir avec l'app par défaut » (fichier de `PrivateTemp`,
  `xdg-open`), exporter le PDF, PDF à côté (`NoteExport.exportToFolder(besideDocument = …)`), qualité par défaut lue sous la
  clé `documentExportQuality` de `settings.json`.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :shared:jvmTest --tests '*DocumentPdfPlanTest*'          # règles communes (allTests : aussi la cible Android)
./gradlew :scan-core:test --tests '*scancore.pdf*'                 # images, qualités, PNG gris, tailles, couche de texte
./gradlew :scan-core:test --tests '*ImageMetadataTest*'            # images sans métadonnées (P8 de 21c)
./gradlew :desktop:test --tests '*DocumentExportsMetadataTest*'    # JPEG des pages, « Enregistrer l'image… », PDF du PC
./gradlew :desktop:test --tests '*documentpdf*' --tests '*scan.DocumentPdfsTest*'   # écrivain (PC), qualités, PrivateTemp
./gradlew testDebugUnitTest --tests '*documentpdf*'                # le même écrivain et les mêmes tests sur Android
# Relevé du PDF de référence, après un changement de ce que contient le PDF : l'enregistrer d'un côté, le vérifier de l'autre
NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*documentpdf.DocumentPdfWriterTest*'
# Pixel 7 : sans effacer les données de l'app (pas d'orchestrateur), puis rien à remettre
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug installDebugAndroidTest
adb -s $PIXEL7_SERIAL shell am instrument -w -e class \
  com.klaver.notes.scan.DocumentPdfWriterDeviceTest,com.klaver.notes.scan.DocumentPdfInstrumentedTest \
  com.klaver.notes.test/androidx.test.runner.AndroidJUnitRunner
# Les PDF des tests JVM : android/build/test-pdf/, desktop/build/test-pdf/ (pdfinfo, pdftotext, mutool)
```

- `DocumentPdfWriterContract` (13 cas, en qualité haute sauf le PDF signé, sans OpenCV : Robolectric ne le charge pas) : ordre et nombre de
  pages, tailles, mots à leur place (positions relues par PDFBox), page retravaillée sans places, noir et blanc à un bit, JPEG
  repris à l'octet, pages importées identiques (contenus, polices, texte, lien externe, lien interne vers la bonne page), PDF seul
  avec les mêmes pages (chiffré : en clair), PDF **signé** seul à l'octet près à toutes les qualités (C3 de 21e,
  `signed.pdf` : `contract.pdf` signé par une mise à jour incrémentale, `adbe.pkcs7.detached`, certificat auto-signé
  fait pour l'essai ; `pdfsig signed.pdf` dit « Signature is Valid »), PDF chiffré fusionné en clair, **aucune
  métadonnée** (P8 de 21c : PDF importé avec
  propriétés, XMP, `/PieceInfo` et image à XMP d'ImageMagick, photo avec EXIF : rien de cela dans le PDF, seul ou mêlé),
  fichiers manquants dits avant d'écrire, fichier illisible, mêmes octets deux fois, relevé commun (inchangé par P8 : il ne
  relève pas les propriétés). Les PDF des tests des deux apps restent identiques à l'octet (`b2.pdf`, le PDF seul, compris).
- `DocumentPdfsTest` (PC) : fichiers lus dans le magasin chiffré, trois qualités (tailles croissantes, pixels dans les bornes,
  mêmes tailles de pages), photo qui attend tournée, rien laissé dans `PrivateTemp`. `DocumentPdfInstrumentedTest` (Pixel 7) :
  les trois qualités par OpenCV Android, durées dans le journal (`DocumentPdfTest`). Mesuré le 2026-11-22 (3 pages : 4 Mpx
  en couleur, noir et blanc de 8 Mpx, photo tournée) : Basse 0,9 s, Équilibrée 1,6 s, Haute 2,0 s ; une page en noir et blanc de
  16 Mpx en Haute : 2,1 s de lecture du PNG et de compactage (1,0 s par OpenCV), 1,9 s de codage CCITT G4.
- Vérifié à la main sur les PDF des tests : `pdfinfo` (pages, tailles, titre), `pdftotext` (texte dans l'ordre, mots placés
  avec `-bbox` aux boîtes de l'OCR), `mutool info` (images DCT, CCITT 1 bit, polices), `mutool draw` (noir et blanc rendu
  noir sur blanc), Ghostscript (`gs -sDEVICE=nullpage` sans erreur).

## Export sur Android (sous-étape 15)

> Dans le code depuis la sous-étape 15. Code : `data/document/export/DocumentExports.kt` (`DocumentExports` de Koin,
> `AndroidPageJpegs`, intents `documentShareIntent` / `documentViewIntent`) ; écran `presentation/view/note/document/`
> (`DocumentExportScreen`, `DocumentExportModel`), branché dans `EditDocumentActivity` (`openExport`, `exportAction`) ;
> réglage `DocumentExportQuality` (`Preference.kt`), `NotesPreferences.documentExportQuality`, dialogue
> `DocumentExportQualityDialog.kt` ; exports de notes `utils/backup/ExportExtensions.kt` (`exportDocumentPdfBeside`,
> `writeDocumentPdf`, `exportPdfFile`), `ExportMimeType.needsFolder`.

### Écran « Exporter » (M6 B2)

- Ouvert par l'icône « partager » de la barre du haut de l'éditeur (et « Partager » de son menu ⋮), et par « Partager » de la
  sélection d'une liste : `shareNote` ouvre l'éditeur du document avec `EXTRA_OPEN_EXPORT`. Un document sans page n'a rien à
  exporter (« Ajoutez des pages… »). C'est un calque Compose de l'éditeur, comme la page ouverte et la revue (même fenêtre :
  un document masqué reste hors des captures).
- De haut en bas : aperçu (première page, « 4 pages · texte reconnu inclus », « ≈ 2,4 Mo »), nom du fichier (sans extension ;
  sous le champ, le nom écrit : `Bail.pdf`, ou `Bail - 01.jpg à Bail - 04.jpg`), format PDF | Images JPEG (sélecteur à
  segments), qualité sur une ligne (« Équilibrée · ≈ 2,4 Mo ») dont le menu montre Basse, Équilibrée, Haute avec la taille et
  l'usage de chacune (élément de menu de Commons à deux lignes : `ArdoiseMenuItem.supportingText`, `selected`), puis
  « Partager » (plein), « Enregistrer », « Ouvrir avec une autre app ».
- **Qualité** : celle du réglage d'abord (D31), changée pour cet export seulement. **Taille** : mesurée en écrivant l'export
  sans le garder (`DocumentExports.size`, flux qui compte), la qualité choisie d'abord puis les deux autres, en fond, arrêtée
  pendant une action et à la fermeture ; « Mesure de la taille… » tant qu'elle n'est pas connue.
- **Partager** : `SEND` (`SEND_MULTIPLE` pour plusieurs images), type `application/pdf` ou `image/jpeg`, lecture seule
  (`FLAG_GRANT_READ_URI_PERMISSION`, `ClipData`), dans le sélecteur du système. **Ouvrir avec** : `VIEW` du PDF, ou de l'image
  d'un document d'une page ; caché pour plusieurs images (une autre app n'ouvre qu'un fichier). **Enregistrer** :
  `ACTION_CREATE_DOCUMENT` (PDF, ou image d'une seule page) puis le fichier choisi écrit (effacé si l'export échoue) ;
  plusieurs images : `ACTION_OPEN_DOCUMENT_TREE`, une image par page (`Bail - 01.jpg`…), jamais par-dessus un fichier là.
- **Fichiers partagés ou ouverts** : copies dans `cache/exported/documents/<uuid>/<nom>.pdf` (servies par le FileProvider de
  l'app, chemin `exported`, sous le nom de l'export), gardées tant que l'écran est ouvert (l'autre app peut les lire plus
  tard), effacées à sa fermeture (`closeExport`, `deleteShared`) et quand l'éditeur se ferme ; celles laissées par l'app
  arrêtée (et les dossiers `cache/pdf-scratch/` de 14) le sont au démarrage suivant (`deleteOrphanTemporaryFiles`).
- **Erreurs** : pages pas encore reçues par la synchro (`MissingPageFilesException`) : dites sur l'écran, boutons grisés ;
  page illisible, stockage plein, aucune app : un message court.
- **Nom d'un document sans titre** (A6 de 21b) : « Document » partout (`document_file_name`) : dans le champ (en gris,
  `DocumentExportState.defaultName`), pour partager, ouvrir, enregistrer (`DocumentExportState.name`), en JPEG, et dans les
  exports de la liste et du menu ⋮ (`untitledExportName` : `Document.md` et `Document.pdf` ; une note reste « Note »). L'en-tête
  de l'écran dit « Nouveau document », comme la caméra et la revue.

### Pages en JPEG (D8)

`AndroidPageJpegs` suit `pdfPlan()` : une page image est l'image du PDF de cette qualité (`PdfImages.image`, toujours en JPEG :
une page en noir et blanc est en gris, jamais à un bit par pixel ; en Haute, la page gardée telle quelle si c'est un JPEG dans
4 Mpx) ; une page d'un PDF importé est dessinée sur blanc par `PdfPageRenderer` (côté le plus long :
`sqrt(pixels de la qualité × 297/210)`, soit 1189, 1681, 2378 px) puis codée en JPEG de la qualité. Fichiers cherchés avant
la première image.

### Qualité par défaut (M8 A, D31)

`NotesPreferences.documentExportQuality` : clé **`documentExportQuality`**, valeurs `low`, `balanced`, `high` (casse des
énumérations des préférences), **Équilibrée** par défaut ; exportée et importée avec les réglages. Le PC (18) lit la même clé
dans `settings.json`. Réglages › **Documents** › « Qualité d'export par défaut » : dialogue à choix unique (Basse, Équilibrée,
Haute ; usage et poids d'une page, `DocumentExportQuality.bytesPerPage`, mesuré sur le Pixel 7). La ligne « Langues de
reconnaissance du texte » est dans la même section (`SectionDocuments`, sous-étape 16).

### PDF à côté des exports de notes (D29)

- TXT, Markdown, HTML, JSON d'un document : `<nom>.pdf` à côté de `<nom>.md` dans le dossier choisi
  (`exportDocumentPdfBeside`), à la qualité par défaut ; un nom libre pour les deux fichiers (`Bail (1).md` et
  `Bail (1).pdf` si `Bail.pdf` est déjà là). Un PDF qui ne peut pas se faire (pages pas reçues, illisibles) est laissé de côté,
  le texte est exporté, un message le dit (`document_pdfs_not_made`).
- Un document seul exporté dans un format texte demande un **dossier**, pas un fichier (`ExportMimeType.needsFolder` :
  éditeur et sélection), pour que le PDF ait sa place à côté. Android n'exporte pas les notes en archive.
- **Export « PDF »** d'une note : pour un document, c'est le PDF de ses pages (`exportPdfFile` → `writeDocumentPdf`), jamais
  son texte imprimé ; PDF proposé à nouveau pour un document (plus de `ExportMimeType.offeredFor`).
- **PDF qui ne peut pas se faire**, par le menu ⋮ de l'éditeur ou la sélection d'une liste (A7 de 21b) : le même message que
  l'écran « Exporter » (`DocumentPdfFailure`, `pdfExportFailureMessage` : page illisible, pages pas reçues, aucune page), et
  le fichier créé par le sélecteur est effacé (`deleteOnFailure`), jamais un fichier vide laissé. Plusieurs notes vers un
  dossier : les documents laissés de côté sont comptés (`documentFailures`) et dits par `document_pdfs_not_made`.
- **Message d'un export avec des PDF laissés de côté** (A8 de 21b) : un seul snackbar (`showExportedSnackbar` : « 1 note
  exportée vers … » puis le message des PDF, jusqu'à 6 lignes), plus de toast coupé posé dessus.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*DocumentExportsTest*' --tests '*DocumentPdfExport*Test*' \
  --tests '*DocumentExportScreenTest*' --tests '*DocumentBehavioursTest*' --tests '*DocumentExportQualityTest*'
./gradlew verifyRoborazziDebug --tests '*DocumentExportScreenTest*'   # 2 images, clair et sombre (pas de menu ouvert : voir plus bas)
# Pixel 7, sans effacer les données de l'app (comme 14)
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug installDebugAndroidTest
adb -s $PIXEL7_SERIAL shell am instrument -w -e class com.klaver.notes.scan.DocumentExportInstrumentedTest \
  com.klaver.notes.test/androidx.test.runner.AndroidJUnitRunner
```

- `DocumentExportsTest` : JPEG en Haute (page gardée à l'octet), pages de PDF dessinées à la taille de la qualité, OpenCV pour
  une qualité plus basse, fichiers manquants dits avant la première image, taille = octets écrits, copies partagées dans le
  cache sous le nom de l'export, servies par le FileProvider puis effacées, rien laissé par un export qui échoue, restes
  effacés au démarrage, JPEG de plusieurs pages dans un dossier, intents (`SEND`, `SEND_MULTIPLE`, `VIEW`, lecture seule).
- `DocumentPdfExportTest` : Markdown avec le PDF à côté (texte de l'OCR dans le PDF), noms libres pour les deux, rien pour une
  note, PDF impossible laissé de côté et compté, export « PDF » d'un document = son PDF (l'impression jamais appelée), échec
  sans fichier laissé, « Document » pour un document sans titre (A6).
- `DocumentPdfExportFailureTest` (A7, A8 de 21b) : menu ⋮ et sélection d'une liste vers un fichier (message de la page
  illisible, fichier effacé), plusieurs documents vers un dossier, Markdown sans son PDF (un seul snackbar, sans toast).
- `DocumentExportScreenTest` (éditeur sous Robolectric) : qualité du réglage d'abord, mesurée d'abord ; partager (PDF, puis
  copie effacée à la fermeture), images partagées une par page, ouvrir avec, enregistrer (sélecteur puis fichier écrit ;
  dossier pour plusieurs images), document sans titre (« Document.pdf » pour enregistrer et partager), pages manquantes, « Partager » d'une liste ; images Roborazzi de l'écran. Pas d'image du menu
  de la qualité ouvert : sous Robolectric, un popup de Compose (`DropdownMenu`) demande des images sans fin et la capture ne
  revient jamais (15 minutes avant d'être coupée) ; le test oublie aussi le cache statique du FileProvider
  (`sCache`), qui garde les dossiers de la première application de la JVM.
- `DocumentExportInstrumentedTest` (Pixel 7) : JPEG des trois qualités par OpenCV Android et `PdfRenderer`, poids d'une page
  dans le PDF de chaque qualité (journal `DocumentExportTest`), fichier partagé relu par le FileProvider.

## Langues téléchargées sur Android (sous-étape 16)

> Dans le code depuis la sous-étape 16. Design : M7 A (trois groupes), M8 A (la ligne des réglages), M11 (langue non
> téléchargée). Code : `data/document/ocr/` (`OcrLanguageCatalog` et `OcrLanguage`, repris d'`OcrLanguage.kt` de FairScan ;
> `OcrLanguageDownloader`, repris de `downloadLanguage` d'`OcrLanguageRepository` ; `OcrLanguages.install`, `delete`,
> `downloaded`, `downloadsDir`), écran `presentation/activity/main/fragment/settings/` (`OcrLanguagesFragment`, destination
> `R.id.OcrLanguages` du graphe, `OcrLanguagesScreen`), `presentation/viewmodel/main/fragment/OcrLanguagesViewModel`, ligne
> `OcrLanguagesHolder` de `SectionDocuments` (`SettingsFragment.setupDocuments`). Commons : `ArdoiseRowTrailing.Content`,
> `ArdoiseListRow(error, below)`, icône `ardoise_ic_download` (reportés dans les composants du PC, `desktop/…/ardoise/`,
> avec `ArdoiseMenuItem.supportingText` et `selected` de 15 ; `:desktop:updateArdoiseSources`).

### Règle réseau (D12)

- **Seule sortie de l'app hors du réseau local** : `OcrLanguageDownloader.download`, appelé seulement par l'écran des langues
  (toucher de l'icône de téléchargement, de la ligne ou de « Réessayer ») et par le récepteur de debug (`ocr-download`,
  builds de debug). Jamais automatique, ni au démarrage, ni par un travail de fond : un téléchargement appartient au `ViewModel`
  de l'écran (`viewModelScope`). Il continue tant que l'écran est ouvert, **même si l'app passe en fond** (rien n'annule à
  `onStop`, choix 16.5 → A de la revue 22) ; quitter l'écran l'annule
  (`OcrLanguagesViewModelTest.leavingTheScreenCancelsItsDownloads`). L'ouverture de l'écran ne fait aucune requête
  (`nothingIsDownloadedUntilTheUserAsks`).
- **En-têtes envoyés** : `Accept-Encoding: identity` (fixé par `OcrLanguageDownloader`) et le `User-Agent` standard d'Android
  (`Dalvik/2.1.0 (Linux; U; Android NN; <modèle> Build/…)`, que le code ne fixe pas : mesuré sur le Pixel 7, revue 22 A9). La
  politique de confidentialité et le site le disent : adresse IP, nom du fichier, `User-Agent`, rien d'autre.
- Une requête `GET https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/<commit>/<code>.traineddata`
  (`OcrLanguageCatalog.BASE_URL`, commit `87416418…` : celui des langues embarquées, 02) ; HTTPS seulement
  (`checkSecure` : `http` refusé avant toute connexion, sauf vers `127.0.0.1` pour le serveur des tests), redirection jamais
  suivie, `Accept-Encoding: identity`, rien d'autre envoyé (ni cookie, ni identifiant). GitHub voit l'adresse IP et la langue :
  `Privacy-Policy.md` et le site le disent (`security-privacy.mdx`, « Text Recognition Languages », `settings.mdx`, `faq.md`).
- **Empreintes** : `OcrLanguageCatalog.DOWNLOADABLE`, la taille et le SHA-256 de chaque fichier au commit épinglé, faits par
  `scripts/ocr-languages-table.sh <dossier>` (chaque fichier téléchargé une fois, jamais dans le dépôt ; les tailles et le
  hachage Git de chaque fichier ont été comparés à l'arbre du commit sur GitHub). Changer de commit : relancer le script,
  remplacer la table, changer `COMMIT` (et celui des langues embarquées dans `android/build.gradle.kts`).
- **Langues proposées** : celles de FairScan v2.4.0 (120 codes), moins `fra` et `eng` : 118 (de 0,9 à 12 Mo). Les
  variantes de `tessdata_fast` que FairScan ne propose pas (`osd`, `equ`, `deu_latf`, `frk`, `ita_old`, `spa_old`) n'y sont pas.

### Téléchargement

- Écrit dans `noBackupFilesDir/ocr/downloads/<code>-<nombre>.part` (un nom à lui : un téléchargement annulé peut encore finir
  quand on le redemande), le SHA-256 calculé au fil de l'eau ; plus d'octets que la table : arrêté, `WRONG_FILE` ; moins
  (transfert coupé, même sans erreur) : `NETWORK` ; empreinte différente : `WRONG_FILE` ; écriture impossible : `STORAGE`.
  Fichier bon : mis en place en un renommage (`OcrLanguages.install`, sous le verrou de la copie des embarquées). Quoi qu'il
  arrive, la partie écrite est effacée.
- **Pas de reprise** : une coupure ou une annulation laisse rien, le téléchargement suivant repart du début (fichiers de
  quelques Mo). Délais : connexion 15 s, lecture 30 s (`NETWORK` ensuite).
- **Annulation** : la connexion est fermée (`disconnect`) par une coroutine sœur dès l'annulation ; sur le téléphone,
  `HttpURLConnection` d'Android arrête alors la lecture en cours (mesuré : 8 ms au milieu d'un fichier de 12 Mo, 17 ms
  pendant la connexion) ; celle de la JVM (tests) attend les octets suivants ou le délai : le test de la JVM vérifie donc
  surtout que ce qui arrive après l'annulation n'est jamais gardé.
- Plusieurs téléchargements peuvent tourner ensemble, chacun annulé seul. La progression (`OcrDownload.Running`) est
  rapportée tous les 64 Kio.

### Écran (M7 A, M11)

- Fragment de `MainActivity` (barre du haut de l'app, titre « Langues de reconnaissance », sans recherche :
  `ACTIVITES_WITHOUT_SEARCH`), contenu en Compose (D18) avec `ArdoiseListGroup` / `ArdoiseListRow` : description courte, puis
  « Dans l'app » (français puis anglais, « Incluse », coche en gris : les icônes de fin de ligne sont en `ink-2` comme la
  maquette, A20 de 21b, `OcrLanguagesColorsTest`), « Téléchargées » (taille, ⋮ › Supprimer, sans
  confirmation : la langue se retélécharge), « À télécharger » (taille, icône `download`). En cours : « 0,9 Mo sur 2,0 Mo »,
  barre sous le texte (`below`), croix pour annuler. Échec : icône `error` et message en `danger` sur la ligne (`error`),
  bouton « Réessayer », et message en bas « Allemand n'a pas pu être téléchargé · Réessayer », sans croix comme la
  maquette (une fois par échec, `OcrLanguagesViewModel.failures`, `showDownloadFailed`). Noms des langues par `Locale` (ICU sur le téléphone), triés par `Collator`.
- Réglages › Documents › « Langues de reconnaissance du texte » : les langues présentes (« Français, anglais, allemand » :
  les embarquées d'abord ; écrites tout de suite, puis relues des fichiers à chaque retour sur l'écran).
- Pas de `NotesPreferences` : rien à choisir (toutes les langues présentes servent, M7 A), rien à exporter avec les réglages.

### OCR et suppression

- Une langue téléchargée sert à la page suivante (`active()` relit le dossier, Tesseract est relancé quand la chaîne change) ;
  les pages déjà lues ne sont pas relues. Supprimée pendant que Tesseract tourne : les modèles sont en mémoire, la lecture en
  cours finit ; `TesseractTextRecognizer.api` laisse de côté une langue dont le fichier n'est plus là au moment de relancer
  Tesseract (sinon `init` échouait et la page restait illisible jusqu'au prochain démarrage).
- Hors des sauvegardes et de la synchro (07, `DocumentBackupTest`) : `noBackupFilesDir`, jamais nommé par une note.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew testDebugUnitTest --tests '*OcrLanguage*' --tests '*OcrLanguagesViewModelTest*' --tests '*OcrLanguagesScreenTest*'
./gradlew verifyRoborazziDebug --tests '*OcrLanguagesScreenTest*' --tests '*ScreenshotTests*'   # (record… : enregistrer)
```

- `FakeLanguageServer` (tests JVM) : un serveur HTTP sur `127.0.0.1` (`ServerSocket`), réponses `Ok`, `Status`, `Cut`,
  `Stall`, `Pause` ; jamais le vrai réseau.
- `OcrLanguageDownloaderTest` : téléchargement vérifié et lu (progression, une requête, en-têtes), empreinte fausse,
  fichier trop long, coupure puis nouveau départ du début (pas de `Range`), 404 et redirection, serveur absent, réseau
  muet (délai de lecture), annulation (rien gardé de ce qui arrive après), HTTPS seulement et URL épinglée.
- `OcrLanguagesTest` (+3) : embarquées jamais supprimées, langue installée lue puis supprimée, fichier inconnu jamais lu.
  `OcrLanguageCatalogTest` : 118 langues, empreintes et tailles, noms (repris du test de FairScan).
- `OcrLanguagesViewModelTest` (Robolectric) : rien sans geste, progression, un seul téléchargement par langue, échec sur
  la ligne et une fois en bas, « Réessayer », annulation, écran quitté, suppression.
- `OcrLanguagesScreenTest` : images de l'écran seul (en cours et téléchargée, clair et sombre ; échec et message en bas, clair
  et sombre ; en français), puis la ligne des réglages (« French, English, German ») qui ouvre l'écran, et l'écran dans
  l'app. Images des réglages de `ScreenshotTests` refaites (ligne ajoutée).

### Essai sur le téléphone

Par le récepteur de debug (Notes n'a pas besoin d'être à l'écran ; une chaîne entre apostrophes pour le shell du
téléphone) :

```bash
A="adb -s $PIXEL7_SERIAL"
$A shell "am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC --es do ocr-download --es language deu"
$A shell run-as com.klaver.notes cat files/sync-debug/result.json   # outcome, received, millis, installed, leftovers
# cancel-after 900 : annulé au milieu ; ocr-delete, ocr-languages ; page en allemand : document … --es paper true
# --es paper-text 'Die Straßenbahn fährt|Größere Fußgänger grüßen' (lignes séparées par |)
```

Mesuré le 2026-11-22 (Pixel 7, Wi-Fi) : `deu` (1,5 Mo) en 0,8 s, SHA-256 du fichier sur le téléphone identique à la
table ; `san` (12 Mo) annulé au milieu (6,8 Mo reçus) : fini 8 ms après, rien laissé ; Wi-Fi coupé
(`svc wifi disable`) : `NETWORK` en 34 ms, rien laissé, Wi-Fi rallumé. Page allemande lue sans `deu` (`eng+fra`) :
« GrôkRere FuRgänger grükRen » ; avec : « Größere Fußgänger grüßen höflich », trouvée par la recherche (« Größere »,
« Grüße »). La première ligne reste lue par l'anglais (langue du téléphone en premier, choix de 12).

## Synchronisation des documents (sous-étape 06)

> Dans le code depuis la sous-étape 06. Code : `shared/…/merge/PagesMerge.kt` (`mergePages`), `SyncFormat` (format 4, lisible depuis 3),
> `SyncSession` ; branchements `AndroidSyncStore`, `DesktopSyncStore`. Le protocole, le refus « mettez à jour » et les
> commandes d'essai sont décrits dans [synchronisation](synchronisation.md), « Documents ».

### Ce qui passe

- **La note** : un document est envoyé comme une note, avec `pages` (environ 400 octets par page). Format d'échange
  **4** (3 pour les documents, 4 depuis 21f : la progression), lisible depuis 3 : une app d'avant refuserait de le lire
  plutôt que de le renvoyer sans ses pages (D15).
- **Les fichiers** : photo d'origine, page traitée, PDF importé, fichier de texte. Ce sont des pièces jointes
  (`Note.attachmentKeys()`), échangées par empreinte, par morceaux de 256 Kio, avec reprise (D14). Le fichier de
  texte arrive comme les autres ; il est indexé à l'arrivée et le document devient trouvable par son texte.
- **Rien d'autre** : l'index de la recherche n'est pas échangé, « OCR à refaire » non plus (calculé).

### Fusion des pages (D24)

`mergePages(base, first, second, firstIsLater)`, `first` étant la version changée en dernier (elle tranche là où rien
d'autre ne le fait, de la même façon sur les deux appareils ; `firstIsLater` : strictement après l'autre, pas au même
moment). Les entrées sont nommées par leur `id`.

| Changement                                          | Résultat                                                                                         |
| --------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| page ajoutée d'un côté                               | ajoutée, à la place qu'elle a dans cette version                                                 |
| pages ajoutées des deux côtés                        | toutes ajoutées                                                                                  |
| page retirée d'un côté, intacte de l'autre            | retirée                                                                                          |
| page retirée d'un côté, **retravaillée** de l'autre   | elle reste, retravaillée (comme un élément de liste supprimé d'un côté et réécrit de l'autre)    |
| page retirée d'un côté, seulement **lue** de l'autre  | retirée : l'OCR en fond du téléphone ne retient pas une page que l'utilisateur a retirée         |
| ordre changé d'un côté ou des deux                    | `mergeOrder`, comme les listes : ce qu'aucune version n'a déplacé garde son ordre, une page déplacée ou ajoutée suit celle qu'elle suit dans sa version |
| image retravaillée d'un côté                          | prise, avec ses réglages (`processed` et `settings` vont ensemble : le fichier est l'image de ces réglages) |
| image retravaillée **des deux côtés**                 | **seule la plus récente est gardée** (C1 de 21e, choix de l'utilisateur) : celle de la version changée en dernier (retravailler une page date le document sur les deux apps) ; changées au même moment, celle choisie par les noms des deux fichiers. Les fichiers de l'autre partent comme ceux de toute image remplacée |
| deux fichiers faits des mêmes réglages                | une seule page (les deux appareils ont fini le même traitement)                                  |
| texte écrit d'un côté                                 | pris                                                                                             |
| texte écrit des deux côtés                            | celui lu sur l'image que la page montre maintenant, entier plutôt que partiel ; sinon celui de la version changée en dernier |
| page retirée d'un PDF d'un côté (P9 de 21c, nouveau fichier) | prise, avec son texte ; un texte lu de l'autre côté sur le PDF d'avant est jeté (la page reste « à refaire » si besoin) |
| pages retirées d'un même PDF des deux côtés          | le PDF de la version changée en dernier (les deux fichiers ne se fusionnent pas sans en écrire un troisième) : la page retirée de l'autre côté revient, jamais une perte |
| PDF supprimé d'un côté, une de ses pages retirée de l'autre | supprimé |
| pas de base (réappairage après trois mois, copie ancienne) | les pages des deux côtés ; une page dont l'image diffère garde les deux images (rien ne dit laquelle est la plus récente ni si les deux ont été retravaillées) : l'une reste la page, l'autre devient une page à elle juste après (même original, `id` dérivé de la page et du fichier) |

- **Rien ne se perd**, sauf l'image la plus ancienne d'une page retravaillée des deux côtés (C1 de 21e) : un original
  n'est jamais retiré tant que sa page reste.
- **Même résultat quel que soit l'ordre d'arrivée** : `mergePages(a, b)` et `mergePages(b, a)` donnent les mêmes pages.
  Refusionner le résultat avec l'une des deux versions (versions qui se croisent sur le canal) garde la même image : le
  résultat est daté comme la version dont il a pris l'image, ou les noms des fichiers tranchent de même. Sans base,
  laquelle des deux images reste en place ne dépend que des noms des deux fichiers.
- Limite du choix C1 : « la plus récente » est celle de la version du document changée en dernier, pas l'heure du
  retravail lui-même : une page retravaillée sur le téléphone puis, plus tard, un titre changé sur le téléphone gagne
  sur un retravail du PC fait entre les deux. Les horloges des deux appareils comptent (comme pour les autres champs
  changés des deux côtés).
- Le corps de texte, le titre, les étiquettes… d'un document fusionnent comme ceux d'une note.
- Écartés : garder les deux images (choix de 06, remplacé par C1 de 21e : l'utilisateur retirait celle en trop) ; fusionner
  les réglages champ par champ (rotation d'un côté, couleur de l'autre) : aucun appareil n'a le fichier de ces
  réglages, il faudrait refaire le traitement en fond sur chaque appareil dès la réception, et le recadrage fait des
  deux côtés resterait à trancher.
- Limite, du même ordre que les lignes en double des notes (sans base seulement depuis C1 de 21e) : quand des versions
  de la même page se croisent pendant qu'un appareil la retravaille deux fois de suite, une image déjà remplacée peut
  rester comme page en plus. Jamais une perte.
- **Corbeille** (06.7, confirmé par C2 de 21e) : un document dans la corbeille d'un appareil que l'utilisateur change
  sur l'autre (titre, texte, pages : `NoteMerger.rewritten`) en sort ; le texte lu en fond par l'OCR seul ne l'en sort
  pas. Déjà le comportement depuis 06 ; tests des deux apps : `DocumentSyncTest` (« a document in the bin leaves
  it… ») et `SyncSynchronisationTest.aDocumentInTheBinLeavesIt…`.
- **Écrire dans une note de la corbeille la restaure** (B3 de 21f, toute note, liste ou document) : le cas de l'utilisateur
  était une note déjà mise à la corbeille des deux côtés par la synchro (appareils pas vraiment séparés), puis modifiée
  dans l'éditeur, qui laissait la corbeille telle quelle (la fusion n'a alors rien pour la sortir : base et deux versions à la
  corbeille). L'éditeur des deux apps applique la règle de la fusion à son enregistrement (`outOfTheBinIfRewritten` de
  `:shared`, `NoteModel.leaveTheBinIfWritten`, `NoteEditorState.saveLocked`) : titre, texte, éléments, pièces jointes ou
  pages changés depuis la version lue, la note revient dans Notes ; puis la synchro la sort de la corbeille de l'autre
  appareil. Étiquettes, couleur, épingle, texte de l'OCR : non. Mise à la corbeille par ce même enregistrement : elle y
  reste. Tests : `BinRewriteTest`, `EditorBinWriteTest` (Android), `SyncSynchronisationTest.aDocumentAndAListInTheBin…` (PC).

### « OCR à refaire » et texte relu (D25, D36)

- Le PC retravaille une page : `processed` change, `text` reste. Reçue par le téléphone, la page est « à refaire »
  (`needsText`) sans que rien n'ait été transporté pour le dire ; l'ancien texte sert toujours à la recherche des deux
  côtés.
- Le téléphone relit la page tout seul dès qu'elle et son fichier sont arrivés (12, `PageTextReader`, en fond) et écrit
  le texte par `DocumentPages.writeReadText` (empreinte et texte de départ) : la note change (sans date de
  modification), le texte et son fichier reviennent au PC, qui l'indexe.
- Le PC change encore la page pendant l'OCR : si le changement est déjà arrivé, `writeText` rend `CHANGED` et le
  résultat est jeté ; s'il arrive après, la fusion garde la nouvelle image et le texte lu sur l'ancienne : la page
  reste à refaire, le téléphone la relit.
- Un PDF importé sur le PC dont des pages n'ont pas de texte (`partial`) arrive « à refaire » sur le téléphone (D36).
- Page retirée ou retravaillée sur l'autre appareil : sur Android, ses fichiers qui ne sont plus nommés sont supprimés
  à la réception (et les lignes de l'index avec le fichier de texte) ; le PC les garde un jour.

### Mesure : document de 20 pages

Scénario `document-20-pages` de `scripts/sync-e2e.sh` : 20 pages faites par le récepteur de debug (photo de 3,5 Mo,
page traitée de 0,9 Mo, texte : 88 Mo en tout), du téléphone vers le PC, puis 20 pages du PC vers le téléphone.

Mesures du 2026-11-21, Pixel 7 ↔ PC, les 29 vérifications des scénarios `appairage`, `documents` et
`document-20-pages` réussies dans les deux modes :

| Liaison | Téléphone → PC | PC → téléphone |
| --- | --- | --- |
| Câble (`NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb …`) | 34,2 s avec la création du document (26,4 s) : 8 s de synchro | 14,7 s |
| Wi-Fi, réseau en panne sous charge ce soir-là | 493,7 s avec la création (26,6 s) : 467 s de synchro | 665,1 s |
| Wi-Fi, réseau sain (2026-12-06, 21c, `powersave 2`, 7 vérifications sur 7 `ok`) | 68,0 s avec la création : 43 s de synchro | 36,6 s |

Lignes du script : « MESURE téléphone → PC : 34.2 s, création comprise », « MESURE PC → téléphone : 14.7 s »
(câble) ; « MESURE téléphone → PC : 493.7 s, création comprise », « MESURE PC → téléphone : 665.1 s » (Wi-Fi).

**Le temps du Wi-Fi est celui du réseau, pas de l'app.** Mesuré hors de l'app le même soir (`nc`, `ping`) : un
premier envoi brut de 88 Mo passe à 20 ou 30 Mo/s, les suivants tombent à 1 ou 2 Mo/s puis à rien, avec 75 à 89 % de
`ping` perdus ; le tronçon qui perd est celui du laptop (laptop → point d'accès 34 % de pertes sous charge,
téléphone → point d'accès 0 %). Sur ce réseau la synchro perd son canal (45 s sans octet), le rouvre et redemande
les fichiers qui manquent : tout arrive, avec les mêmes empreintes. **La mesure en Wi-Fi sur un réseau sain est faite** (2026-12-06,
sous-étape 21c : 68,0 s et 36,6 s, dernière ligne du tableau) ; le temps du câble dit ce que l'app fait quand le réseau ne la freine pas (6 à 11 Mo/s).

## Sauvegardes des documents (sous-étape 07)

> Dans le code depuis la sous-étape 07. Code : `shared/…/model/NotePages.kt` (`withFilesRenamed`) ; Android
> `utils/backup/ExportExtensions.kt` (`exportAsZip`, `toBackupFiles`, `pageFilesForBackup`), `ImportExtensions.kt`
> (`readBaseNotes`, `importZip`, `importPageFile`), `CommonDao.importBackup` ; PC `desktop/…/backup/` (`AndroidDatabase`,
> `BackupArchive`, `NotesRestore`, `Note.withFiles`). Le format et la restauration des notes sont décrits dans
> [desktop-sauvegardes](desktop-sauvegardes.md).

### Ce que contient une sauvegarde

Le format ne change pas : c'est celui de Notes Android, lu et écrit par les deux apps (D17).

- **La base** `NotallyDatabase`, version 16 : un document est une ligne de `BaseNote` de type `DOCUMENT`, ses pages dans la
  colonne `pages` (le JSON de `NotePage`, le même sur les deux apps : identités, réglages, noms des fichiers, référence du
  texte). La table `PageTextIndex` n'est pas une donnée de la sauvegarde : une sauvegarde d'Android l'a parce qu'elle est une
  copie de sa base, une sauvegarde du PC la laisse vide, et aucune restauration ne la lit.
- **Les fichiers des pages, dans les dossiers existants** de l'archive, comme sur le téléphone : `Images/` pour la photo
  d'origine et la page traitée, `Files/` pour le PDF importé et le fichier de texte (`.json`, texte et place de chaque mot).
  Chaque fichier une seule fois (deux pages peuvent nommer la même photo après une fusion). Pas de nouveau dossier : une
  seule règle dit où va un fichier (`AttachmentKind`), la restauration et la sauvegarde partielle « en quittant une note »
  n'ont rien de particulier à savoir.
- **Les langues OCR téléchargées (16) n'y vont pas** : une sauvegarde ne prend que la base, `appearance.json` et les fichiers
  que les notes nomment, jamais un dossier entier. Les langues se retéléchargent ; 16 les range dans
  `noBackupFilesDir/ocr/tessdata/`, hors des dossiers des pièces jointes (un fichier posé là sans qu'une note le nomme n'irait de toute façon pas dans une
  sauvegarde : `DocumentBackupTest`).
- Android : `exportAsZip` (sauvegarde complète) et la sauvegarde partielle « en quittant une note » (`toBackupFiles` : les
  fichiers des pages de la note enregistrée, et ceux de toute page de la base qui manquent à la sauvegarde précédente : pages
  ajoutées hors d'un éditeur, texte écrit par l'OCR). Un fichier de page absent du téléphone (pas encore reçu par la synchro,
  ou perdu) est compté dans la notification « fichiers ignorés » (« Page: … ») ; « Nettoyer » ne retire jamais une page.
- Android, **sauvegarde faite pendant que la base change** (P18 de 21c) : `exportAsZip` prend les fichiers que nomme **sa copie
  de la base** (`readBackupAttachments`), pas la base de l'app (l'OCR, lancé après une restauration, a pu écrire entre-temps
  le texte d'une page) ; et un fichier retiré de sa note pendant une sauvegarde n'est supprimé qu'une fois toutes les
  sauvegardes finies (`whileBackingUp`, `BackupsInProgress` dans `IOExtensions.kt`, aussi autour de la sauvegarde partielle) :
  avant, le texte partiel d'un PDF, remplacé par l'OCR pendant la sauvegarde, manquait à celle-ci et se perdait
  (`DocumentBackupTest`, « a text read while the backup is made is never lost from it », crochet `afterDatabaseCopy`).
- PC : rien à ajouter, les fichiers des pages sont dans `Note.attachmentKeys()`.

### Restauration

Un document se restaure **comme une note**, par le même code, des deux côtés : la restauration ajoute, ne remplace ni ne
supprime jamais.

| Cas | Résultat |
| --- | --- |
| L'appareil ne connaît pas l'identité du document (ni note, ni trace de suppression) | restauré sous son identité, pages **à la lettre** (identités des pages, réglages, noms des fichiers, texte et ce dont il a été lu) : pour les autres appareils c'est le même document, la synchro suivante les trouve égaux |
| L'appareil a ce document, inchangé, « Vérifier les doublons » coché | rien n'est ajouté (`PageDuplicates` : pages comparées par le contenu de leurs fichiers et leur texte) |
| L'appareil a ce document, **changé depuis** (page retirée, retravaillée…), ou la vérification est décochée | le document de l'appareil n'est pas touché ; celui de la sauvegarde s'ajoute comme **un autre document** : nouvelle identité, fichiers à lui sous de nouveaux noms, mêmes identités de pages |
| Le document a été supprimé pour de bon sur l'appareil | il revient comme un autre document (jamais sous l'identité que les appareils ont supprimée) |
| Un fichier d'une page manque dans la sauvegarde (et sur l'appareil) | la page garde ce qui reste : sans sa photo, la page traitée est toujours montrée ; sans la page traitée, la photo est montrée et le texte est « à refaire » ; sans le fichier de texte, plus de texte. Une page sans rien à montrer (les deux images perdues, le PDF perdu) est retirée |
| Le nom d'un fichier de page n'est pas un nom de fichier (`../…`) | jamais cherché hors des pièces jointes : traité comme un fichier manquant |

- **Une seule règle pour renommer** : `List<NotePage>.withFilesRenamed` de `:shared`, appelée par `importZip` (Android) et par
  `Note.withFiles` (PC : `NotesRestore`, copie d'un document dont l'identité est prise entre-temps). Des noms inchangés rendent
  les pages inchangées ; un texte reste le texte de sa page (sa `source` suit le nouveau nom du fichier montré) et un texte
  « à refaire » le reste ; un fichier nommé par deux pages (deux images d'une même photo après une fusion) est restauré une
  seule fois. L'identité d'une page ne change jamais (elle ne sert qu'à l'intérieur de sa note).
- **Recherche** : le texte des pages restaurées est indexé à la fin de la restauration (Android `PageTexts.refresh`, PC
  `PageTexts.index` des fichiers de texte des documents écrits) : un document restauré est trouvé par son texte tout de suite.
- **Décidé dans la transaction qui écrit**, comme pour les notes (`adoptNoteSyncId` sur Android, boucle de `NotesRestore` sur
  le PC) : un document reçu par la synchro pendant la restauration n'est jamais écrasé.
- **Base nue** (base exportée par l'écran d'erreur, sans fichiers) : sur le PC, un document revient avec son titre et son
  texte, sans les pages dont les fichiers ne sont pas sur l'ordinateur ; sur Android (`importRawDatabase`), les pages restent
  telles que la base les nomme, comme les pièces jointes des notes.
- **Sauvegarde d'avant les documents** (base 15 ou plus ancienne, sans colonne `pages`) : restaurée comme avant, aucune page.

### Une app d'avant ce chantier et une sauvegarde qui contient des documents

Choix : **le format n'est pas rendu illisible pour les anciennes apps**. Une app d'avant (Android ou PC) qui restaure une
sauvegarde nouvelle retrouve toutes ses notes et ses listes ; un document y devient **une note** (son titre et son corps de
texte), sans ses pages : l'ancienne app lit `type` inconnu comme `NOTE`, ignore la colonne `pages`, et ne sort de l'archive
que les fichiers que ses notes nomment. La sauvegarde elle-même n'est pas modifiée : restaurée par l'app à jour, elle rend
les documents entiers. Rien n'est corrompu, et c'est ce qui a été annoncé à l'utilisateur à la décision D33.

- Écarté : faire refuser la sauvegarde par l'ancienne app (renommer la base dans l'archive, ou ranger les documents dans une
  table à part) : l'ancienne app ne vérifie aucune version, donc la seule façon serait de casser pour elle **toutes** les
  sauvegardes nouvelles, même sans document, et la base d'une sauvegarde d'Android ne serait plus une copie de la sienne.
- Limite à connaître : la note que l'ancienne app crée prend l'identité du document. Si cet appareil est ensuite mis à jour
  et synchronisé avec un appareil qui a le document, la fusion voit deux types différents sous la même identité : elle en
  garde un et fait de l'autre une copie (`mergeNote`), sans rien perdre. Il faut pour cela restaurer une sauvegarde nouvelle
  sur une app plus ancienne que celle qui l'a faite.

### Essais

- Tests : `utils.backup.DocumentBackupTest` (Android, 12) et `backup.DocumentBackupTest` (PC, 9), les mêmes cas des deux
  côtés ; `NotePagesTest` (règle commune) ; `AndroidDatabaseTest.aDocumentIsWrittenAndReadBackWithItsPages`.
- **Les deux sauvegardes de référence** contiennent un document (« Document scanné » : une page scannée et lue avec la place
  de ses mots, une page retravaillée « à refaire », une image gardée telle quelle, un PDF de trois pages au texte partiel) :
  `android-backup.zip` (faite par Android, restaurée par le PC : `AndroidBackupFixtureTest`) et `desktop-backup.zip` (faite
  par le PC à partir de la première, restaurée par Android : `DesktopBackupCompatibilityTest`). À refaire dans cet ordre
  avec `NOTES_RECORD_FIXTURES=1` après un changement du format ou du jeu de données.
- Les tests à données aléatoires tirent de nouveau tous les types, avec des pages et leurs fichiers au hasard
  (`RandomPages.kt`).
- `scripts/backup-e2e.sh` (Pixel 7 ↔ PC, par adb) : un document scanné sur le téléphone (commande `document` du récepteur de
  debug, option `pdf` pour un PDF importé) et un document fait sur le PC vont dans les sauvegardes et en reviennent, fichiers
  comparés par leurs empreintes, textes trouvés par la recherche des deux côtés ; un document changé sur le téléphone depuis
  la sauvegarde n'est pas écrasé. Avec `--reset-phone`, le jeu d'essai du PC restauré sur le téléphone : le nombre de notes
  attendu est lu dans le dump du PC (le jeu d'essai change) ; l'OCR du téléphone lit les pages sans texte ou au texte partiel,
  le script attend qu'il ait fini (`wait_phone_texts`, 2 min au plus) avant la sauvegarde du téléphone, puis compare le PC au
  téléphone exactement, et au jeu d'essai sans le texte de ces pages (`compare … --read-texts`, P18 de 21c).

## Colonne, cartes et import sur le PC (sous-étape 17)

> Dans le code depuis la sous-étape 17. Design : P1 (A en grille, C en liste), P4 A, P7, Q6 de
> `archive/document-scanning/design/`. Code : `desktop/…/main/` (`NavigationMenu` : `NavigationTags.DOCUMENTS` ; `ColumnHeader` :
> `ImportButton`, `IMPORT_DOCUMENTS_TAG` ; `MainScreen` : onglets des notes masquées `HIDDEN_TYPE_TABS_TAG`, état vide ;
> `NoteCard` : `DocumentBanner`, `DocumentRow`, `DocumentText` ; `DocumentCards.kt` : `DocumentCardTexts`, `cardPage` ;
> `DocumentDrop.kt` : `DocumentDropZones` ; `Thumbnails.pdfKey` ; `MainModel` : `importDocument`, `addToDocument`,
> `dropZones`, `startDrag`, `hoverDrop`, `drop`, `isDocumentsScreen`, `importRequests`), `desktop/…/scan/DocumentImports.kt`
> (`DocumentImporter`, `documentFileKind`, `jpegExifRotation`), `attachments/SystemTools.kt` (`PickKind.DOCUMENTS`), code commun
> `shared/…/model/PdfImportText.kt` (`pdfImportText`, `PDF_TEXT_ENGINE`) et `scan-core/src/pdfbox/…/PdfDocumentText.kt` (nombre de
> pages et texte d'un PDF, une source pour les deux apps : alias `PDFTextStripper` ajouté aux deux `PdfBoxLibrary.kt`).

### Menu et colonne

- Entrée **Documents** (icône `description`, `NotesIcons.Document`) après Listes, avec son compte (documents du dossier Notes,
  non masqués, hors étiquettes masquées de l'accueil : `OverviewSummary.counts[DOCUMENT]`). C'est l'onglet `DOCUMENT` de la vue
  d'ensemble (`MainModel.showType`, `overviewType`, réglage `overviewTab` qui prend déjà cette valeur, comme Android) ; Ctrl+3.
- Colonne : titre « Documents », bouton plein **« Importer… »** (icône `upload`, `ArdoiseButton` avec `loading` pendant un
  import) au lieu de « Nouvelle note » (le PC ne scanne pas, D23), recherche « Rechercher dans vos documents »
  (`search_documents` d'Android ; la recherche porte sur tous les types, comme celle des listes), grille | liste, tri ; sections
  Épinglés / Autres (icône `description`). État vide : `empty_documents_title` et `desktop_empty_documents_message`.
- **Ctrl+N** sur l'écran des documents demande l'import (`importRequests`, le bouton ouvre le sélecteur comme au clic) ;
  Ctrl+Maj+N une note.
- Ailleurs (étiquettes, archives, corbeille, rappels, résultats de recherche), les documents sont **mêlés aux notes et listes**,
  avec la même carte (Q6).
- **Notes masquées** : trois onglets Notes | Listes | Documents (`HIDDEN_TYPE_TABS_TAG`, réglage `hiddenOverviewTab`) ; un
  document importé là est masqué.

### Carte

- **Grille (carte A)** : bandeau de `cardImageHeight` en haut : le **haut de la page 1** (`ContentScale.Crop` aligné en haut),
  sur `surfaceHigh` tant qu'elle n'est pas lue ; badge du nombre de pages en bas à gauche (`description` et le nombre, sur le
  `scrim` du thème sombre dans les deux thèmes : noir à 64 % comme `.cnt` de la maquette, lisible sur une page blanche ; 21d
  MP4) ; « PDF » en bas à droite (`danger` / `onDanger` du thème clair dans les deux thèmes : rouge, mots blancs, comme `.pdfb`,
  la page étant toujours claire ; 21d MP5) si le document contient un PDF importé. Puis titre, texte, pastilles, étiquettes,
  comme une note. Ces couleurs d'un thème fixé viennent d'`ardoisePalette(dark)` (jetons, jamais de valeur recopiée).
- **Liste (lignes C)** : à gauche la page 1 (46 dp de large, proportion A4, entourée d'un filet `line` comme `.pg` : une page
  blanche de PDF se voit sur la carte blanche du thème clair, P4 de 21c), puis titre (`label`), une ligne de texte petite et
  grise (taille du texte des cartes moins 4, encre à 72 %), étiquettes ; à droite « N pages », « PDF » en étiquette grise
  (`ArdoiseTag`, `.crow .tag` ; le rouge est celui de la carte, 21d MP6), l'icône du rappel.
- **Image de la page 1** (`List<NotePage>.cardPage()`) : le fichier montré d'une page image (`processed`, sinon `original`) ;
  pour un PDF importé, sa première page dessinée par PDFBox (`PDFRenderer`) à partir des octets déchiffrés, en mémoire
  seulement (`Thumbnails`, clé `Thumbnails.pdfKey(nom)`). Jamais gardée en mémoire pour un document masqué (`keep = false`,
  `forget` oublie aussi la clé du PDF).
- **Texte** : celui du document ; sinon le début des **lignes lisibles du texte reconnu des pages, en gris** (`TERTIARY_ALPHA`),
  par `DocumentCardTexts` (`DocumentCardText` : le texte entier, lu dans l'index de la recherche, et le début lisible, lu dans
  les fichiers de texte ; hors du fil de l'interface, gardé par noms de fichiers de texte, jamais pour un document masqué). Une
  recherche trouvée dans une page montre l'extrait de cette page, mot surligné (texte entier : la recherche n'est pas filtrée).
  Aucune ligne lisible : rien de plus avec un titre ; sans titre, le nom de son PDF ou « Scanné le 3 nov. » (voir « Lignes
  lisibles du texte reconnu »). Tags de test : `DOCUMENT_TEXT_TAG`, `RECOGNIZED_TEXT_TAG` (le texte reconnu et ce qui le
  remplace), `DOCUMENT_PAGE_TAG`.

### Import (`DocumentImporter`)

- **Bouton « Importer… »** : `LocalFilePicker.openFiles(…, PickKind.DOCUMENTS)` (filtres images et PDF de `kdialog`, `zenity`
  ou Swing), puis `MainModel.importDocument(files)` : **un nouveau document** des fichiers, dans leur ordre, **titré d'après le
  premier fichier** (son nom sans l'extension d'une image ou d'un PDF, `documentTitleOf` de `:shared`, comme un fichier
  partagé au téléphone), ouvert dans un onglet une fois fait. Le dialogue P4 B (un dépôt puis une
  question) a été écarté au design : pas de question après le choix.
- **Glisser-déposer (P4 A)** : `DocumentDropZones`, posé sur la colonne et l'éditeur de `NotesAndEditor` (`App.kt`). Les deux
  zones apparaissent dès que des fichiers entrent dans la fenêtre (`onStarted` des cibles, `MainModel.startDrag`) :
  **« Nouveau document »** sur la colonne d'un écran des documents ou des notes (écran Notes et onglet Notes des notes
  masquées, 17.1 de 21e ; pas sur les listes), **« Ajouter à « titre » »** sur
  l'éditeur quand l'onglet affiché est un document (une note ouverte garde son dépôt en pièces jointes) (pages ajoutées à la fin, snackbar « N pages ajoutées à « titre » »). La
  zone sous le pointeur est en accent, l'autre atténuée ; un badge « N fichiers » suit le pointeur (position AWT de
  l'événement ; pas de badge quand le bureau ne donne la liste qu'au dépôt). Aucune question après le dépôt. L'éditeur d'un
  document ne prend plus les fichiers déposés en pièces jointes (`fileDropTarget` désactivé pour un document). Ce que fait un
  dépôt est dans le modèle (`dropZones`, `hoverDrop`, `drop`), testé sans interface.
- **Cibles du glisser, faites une fois** (P6 de 21c : depuis Dolphin, les zones s'affichaient mais le pointeur restait
  « interdit » et rien n'était pris, sur un document comme sur une note) : Compose (`AwtDragAndDropManager`) demande au début
  du glisser quelles cibles prennent les fichiers (`shouldStartDragAndDrop`), ne parle ensuite qu'à elles, et répond au bureau
  « refusé » tant qu'aucune n'est sous le pointeur. Or `dragAndDropTarget` refait son nœud quand l'objet `DragAndDropTarget`
  change : une cible recréée par une recomposition (les zones montrées par `startDrag`, la note survolée par `dropping`) est
  un nœud que personne n'a interrogé. Les cibles sont donc gardées (`remember` : `DocumentDropZones`,
  `rememberFileDropTarget` de la note), leurs valeurs lues par `rememberUpdatedState`. Le dépôt est accepté **en copie**
  (`acceptAsCopy`) quand la source le permet : Dolphin propose « déplacer » sous X11. Le badge « N fichiers » suit le pointeur
  en pixels de la composition : point AWT × échelle d'AWT (comme Compose), jamais × la densité de la composition (elle
  contient `UiScale`, le badge était à 15 % du pointeur à l'échelle 1,15). Test avec de vrais événements AWT
  (`DesktopDropTest`, `DesktopDrag` : la cible de Compose sur un composant jamais montré, un faux pair d'AWT qui garde les
  réponses, les actions et saveurs de Dolphin sous Wayland par KWin et sous X11 ; `--add-opens java.desktop/java.awt.dnd`
  dans `tasks.test`).
- **Image** (D7, D10, D31) : reconnue à ses premiers octets (`documentFileKind`), jamais à son nom. JPEG, PNG, WebP gardés
  tels quels ; un autre format que Skia décode (GIF, BMP…) écrit en JPEG 95 ; rotation = orientation EXIF d'un JPEG
  (`jpegExifRotation`, petit lecteur sans dépendance, comme `exifRotation` d'Android), comptée depuis les pixels. Traitée par
  `processCapture` de `:scan-core` **sans masque : image entière** (pas de TFLite sur le PC ; la détection OpenCV classique et
  le recadrage sont dans « Retravailler la page », 19), haute qualité : `processed` + `settings` (`quad = null`, `autoColorMode = COLOR`, taille de
  la photo), comme la caméra d'Android quand elle ne trouve pas de cadre. OpenCV absent : page gardée telle quelle, sa taille
  lue par Skia, `settings` sans `processed` (« attend son traitement » : le téléphone la traite). Pas de texte : la page est
  « à refaire » (`text == null`, D13).
- **PDF** (D4, D36, Q5) : compté par `PdfDocumentText.pageCount` (même code qu'Android), copié à l'octet dans `Files/`
  (`AttachmentStore`, chiffré), une entrée de `pageCount` pages ; son texte extrait par `PdfDocumentText.pageTexts` et écrit
  aussitôt (`pdfImportText` de `:shared` : `engine = "pdf"`, une page `PDF` ou `NONE`, `partial` ; même fonction qu'Android
  depuis 17), par `DocumentPages.writeText(byEditor = true)`, indexé pour la recherche. Un PDF illisible (abîmé, mot de passe)
  n'est pas ajouté.
- **Ce qui ne va pas** : un fichier qui n'est ni une image ni un PDF est laissé de côté (« N fichiers laissés de côté : un
  document prend des images et des PDF », `files_not_for_document`), un fichier illisible compté (`files_not_imported`).
  Ce qu'a fait un import est dit en **un seul message** (« 2 pages ajoutées à « … » · 1 fichier n'a pas pu être importé ·
  1 fichier laissé de côté… », `Feedback.then`, `MainModel.tellImport`) : un message remplace aussitôt le précédent, le
  premier de deux messages n'était donc jamais lu (P2 de 21c). Aucun document n'est créé quand aucun fichier n'a pu être ajouté ; les fichiers déjà écrits d'un import qui échoue sont
  supprimés. Journal sans contenu.
- Tout passe par `AttachmentStore` (chiffré) et `storage.documents` (`NotesWriter`) ; rien en clair sur le disque (les
  fichiers de l'utilisateur sont lus là où ils sont). Hors du fil de l'interface (`Dispatchers.IO`).

### Données d'essai

`SampleData` (`--sample-data`, dossiers d'essai, tests) a trois documents : « Bail de l'appartement » (deux pages scannées, leur
texte lu : la carte montre le texte reconnu en gris, la recherche « garantie » le trouve), « Contrat d'assurance » (PDF importé
de trois pages, la troisième sans texte, puis une page scannée ; un texte à lui), « Carnet de santé de Moka » (masqué). Les
comptes des tests qui comptaient le jeu (20 notes) passent à 23.

### Tests

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :shared:jvmTest --tests '*PdfImportTextTest*'
./gradlew :desktop:test --tests '*scan.DocumentImportTest*' --tests '*DocumentsModelTest*' --tests '*DocumentsScreenTest*' \
  --tests '*SampleDataTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*DocumentsScreenshotTest*'   # images Documents_* (verifyRoborazziJvm : vérifier)
./gradlew testDebugUnitTest --tests '*DocumentImportTest*'                   # Android, lecture des PDF devenue commune
```

- `DocumentImportTest` (PC, 11) : image gardée à l'octet et traitée sur l'image entière, EXIF (6 → 90°, la page tournée), autres
  orientations, PDF à l'octet avec son texte (`NONE` pour la page sans texte, `partial`, trouvé par la recherche), ordre des
  fichiers, GIF écrit en JPEG, fichiers laissés de côté et illisibles comptés (rien ne reste), pas de document sans fichier,
  ajout à la fin d'un document (masqué), document disparu, type d'un fichier par ses octets.
- `DocumentsModelTest` (12) : compte du menu, liste, recherche par le texte des pages, texte des cartes (pas gardé pour un
  masqué), documents masqués, import (titre, onglet, masqué), messages, Ctrl+N, zones du glisser, dépôts.
- `DocumentsScreenTest` (3, hors écran) : menu, colonne, carte, « Importer… » avec le faux sélecteur. Images :
  `Documents_grid`, `_list`, `_drop` (clair et sombre), `_search_light`, `_hidden` (clair et sombre).
- `DesktopDropTest` (5, P6 de 21c, vrais événements AWT) : fichiers de Dolphin (Wayland par KWin : action « copier » sans
  liste d'actions ; X11 : « déplacer » par défaut) acceptés au survol de l'onglet d'un document, de la colonne et d'une note,
  puis déposés en copie et ajoutés ; badge collé au pointeur à l'échelle 1,15.

## Visionneuse et export sur le PC (sous-étape 18)

> Dans le code depuis la sous-étape 18. Design : P2 (L et É), P5 (⋮, B, C), P6, P7 de `archive/document-scanning/design/`. Code :
> `desktop/…/editor/document/` (`DocumentViewerState` : modèle de la visionneuse, `viewerPages`, `groups` ; `DocumentViewer.kt` :
> l'onglet ; `DocumentPageImages` : les pages dessinées ; `DocumentExportDialog.kt`) ; `desktop/…/scan/DocumentExports.kt`
> (`DocumentExports`, `DocumentSettings`, `DocumentExportResult`) ; `settings/DocumentSettingsSection.kt` ; `EditorTabs`
> (`EditorTab.viewer`), `EditorPane` (icône de l'onglet, visionneuse à la place de `NoteEditor`) ; `MainModel(documentExports = …)`
> (fait par `NotesApp` avec le `PrivateTemp` de l'app) ; `BackupService.exportNote` / `exportNotes` (PDF à côté) ; commandes
> d'essai `document pdf` et `document export` (`ControlSocket`).

### L'onglet d'un document

- **La note est celle de l'éditeur** : titre, texte mis en forme, étiquettes, couleur, épinglage, rappels, enregistrements, ce que la
  base reçoit : tout passe par le `NoteEditorState` de l'onglet, avec les règles de l'éditeur (note tenue seulement tant qu'un
  changement n'est pas enregistré, enregistrement qui fusionne, version reçue montrée aussitôt, onglet d'un document masqué fermé au
  verrouillage). La visionneuse n'a que son état à elle (`DocumentViewerState`, gardé dans l'onglet, hors de la composition) :
  mode, zoom, page choisie, plis et onglets des textes, export en cours, défilements. Les pages viennent de la base (elles y sont
  écrites tout de suite par ce qui les ajoute : import, dépôt, synchro) et suivent la note de l'éditeur (`viewerPages`).
- **Pages montrées** : celles du PDF (`pdfPlan`), une par page d'un PDF importé (`ViewerPage` : numéro, entrée, fichier, page du
  PDF, rotation d'une photo qui attend son traitement). Dessinées par `DocumentPageImages` hors du fil de l'interface, une à la
  fois : une image déchiffrée, réduite (Skia) et tournée ; une page de PDF par PDFBox (`PDFRenderer`, sa `cropBox` et sa
  rotation). Largeur arrondie par paliers de 320 px (le zoom ne redessine pas à chaque cran), images gardées jusqu'à 96 Mo et le
  dernier PDF ouvert, **jamais pour un document masqué** (`mayKeep`, lu à chaque fois : rien de lui ne reste en mémoire hors de
  l'écran) ; l'instance appartient à l'onglet affiché (`remember`, fermée quand il s'en va). Une page absente (pas encore reçue)
  est relue au changement suivant de la base.
- **Mode lecture** (P2 L, toujours à l'ouverture) : barre annuler, rétablir | épingler, rappel, couleur | ouvrir avec l'app par
  défaut, ⋮ ; pages l'une sous l'autre (`LazyColumn`, défilement gardé dans l'onglet), sur `surfaceHigh` ; zoom « − 100 % + » en
  bas à droite (100 % : une page A4 en points, 595 dp ; à l'ouverture : la largeur du lecteur, **plafonnée à 100 %** : jamais
  plus grande qu'une page A4, P15 de 21c, demande de l'utilisateur sur un écran 21:9 ; un clic sur la valeur donne la **pleine
  largeur**, plus grande qu'une A4 s'il y a la place, `DocumentViewerState.fitWidth` / `fullWidth` / `unzoomedWidth` ; « Modifier
  les pages » et « Terminé » reviennent au plafond ; crans de 25 à 400 %, `ZOOM_STEPS` ; 32 dp de haut, boutons de 28 ; « − »
  et « + » sans bulle, la valeur et « Page X sur N » avec la leur **au-dessus** d'eux, jamais dessus, P17 de 21c : voir
  « Aller à une page ») ; chaque
  page est une feuille à coins carrés (`.pg`, 21d MP14), **sans numéro dessiné dessus** (P14 de 21c, demande de l'utilisateur :
  « Page X sur N » le dit ; le `.pn` de la maquette, 21d MP7, est retiré, de la visionneuse des PDF joints aussi) ; « Modifier
  les pages » en bas à gauche : l'icône d'un crayon, qui s'étend en « Modifier les pages » au survol et au focus, absente sans
  page ; panneau de la note à droite (340 dp, 320 dans un panneau de moins de 760 dp, P6 ; **redimensionnable**, P15 de 21c :
  son bord gauche se tire, `PanelEdge`, bande de 8 dp sur le trait, pointeur de redimensionnement, le panneau suit le pointeur,
  entre 260 et 640 dp, le lecteur garde 280 dp ; largeur gardée à la fin du glisser dans les réglages, la même pour tous les
  onglets, `DocumentSettings.PanelWidth`, clé `desktopDocumentPanelWidth` propre au PC et non exportée, 0 : celle de la maquette ;
  un double clic sur le bord la remet) : « N pages · modifié … » (« modifié » en minuscule après le point), titre, étiquettes,
  texte du document modifiable (Q4), puis, au pied du panneau quelle que soit la longueur du texte (colonne au moins aussi haute
  que le panneau, 21d MP8), « Texte reconnu des pages » replié à chaque ouverture d'un document (P15 de 21c : « toujours
  replier le menu OCR par défaut », déjà le cas, gardé par un test) : déplié, le texte lu de chaque page sous « Page N »,
  sélectionnable, et « Copier » ; ses lignes lisibles seulement, « Tout afficher » pour le reste (voir « Lignes lisibles du
  texte reconnu »). Document sans page (P7, 21d MP11) : pas de panneau ; sous la barre, titre, étiquettes et
  « 0 page » (le texte du document seulement s'il en a un), puis au milieu de tout l'onglet la zone en pointillés « Aucune
  page », « Glissez ici des images ou des PDF, ou » et « Importer… », puis « Les pages scannées avec le téléphone arrivent ici
  par la synchronisation. » (le dépôt de 17 marche aussi sur cet onglet).
- **Mode édition** (P2 É, l'onglet prend l'icône `edit`) : barre annuler, rétablir | outils de la page (`PageTools`, faits en
  19 : voir « Retravail des pages sur le PC ») | « Ajouter des pages… » (sélecteur du système, `PickKind.DOCUMENTS`, puis `MainModel.addToDocument`),
  « Terminé », ⋮ ; sous la barre : titre, puis sur la ligne des étiquettes, juste après elles (`LabelTags(trailing)`, 21d
  MP9), « N pages · modifié … », ou pour un document qui contient un PDF « 4 pages · contrat.pdf (3 pages) et 1 page
  scannée » (`pagesLine`, 21d MP15) ; bande des pages (104 dp, miniatures de 76, la choisie entourée d'un trait d'accent de
  2,5 dp à 3 dp d'elle ; groupée « PDF » / « SCANNÉES » en légendes de section quand le document contient un PDF, étiquette
  « PDF » rouge sur ses pages dans les deux thèmes ; clic ou flèches pour choisir ; clic droit : « Copier le texte reconnu »,
  « Enregistrer l'image… » d'une page image) ; la page en grand, entière dans la scène mais pas plus grande qu'une page A4 à
  100 % (P15 de 21c ; un clic sur la valeur du zoom : entière dans la scène sans plafond), puis au zoom choisi ; zone de texte de
  92 dp (`.txtbar` : les onglets et deux lignes, en `subtext`) à deux onglets, « Texte du document » (par défaut, modifiable) et
  « Texte reconnu · page N » (lecture seule, sélectionnable, bouton copier), soulignés droit jusqu'à leurs bouts ; le chevron à
  droite des onglets la replie (« Masquer le texte » / « Afficher le texte », `DocumentViewerState.textOpen`) et la page prend la
  place ; un onglet touché la déplie (21d MP10). Outils, menu complet de la bande et glisser : 19.
- **Raccourcis** : Ctrl+Maj+E « Exporter en PDF… » (18.4 de 21e ; Ctrl+E jusque-là), Ctrl+Maj+O « Ouvrir avec l'app par
  défaut », Ctrl+G « Aller à la page », Ctrl+Z / Ctrl+Maj+Z / Ctrl+Y, Ctrl+S ; dans le texte : Ctrl+B, Ctrl+I, Ctrl+E
  (chasse fixe, comme dans une note), Ctrl+Maj+X, Ctrl+M ; Échap sort du champ.
- **Aller à une page** (P13 de 21c, demande de l'utilisateur : « comme dans les visionneuses PDF de base ») : « Page X sur N »
  est un champ (`PageNumberField`, `editor/document/PageNumberField.kt`), à gauche du zoom dans le lecteur (la page la plus
  visible) et dans la scène du mode édition (la page choisie), dans la barre du haut de la visionneuse des PDF joints
  (`PdfViewer`, où le lecteur n'a pas le sien : `Reader(pageNumber = false)`). Un clic (bulle « Aller à la page (Ctrl+G) »)
  ou Ctrl+G l'ouvre sur le numéro montré, sélectionné ; seulement des chiffres, autant que N en a ; Entrée y va
  (`DocumentViewerState.goToPage` : défilement du lecteur, ou page choisie en édition), un nombre au-delà de N va à la
  dernière page, 0 à la première ; Échap ou un clic ailleurs le referment sans rien changer (Échap ne ferme pas la
  visionneuse d'un PDF joint) ; le focus revient à l'onglet (ses raccourcis). État : `DocumentViewerState.pageJumpOpen`,
  `shownPage`. Les mots autour du champ viennent de `page_of` (`pageOfParts`, un nombre repère à la place du numéro). Tests :
  `DocumentGoToPageTest` (lecture et édition, clic et Ctrl+G, Échap, bornes), `EditorPdfViewerTest.aPageNumberTypedGoesToThatPage` ;
  images `DocumentViewer_go_to_page_light`, `DocumentViewer_go_to_page_edit_dark`, `Attachments_pdf_viewer_go_to_page_*` ; les
  images du lecteur et du mode édition montrent « Page X sur N » à gauche du zoom. Partie Android : A27 de 21b.
- **Bulles du zoom** (P17 de 21c, demande de l'utilisateur : « ça empêche de cliquer sur les boutons ») : « − » et « + » n'ont
  plus de bulle (`ArdoiseToolButton(tooltip = false)`, leur nom reste pour les lecteurs d'écran) ; celles de la valeur
  (« Ajuster à la largeur ») et de « Page X sur N » sont au-dessus d'eux (`ArdoiseTooltip(above = true)`), dans le lecteur, le
  mode édition et la visionneuse des PDF joints (en dessous s'il n'y a pas la place au-dessus). Cause : la bulle du design commun était
  posée sous le pointeur, remontée sur lui en bas de la fenêtre, et prenait les clics (corrigé pour toutes, voir
  [desktop-regles](desktop-regles.md)). Tests : `DocumentZoomTooltipTest` (lecture, édition),
  `EditorPdfViewerTest.theZoomButtonsHaveNoTooltipAndTheOthersAreAbove`, `ArdoiseTooltipTest` ; images
  `DocumentViewer_zoom_tooltip_light`, `DocumentViewer_page_tooltip_edit_dark`, `Attachments_pdf_viewer_page_tooltip_light`.

### Exports (P5, D9, D31)

- **Menu ⋮** : « Exporter en PDF… » (Ctrl+Maj+E), « Enregistrer les pages en JPEG… », « Ouvrir avec l'app par défaut »
  (Ctrl+Maj+O), puis Archiver, Masquer, Mettre à la corbeille (dans la corbeille : Restaurer, Supprimer définitivement). Sans
  page : pas d'export.
- **« Exporter en PDF… »** : si « Demander la qualité à chaque export » (par défaut), le dialogue P5 B (520 dp) : nom du
  fichier (`<titre>.pdf`) dans un champ à bord en lecture seule (`ArdoiseTextField(readOnly)`), qualité en segments Basse | Équilibrée | Haute (celle des paramètres d'abord), une ligne avec l'usage de la
  qualité et sa taille (mesurée en écrivant le PDF sans le garder, la qualité choisie d'abord puis les deux autres ;
  « Mesure de la taille… » avant), « Le texte reconnu par le téléphone est inclus : le PDF est cherchable. », puis « Ouvrir avec
  l'app par défaut » à part (icône `open_in_new`), « Annuler », tous deux en encre, et « Exporter… » plein (le sélecteur de
  fichiers du système, `LocalFilePicker.saveFile`) ; petits boutons (`ArdoiseDialog(confirmFilled = true)`, `.dbtn.s`, 21d MP3).
  Sinon, le sélecteur tout de suite, en qualité par défaut. Message « Exporté dans « nom » » avec « Ouvrir » (B1 de 21f) :
  le PDF écrit, ouvert par l'app par défaut (`Feedback.file`, `MainModel.showExported`, `LocalFileOpener` dans
  `FeedbackSnackbars`) ; de même « N images enregistrées » ouvre leur dossier, et l'export de notes (« N notes exportées »)
  le fichier choisi ou le dossier (image `Export_open_*`, `ExportOpenScreenTest`).
- **« Ouvrir avec l'app par défaut »** : le PDF (qualité par défaut, ou celle du dialogue) écrit dans un dossier de
  `PrivateTemp` sous `<titre>.pdf`, puis `LocalFileOpener` (`xdg-open`) ; gardé jusqu'à l'arrêt de l'app (l'autre application le
  lit quand elle veut), jamais ailleurs. Aucune application : « Aucune application valide n’a été trouvée ».
- **« Enregistrer les pages en JPEG… »** : un dossier (`chooseFolder`), un JPEG par page en qualité par défaut, `<titre> - 01.jpg`…
  (comme Android), jamais par-dessus un fichier là (` (1)` après le titre) ; une page image est l'image du PDF de la qualité (en
  gris pour le noir et blanc), une page de PDF importé est dessinée sur blanc par PDFBox (côté le plus long : celui d'une A4 de
  la qualité, comme `pdfPageSide` d'Android). « Enregistrer l'image… » (menu de la bande) : le fichier de la page tel quel,
  sans ses métadonnées (`imageWithoutMetadata` : JPEG, PNG et WebP, 21c.8 de 21e).
- **Erreurs** (`DocumentExportResult`) : pages pas encore sur ce PC (`MissingPageFilesException`, rien d'écrit : « Des pages ne
  sont pas encore sur ce PC… »), page illisible, échec d'écriture ; rien n'est laissé (fichier effacé). Pendant un export, les
  boutons attendent (`busy`).
- **Qualité par défaut** (P5 C, R3, D31) : section « Documents » des paramètres (après Apparence, `SettingsSlot.DOCUMENTS`) :
  « Qualité d'export par défaut » en segments à droite de son titre, sur sa ligne (`ArdoiseRowTrailing.Content`, largeur de
  leurs mots, 21d MP22), sous la clé d'Android **`documentExportQuality`** (`low`, `balanced`, `high`,
  Équilibrée par défaut : un fichier de réglages exporté par une app s'importe dans l'autre), et « Demander la qualité à chaque
  export » (`desktopAskExportQuality`, propre au PC, oui par défaut). « Ouvrir avec l'app par défaut » ne demande jamais.
- **PDF à côté des exports (D29)** : TXT, Markdown, HTML, JSON d'un document, depuis le menu « Exporter… » de la sélection ou de
  l'éditeur : `<nom>.pdf` à côté de `<nom>.md` (nom libre pour les deux : `Bail (1).md` et `Bail (1).pdf`), en qualité par
  défaut ; un document seul (sélecteur de fichier, pas de dossier : le PC écrit à côté du fichier choisi) aussi. Un PDF
  impossible est laissé de côté, le texte exporté, le message le dit.
- **Tailles** : `fileSizeText` (unités de 1000, comme `formatShortFileSize` d'Android ; nombre par `SystemFormats.decimal`, mots
  `desktop_size_kb` / `desktop_size_mb`).

### Essais

```bash
# Dossier d'essai neuf (jeu d'exemple : « Bail de l'appartement », « Contrat d'assurance » (PDF + page), « Carnet de santé de Moka » masqué)
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai-18 --trial --sample-data &
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai-18 --control "document pdf <id> high /tmp/notes-essai-18-out/bail.pdf"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai-18 --control "document export MD /tmp/notes-essai-18-out <id>"
pdfinfo /tmp/notes-essai-18-out/bail.pdf && pdftotext /tmp/notes-essai-18-out/bail.pdf - | head
# Fenêtre capturée sur un document (rendu de l'app, jamais une capture du système)
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=<id>
```

### Tests

- `DocumentViewerStateTest` (9) : pages d'un PDF une à une, groupes de la bande, mode lecture à l'ouverture et pas d'édition sans
  page, crans du zoom, « Ouvrir avec l'app par défaut » (PDF seulement dans `PrivateTemp`, texte lu cherchable, aucune
  application), « Exporter en PDF » avec la question (tailles mesurées, qualité choisie) et sans (qualité par défaut), JPEG des
  pages (noms, jamais par-dessus), pages absentes (rien d'écrit), réglage partagé avec Android.
- `DocumentTabTest` (4) : visionneuse d'un document (pas d'une note), enregistrement qui fusionne avec des pages ajoutées
  pendant la frappe, version reçue montrée, onglet d'un document masqué fermé au verrouillage.
- `DocumentPdfBesideTest` (3) : Markdown de plusieurs notes avec le PDF de chaque document à côté (texte de l'OCR dedans), noms
  libres, document seul à côté du fichier choisi dans la qualité par défaut, PDF impossible compté. `backup.DocumentExportTest`
  suit (`NotesExportResult`).
- `DocumentViewerScreenTest` (hors écran) : carte → lecture, « Modifier les pages », bande, texte reconnu de la page,
  « Terminé », zoom ; texte tapé dans le panneau enregistré ; ouvrir avec (faux) et ⋮ › Exporter en PDF (faux sélecteur) ;
  Ctrl+Maj+E, dialogue, « Haute », « Exporter… » ; paramètres › Documents › « Haute » ; barre du mode édition entière (⋮ compris)
  à 1280, 780 et 600 px (P1 de 21c).
- `DocumentMockupTest` et `main.DocumentCardsMockupTest` (hors écran, 21d) : un test par écart à la maquette corrigé (MP3 à MP15,
  MP22, MP23 et P4 de 21c), qui exige la valeur de la maquette (couleurs au pixel, tailles, places, libellés).
- `DocumentViewerSizeTest` (P15 de 21c) : fenêtre large (2400 dp), page de 595 dp à l'ouverture, pleine largeur au clic sur la
  valeur du zoom, page en grand du mode édition plafonnée aussi ; texte reconnu replié à chaque ouverture ; bord du panneau tiré
  (le panneau suit le pointeur, largeur gardée et reprise par un autre document, bornes, double clic). Pas de numéro sur les
  pages (P14) : `DocumentMockupTest.noNumberIsDrawnOnThePages`, `EditorPdfViewerTest.noNumberIsDrawnOnThePages`.
- Images `DocumentViewer_*` (13) : lecture claire et sombre, bouton d'édition déplié, texte reconnu déplié et zoom, édition
  (claire, sombre, texte reconnu d'une page de PDF), dialogue d'export clair et sombre, fenêtre étroite en lecture et en édition,
  document vide, document masqué ; fenêtre large (P15) : `DocumentViewer_wide_light` (page plafonnée à une A4),
  `DocumentViewer_wide_full_width_dark` (panneau élargi à 520 dp, pleine largeur). Les images des paramètres montrent la
  nouvelle section.

## Retravail des pages sur le PC (sous-étape 19)

> Dans le code depuis la sous-étape 19. Design : P2 É (outils de la page), P3 A (retravail dans l'onglet), D10, D25 de
> `archive/document-scanning/design/`. Code : `desktop/…/scan/DocumentReworks.kt` (`DocumentReworks`, `ReworkResult`,
> `ReworkPhoto`), `desktop/…/editor/document/` (`PageReworkState`, `PageReworkView.kt`, `DocumentViewerState` : `rotate`,
> `setColorMode`, `startRework`, `applyRework`, `requestDelete`, `moveToFirst`, `drop`, `moveBy` ; `DocumentViewer.kt` :
> `PageTools`, `StripMenu`, glisser de `PageStrip`), `desktop/…/data/DocumentPages.reworkProcessed`, commande d'essai
> `document rework` (`ControlSocket`) ; commun avec Android : `scan-core/src/crop/` (paquet `com.klaver.notes.documentcrop`)
> et `findPageOnPhoto` de `:scan-core` (`PageDetection.kt`).

### Outils de la page (P2 É)

- **Barre du mode édition** : annuler, rétablir | pivoter à gauche, à droite (Ctrl+Maj+← / →), « Retravailler la page… »
  (Entrée), couleur (`auto_fix` : menu Auto, Couleur, Gris, N&B, le mode de la page coché), supprimer la page (Suppr) |
  « Ajouter des pages… », « Terminé », ⋮. Pivoter, recadrer et couleur sont grisés sur une page de PDF importé (D4, P7) ; dans la
  corbeille, aucun outil (rien ne change les pages d'un document supprimé). « Ajouter des pages… » et « Terminé » sont de petits
  boutons (`ArdoiseButtonSize.Small`, control-sm, texte subtext : `.dbtn.s` de la maquette), sans trait après les outils : à la
  taille par défaut de la fenêtre (éditeur d'environ 628 dp), la barre tient avec le ⋮ ; plus étroite, « Ajouter des pages… »
  cède la place : son icône seule, son nom dans sa bulle (21c.1 de 21e, `AddPagesButton` : la largeur du bouton avec ses mots
  mesurée à part, hors sémantique), et « Terminé » et ⋮ restent entiers (P1 de 21c, `DocumentViewerScreenTest.theMenuIsIn…`,
  `inAnEditorTooNarrowAddPagesIsItsIconAlone`).
  « Ajouter des pages… » et « Annuler » du retravail sont écrits en `ink`, comme la maquette (`.dbtn.t`), pas en accent
  (`InkText`, A20 de 21b, `DocumentButtonColorsTest`).
- **Menu du clic droit de la bande** (P2 É) : pivoter à gauche, à droite, « Retravailler la page… », « Copier le texte reconnu » |
  « Placer en premier », « Enregistrer l'image… » (page image) | « Supprimer la page ». Les raccourcis sont écrits dans les
  libellés (`desktop_key_enter`, `desktop_key_delete`).
- **Ordre** : glisser une page dans la bande (une ligne en accent montre où elle va), ou Alt+↑ / ↓ ; un PDF importé se déplace
  entier et rien ne va entre ses pages (Q5 : déposée avant une page d'un PDF autre que la première, elle va après le PDF). La page
  choisie suit sa page (sélection par clé, `DocumentViewerState.selected`).
- **Supprimer** : toujours demandé (« Supprimer cette page ? », aussi pour une page d'un PDF importé, qui part seule depuis P9
  de 21c : voir « Supprimer une page d'un PDF importé ») ; fichiers supprimés par `DocumentPages.remove` comme sur Android.
- **Touches** : Ctrl+Maj+← / → hors du titre et du texte ; Entrée et Suppr seulement quand l'onglet lui-même ou la bande a le
  focus (un clic sur une page de la bande l'y met) : un bouton focalisé garde Entrée.
- Une page en cours de traitement montre une roue sur sa vignette et sur la page en grand (`DocumentReworks.working`). « Page
  « texte à refaire » » : aucun indicateur (P7).

### « Retravailler la page » (P3 A)

- Dans l'onglet, à la place de la barre, de la bande et de la page du mode édition (`DocumentViewerState.rework`,
  `PageReworkView`) : barre « × », « Retravailler la page 2 », « · original de la photo », « Annuler », « Appliquer » (petits
  boutons de 32 dp, `ArdoiseButtonSize.Small`, comme « Terminé » du mode édition, 21d MP23).
- **Photo d'origine** sur fond sombre quel que soit le thème (`surface` des couleurs sombres du design commun, `#1d1d21` de la
  maquette, 21d MP13 ; avec l'accent de l'utilisateur : `LocalArdoiseAccent`, ajouté au thème du PC), réduite à 2048 px (comme le recadrage du téléphone), décodée par OpenCV sans son
  EXIF (`decodeOriginal`), tournée comme la page. **Cadre** en accent, poignées aux coins et au milieu des bords (comme M3 B du
  téléphone : un bord se tire en entier ; même `QuadEditingHandler`) ; la poignée prise ou choisie est plus grosse.
- **Loupe près du pointeur** (P3 A ; le téléphone la met dans le coin opposé au doigt) : en haut à droite du pointeur, de l'autre
  côté quand elle sortirait de la photo (`loupeCenterNearPointer`), × 3, réticule, cadre dedans ; seulement pendant qu'une poignée
  est tenue.
- **Clavier** : les flèches déplacent la poignée choisie (le premier coin par défaut) d'un pixel de la photo (dix avec Maj), un
  bord perpendiculairement à lui-même ; Échap annule, Entrée applique.
- **Panneau de 260 dp** (titres en légendes de section, en capitales : `ArdoiseSectionCaption`, `.cap` ; petits boutons
  `secondary` côte à côte, `ArdoiseButtonSize.Small` ; 21d MP13, le contour de la maquette est Q5 de 21b) : Cadre (« Détecter »
  `document_scanner`, « Image entière »), aide, Rotation (Gauche, Droite), Couleur
  (Auto, Couleur, Gris, N&B, chacun avec son aperçu, le choisi sur l'accent), Résultat (l'aperçu du mode choisi). Les aperçus
  sont faits comme la page le sera (`reworkPage` en qualité basse) depuis la photo réduite à 1024 px, 150 ms après le dernier
  changement du cadre ou de la rotation (`PageReworkState.previewsUpToDate`).
- **« Appliquer »** ferme le retravail et refait la page si le cadre, la rotation ou la couleur a changé (`PageFrame.change`, le
  même que le téléphone : une page sans cadre en garde aucun tant que son cadre est la photo entière). « Annuler », « × », Échap :
  rien ne change.
- Une page qui attend son premier traitement (photo du téléphone pas encore traitée, `awaitsProcessing`) ne s'ouvre pas :
  « Cette page est encore en traitement » ; photo pas encore sur ce PC : message dans la scène, « Appliquer » grisé.

### Une page refaite depuis sa photo, sur le PC

- `DocumentReworks.rework(noteId, pageId, change)` : **toujours depuis l'original** (déchiffré en mémoire, jamais sur le disque),
  par `reworkPhoto` (commun, `reworkPage` de `:scan-core`, haute qualité D31) ; le nouveau fichier sous un nom neuf
  (`AttachmentStore`), puis `DocumentPages.reworkProcessed` : écrit **seulement si la page est encore celle qui a été lue**
  (même `processed`, mêmes `settings`), sinon le fichier est supprimé et tout recommence depuis la page telle qu'elle est (reçue
  du téléphone entre-temps), trois fois au plus. Une à la fois, dans l'ordre demandé, dans la portée de `DocumentReworks` (une
  page demandée est faite même si l'onglet se ferme).
- Résultats (`ReworkResult`) : `DONE`, `UNCHANGED`, `GONE` (page, document disparus, ou PDF), `NO_ORIGINAL` (« La photo de cette
  page n'est pas encore sur ce PC… »), `PROCESSING`, `FAILED` (« La page n'a pas pu être retravaillée », journal sans contenu).
- **Texte (D25)** : rien à poser. Le texte reste (la recherche trouve toujours la page) et la page est « à refaire » d'elle-même
  (`needsText` : son empreinte a changé). Le téléphone la relit en fond dès qu'elle et son fichier arrivent (12) et renvoie le
  texte. Écrites tout de suite en base, les pages suivent l'onglet par sa note (`NoteEditorState`), comme un import.
- Ordre et suppression : `DocumentReworks.move`, `remove` (sur `DocumentPages.move`, `remove`).

### Code commun avec Android (`scan-core/src/crop/`)

- Ce que fait le recadrage sans son écran, compilé par `:android` et par `:desktop` sur leur Compose (comme `src/pdfbox/`) :
  `PageFrame` (le cadre et la rotation d'une page recadrée, `change`, `toShown`, `toOriginal` ; `PageCrop` d'Android l'étend
  avec sa photo), `QuadEditingHandler`, `QuadCoordinateUtils`, `CropScreenState`, `Rotation`, conversions des réglages
  (`toQuad`, `toPageQuad`, `toColorMode`…), `reworkPhoto` (la page refaite depuis les octets de la photo et ses réglages),
  `detectPageClassically`, `awaitsProcessing`. Repris de FairScan pour la plupart (en-têtes gardés), déplacés d'Android.
- Leurs tests (`scan-core/src/cropTest/`, repris de FairScan et `PageFrameTest`) tournent dans les tests des deux apps
  (`testDebugUnitTest` et `:desktop:test`, paquet `com.klaver.notes.documentcrop` ; assertj ajouté aux tests du PC).
- Propre à chaque app : l'écran (`CropScreen`, `MagnifyingGlass` dans le coin opposé au doigt sur Android ; `PageReworkView`,
  loupe près du pointeur sur le PC), la détection (segmentation LiteRT puis `detectPage` sur Android ; `findPageOnPhoto` sur le
  PC).

### « Détecter » sans modèle (D10)

`findPageOnPhoto` (`:scan-core`, `PageDetection.kt`, code de Notes) : la photo réduite à 512 px, ses bords (Canny, seuils tirés de
la médiane) ; des cadres proposés par les régions que ferment les bords, par les parties claires (Otsu) et par les parties claires
et peu colorées (papier : saturation basse, valeur haute), chacun le contour convexe d'une région ramené à quatre coins ; gardé :
celui dont les quatre côtés tombent le mieux sur des bords de la photo (au moins 55 % du contour), assez grand (8 % de la photo),
le plus grand à égalité. Aucun : « Aucune page trouvée sur la photo ». Sur les deux photos de référence de FairScan, le cadre du
Pixel 7 (LiteRT) à 0,03 près (`PageDetectionTest`, cadres relevés par `PageReworkDeviceTest`) ; sur la photo d'exemple du PC, la
feuille. Moins sûr que le modèle sur une photo difficile (papier sur fond clair, page coupée) : le cadre reste à ajuster à la main.

### Même page sur les deux apps

- **Contrat** (`scan-core/src/reworkContract/`, `PageReworkContract`) : 8 pages faites depuis les deux photos de référence avec
  des réglages donnés (cadre du téléphone, rotations, Auto, Couleur, Gris, N&B, image entière, photo seule). Pages de référence :
  celles du PC (OpenCV 4.9.0), dans `scan-core/src/fixtures/rework/` (`rework.digest` : taille, codage, SHA-256 ; `<cas>.png` :
  copie réduite à 320 px, sans perte), refaites à l'identique par `PageReworkFixturesTest` (`NOTES_RECORD_FIXTURES=1` : les
  enregistrer de nouveau) et par l'app PC elle-même (`DocumentReworksTest`, mêmes octets).
- **Tolérance** (OpenCV 4.12.0 sur Android, autres codeurs JPEG) : même codage, même taille à 1 pixel près, et sur les copies
  réduites un écart moyen d'au plus 1,0 sur 255 et au plus 0,5 % des pixels écartés de plus de 48. Elle refuse un autre mode de
  couleur ou un autre cadre (`PageReworkFixturesTest`).
- **Mesuré sur le Pixel 7** (2026-11-22, `PageReworkDeviceTest`) : mêmes tailles et codages pour les 8 cas ; écart moyen 0,0000 à
  0,0001 en JPEG, 0,008 et 0,013 en noir et blanc (PNG), aucun pixel au-delà de 48 ; à l'octet près seulement pour la photo seule
  et `img02-auto` : les octets des JPEG diffèrent (codeurs), pas l'image.

### Essais

```bash
# Une page du téléphone retravaillée par le PC, OCR refait en fond sur le téléphone, recherche des deux côtés (Pixel 7 ↔ PC)
NOTES_E2E_DIR=/tmp/notes-essai-19 scripts/sync-e2e.sh --build appairage document-retravail
# À la main, sur un dossier d'essai : `document rework <id> <page> left|right color=auto|color|gray|bw frame=detect|whole|<8 nombres>`
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai-19 --control "document rework <id> <page> frame=detect color=gray right"
```

### Tests

- `PageDetectionTest` (`:scan-core`, 5) : feuille de la photo synthétique, cadres du téléphone sur les deux photos de référence,
  rien sur une photo unie ou du bruit, pas un cadre du seul texte d'une page qui remplit la photo. Images de contrôle :
  `scan-core/build/test-images/detection/`.
- `PageReworkFixturesTest` (`:scan-core`, 2) et `PageReworkDeviceTest` (Pixel 7, 2) : voir « Même page sur les deux apps ».
- `DocumentReworksTest` (PC, 8) : page tournée refaite depuis sa photo (nouveau fichier, ancien supprimé, photo gardée, texte
  gardé et « à refaire », trouvée par la recherche), N&B en PNG puis Auto, mêmes réglages : rien ; mêmes octets que les pages de
  référence ; page changée entre-temps refaite depuis la page reçue (les deux changements, aucun fichier en trop) ; PDF, page
  disparue, photo absente, photo en attente ; « Détecter » et aperçus ; photo absente ; ordre et suppression avec les fichiers.
- `PageReworkStateTest` (PC, 7) : ouverture (photo, cadre, couleur, aperçus), rotation et aperçus tournés, « Détecter » et
  « Image entière », flèches au pixel (coin, bord), couleur et résultat, photo absente, place de la loupe.
- `DocumentPageToolsTest` (PC, 7) : rotation et couleur (texte gardé), retravail annulé puis appliqué (cadre, rotation, N&B),
  « Appliquer » sans changement, suppression demandée puis faite (une page de PDF seule, P9 ; rien d'autre sur une page de
  PDF), ordre (placer
  en premier, dépôt dans la bande, Alt+↓, la page choisie suit), corbeille, photo absente dite.
- `DocumentViewerScreenTest.theToolsOfThePageAndTheReworkInTheTab` (hors écran) : « Pivoter à droite », Ctrl+Maj+←, Entrée dans
  la bande, Échap, l'outil de recadrage, « Détecter », N&B, « Appliquer », Suppr puis « Supprimer ».
- `DocumentGesturesTest` (hors écran, 21c) : les gestes de la liste finale de 21 qu'un agent ne peut pas faire sur l'app
  réelle : Ctrl+3, Ctrl+N (import) et Ctrl+Maj+N, import avec un fichier laissé de côté et un illisible (un seul message),
  molette et zoom jusqu'à 25 % (« − » grisé), crayon au survol et par Tab (anneau), « Copier » et un mot choisi puis Ctrl+C
  (faux presse-papiers), texte tapé puis onglet rouvert et Ctrl+Z, flèches de la bande, clic droit d'une vignette (copier le
  texte, enregistrer l'image : nom proposé, octets de la page), Ctrl+Maj+O et « Ouvrir avec l'app par défaut » du dialogue
  (faux ouvreur, qualité choisie), ⋮ › JPEG, raccourcis des outils (nom et infobulle), menu de couleur coché, poignées du
  retravail à la souris (coin, bord, loupe tenue) et aux flèches (Maj : dix), aperçus qui suivent « Gauche », « Placer en
  premier », glisser (ligne d'accent `DOCUMENT_DROP_LINE_TAG`) et Alt+↓ / ↑, page scannée glissée dans un PDF (après lui),
  Entrée et Suppr dans le titre et le texte. `showMainWindow(clipboard = FakeClipboard())` pour copier sans le presse-papiers
  de la session.
- Images : `DocumentViewer_rework_light`, `_rework_dark` (tournée, en gris), `_rework_loupe_light`, `_edit_tools_light`,
  `_delete_pdf_light` ; les images `DocumentViewer_edit_*` et `_narrow_edit_light` montrent les outils.
- Les tests repris de FairScan du recadrage (`scan-core/src/cropTest/`) sur les deux apps ; `PageCropTest` d'Android est devenu
  `PageFrameTest`.

## Comportements par type (sous-étape 05)

> Dans le code depuis la sous-étape 05. Code commun : `shared/…/model/DocumentText.kt` (`textsByPage`, `DocumentExportText`,
> `importedFromJson`) et `PageDuplicates.kt`. Tests : `DocumentTextTest` (`:shared`), `DocumentBehavioursTest` (Android),
> `backup.DocumentExportTest`, `NoteEditorListTest.aDocumentIsNeverConverted…`, `ReminderListTest` (PC).

Chaque endroit qui traite les notes selon leur type, et ce qu'y fait un document :

| Où | Ce que fait un document |
| --- | --- |
| Exports TXT, Markdown, HTML, JSON (Android `exportPlainTextFile` et `BaseNote.toTxt` / `toMarkdown` / `toHtml` / `toJson` ; PC `NoteExport`, `BackupService.exportNote` / `exportNotes`) | le titre (nom du fichier, titre de la page HTML), le corps, puis une section par page qui a un texte : « --- Page 3 --- » (TXT), « ## Page 3 » (Markdown), `<h3>Page 3</h3>` et un paragraphe (HTML), avant les images jointes ; les numéros sont ceux des pages du document (un PDF compte toutes ses pages), une page sans texte est sautée. JSON : `body`, `spans` et `pageTexts` (le texte de chaque page, toutes les pages, vides comprises), pas les pages elles-mêmes. Même texte sur les deux apps (`DocumentExportText`). Le texte est lu dans les fichiers de texte (`textsByPage`), jamais dans l'index de la recherche, qui peut manquer une ligne. « Page » n'est pas traduit, comme « Attached Images » |
| PDF à côté (D29) | Android (15) : `exportDocumentPdfBeside` écrit `<nom>.pdf` à côté du fichier de chaque document, dans le dossier choisi ; un document seul dans un format texte demande un dossier (`ExportMimeType.needsFolder`). Voir « Export sur Android ». PC (18) : `BackupService.exportNotes` passe `besideDocument` à `NoteExport.exportToFolder` (`DocumentExports.writePdfBeside`, qualité par défaut) ; un document seul (`exportNote`) a son PDF à côté du fichier choisi, dans son dossier (le PC sait écrire à côté : pas de dossier à demander). Les PDF qui n'ont pas pu se faire sont comptés et dits (`desktop_document_pdfs_not_made`). Voir « Visionneuse et export sur le PC » |
| Export PDF d'une note (Android) | pour un document, le PDF de ses pages (15, `exportPdfFile` → `writeDocumentPdf`), jamais son texte imprimé ; proposé dans la feuille « Exporter » de l'éditeur et le sous-menu de la sélection comme pour une note |
| Import JSON (Android `String.toBaseNote`, PC `NotesImporter.jsonNote`) | un JSON de document revient en **note** (`importedFromJson`) dont le corps est le corps du document suivi du texte de ses pages, comme son export TXT : rien du texte ne se perd, et aucun document sans ses pages n'est créé (un JSON n'a pas les fichiers). La mise en forme reste sur le début du texte. Réimporté, c'est un doublon de la note importée |
| « Convertir » (D27) | absent du menu d'un document : Android `MoreNoteBottomSheet.actionGroups(folder, hidden, type)`, PC `NoteEditorState.canConvert` (menu de l'éditeur) ; les fonctions de conversion ne font rien pour un document (04). Aucun menu « Convertir » ne propose Document |
| Widgets (D28) | jamais proposés ni montrés : `ConfigureWidgetActivity` (`documentsPickable = false`, `PickNoteActivity.canPick`), `WidgetProvider.canShow(type)`. Un widget qui nommerait un document (il ne peut pas en choisir, et une note ne devient jamais un document) le traite comme une note disparue : `updateWidget` (par `BaseNoteDao.getTypeOfNote`) oublie le widget et propose d'en choisir une autre, `WidgetFactory` ne montre rien. Un lien vers une note peut viser un document (`PickNoteActivity` des liens) |
| Doublons d'un import ou d'une restauration (Android `DuplicateNotes`, PC `NoteDuplicates`) | tout ce qui est comparé pour une note, plus les pages dans l'ordre (`PageDuplicates`) : genre, nombre de pages, réglages, nom d'origine et type du fichier d'origine, fichiers d'origine et traités comparés par leur contenu, texte lu de chaque page, « OCR à refaire » ou non. Pas comparés : identité des pages, noms des fichiers, détails des fichiers de texte (date, moteur, places des mots). Dans le doute (fichier absent), pas un doublon |
| « Dupliquer » (Android, sélection et éditeur) | la copie a ses pages et ses fichiers (04) et son texte est indexé tout de suite (`PageTexts.index(context, pages)`) : la recherche la trouve comme l'original (rouge avant 05 : la copie n'était trouvée qu'au démarrage suivant). Le PC n'a pas de « Dupliquer » |
| Rappels | comme une note : notification avec le titre et le corps (Android `createNotification`, PC `reminderNotification`), rien du document s'il est masqué ; l'écran des rappels du PC le liste comme une note |
| Notes masquées | comme une note : requêtes de 04 ; masquer et ne plus masquer marchent pour un document des deux côtés (même action). Android (08) et PC (17) : l'écran des notes masquées a son onglet Documents, qui le liste (ainsi que sa recherche, ses archives et sa corbeille) ; jamais hors de cet écran |
| Corps trop long (Android `CommonDao.importBackup`, `NotesImporter`, `DataSchemaMigrations`, `NoteSplitUtils`) | jamais découpé en plusieurs notes (le découpage ne vaut que pour `NOTE`) : un document ne se coupe pas, ses pages iraient à une seule part. À la restauration, le corps d'un document plus long que la limite de l'app (393 216 caractères) est **coupé à la limite**, pages gardées (`CommonDao.withDocumentTextWithinLimit` ; la lecture d'une sauvegarde coupe déjà le corps de toute note, `readBaseNotes`). Aucun des deux éditeurs n'écrit un corps plus long |
| Épingler dans les notifications (Android) | comme une note : son titre et son corps |
| Importeurs d'autres apps (Keep, Evernote, Quillpad, texte, XML) | ne créent que des notes et des listes |
| Synchro | comme une note, avec ses pages et leurs fichiers (06 : « Synchronisation des documents ») |
| Sauvegardes, restauration | comme une note, avec ses pages et leurs fichiers (07 : « Sauvegardes des documents ») |
| Écrans (onglet, cartes, éditeur, nouvelle note, raccourcis Ctrl+1/2/3 du PC, icône de l'onglet de l'éditeur du PC, aperçu des dialogues) | Android : onglet, carte et « Nouveau document » faits en 08, éditeur de document en 09. PC : entrée, colonne, carte, import, Ctrl+3 faits en 17 ; visionneuse dans l'onglet de l'éditeur, icône de l'onglet (feuille, crayon en mode édition) en 18 ; l'aperçu des dialogues (choix d'une note à lier) montre le corps, comme pour une note |

**Points qui ouvrent une note.** Android (09) : tous passent par `Type.editor` (`AndroidExtensions.kt` : `EditDocumentActivity`
pour un document) : `openNote` et `getOpenNoteIntent` / `getOpenNotePendingIntent` (notifications de rappel et d'épinglage,
écran verrouillé d'un widget), `NotesFragment` (clic sur une carte, résultats de recherche), `MainActivity.startNewDocument`,
`NoteActionHandler.convertTo` (jamais pour un document) et « Dupliquer » (`openNote`), les liens `note://<id>/DOCUMENT`
(`getNoteTypeFromUrl` puis `openNote`), `WidgetProvider.setOpenNoteIntent` (jamais pour un document : la branche des notes
reste), `SyncDebugReceiver` (`open`). PC (18) : tous passent par `MainModel.openNote` (clic sur une carte, recherche, notification de
rappel via `App.kt`, commande `--control`, liens entre notes `note://<id>/DOCUMENT`), qui ouvre un onglet ; l'onglet d'un document
a sa visionneuse (`EditorTab.viewer`, faite par `EditorTabs` pour une note de type `DOCUMENT`), que `EditorPane` montre à la
place de `NoteEditor`.

## Crédits et licences (sous-étapes 20 et 20b)

> D20. Crédits dans `README.md` (« Credits and license » : FairScan, Tesseract), `CONTRIBUTORS.md` (« Documents and scan » :
> code repris, commit de départ ; « Components » : tableau écrit depuis `Credits`), la page Documents du site
> (`documentation/docs/features/documents.mdx`, « Credits ») et l'écran « Crédits et licences » des deux apps (20b).

- **Une seule source** : `shared/src/commonMain/kotlin/com/klaver/notes/shared/credits/Credits.kt` (`Credits.components` :
  nom, auteur, adresse, licences `CreditLicense`, apps `CreditApp`, modules Maven couverts, avis), `Credits.SOURCE_URL`
  (adresse des sources publiques, `https://github.com/klaver-apps/notes` : ligne « Code source » des deux écrans, qui
  disparaît si elle est vide ; GPL v3 §6). Les textes sont des fichiers : `shared/credits/licenses/<id>.txt` (une licence, texte de référence) et
  `shared/credits/notices/<composant>.txt` (le NOTICE d'un composant sous Apache 2.0, ou son fichier de licence avec ses lignes
  de copyright pour une licence BSD, MIT, OFL…). Le texte de la GPL v3 de Notes est `LICENSE.md`, copié par les builds. Les
  builds les mettent sous `credits/` : assets d'Android (tâche `creditTexts`, `android/build.gradle.kts`), ressources du PC
  (tâche `creditTexts`, `desktop/build.gradle.kts`).
- **Android** : ligne `CreditsHolder` à la fin des réglages (`fragment_settings.xml`, sans en-tête) → `startCreditsActivity()`
  de Commons → `CreditsActivity` (Compose, design commun), remplie par `NotesApplication` (`CreditsProvider`, `notesCredits` dans
  `presentation/…/settings/NotesCredits.kt`). L'écran est dans Commons (`credits/CreditsInfo.kt`,
  `compose/screens/CreditsScreen.kt`, `activities/CreditsActivity.kt`) : une app Klaver qui ne l'implémente pas n'a rien de
  plus. Les textes ne se lisent qu'à l'ouverture d'une page ; les adresses des composants sont du texte, pas des liens.
- **PC** : section `CreditsSettingsSection` (emplacement `SettingsSlot.CREDITS`, à la fin), pages `credits`, `credits/license`
  et `credits/<composant>` ; la ligne « Code source » ouvre l'adresse par `LocalLinkOpener`. Chaînes : celles de Commons
  (`credits_*`) et de Notes (`credits_copyright` : « Copyright © 2026 Klaver », puis NotallyX et Notally à la ligne ;
  `credits_origin`), aucune propre au PC.
- **Ajouter un composant** (toute nouvelle dépendance, d'Android, du PC ou de Commons) : une entrée de `Credits.components`,
  avec ses `modules` (préfixes `group:artifact`), sa licence (une nouvelle licence : valeur de `CreditLicense` et son texte
  dans `shared/credits/licenses/`), et `hasNotice = true` avec son fichier dans `shared/credits/notices/` s'il a un NOTICE ou
  des lignes de copyright à reproduire (prendre le fichier du projet : `unzip -p <jar> META-INF/NOTICE`, ou `curl` de son
  dépôt ; ne pas le recopier à la main). Puis réécrire le tableau de `CONTRIBUTORS.md` :
  `NOTES_RECORD_FIXTURES=1 ./gradlew :shared:jvmTest --tests '*CreditsTest*'`.
- **Tests** : `CreditsTest` (`:shared`, accord avec `CONTRIBUTORS.md`, fichiers présents et tous nommés) ;
  `CreditsModulesTest` (Android et PC : chaque module Maven de l'APK, `debugRuntimeClasspath`, et de l'app PC,
  `runtimeClasspath`, est couvert par un composant de son app, et aucun préfixe n'est en trop ; la liste vient du build,
  `-Dnotes.runtimeModules`) ; `CreditsScreenTest` (Android : contenu, textes des assets, ligne des réglages, activité, images
  `android/src/screenshots/CreditsScreenTest/` ; PC : ligne, page, textes des ressources, ligne des sources, images
  `desktop/src/screenshots/Credits_*`).

```bash
./gradlew :shared:jvmTest --tests '*CreditsTest*'
./gradlew :android:testDebugUnitTest --tests '*Credits*' && ./gradlew :android:verifyRoborazziDebug --tests '*CreditsScreenTest*'
./gradlew :desktop:test --tests '*Credits*' && ./gradlew :desktop:verifyRoborazziJvm --tests '*CreditsScreenTest*'
```

- **En-têtes** : chaque fichier repris de FairScan commence par son en-tête (« Copyright 2025-2026 The FairScan authors », GPL
  v3), que `ktfmt` laisse. Un fichier de Notes ne prend jamais cet en-tête s'il n'est pas repris (un fichier qui n'appelle que
  l'API de `org.fairscan.imageprocessing` est de Notes). Fichiers repris (47 au 2026-11-22) : `scan-core/src/main/…/org/fairscan/`
  et ses tests, `scan-core/src/crop/` et `cropTest/` (sauf `PageFrame`, `PageReworks`, `PageSettingsConversions`,
  `PageFrameTest`, de Notes), `PageCapture`, `PageRework`, `pdf/` de `scan-core` et `PdfPageSizeTest`, `DocumentPdfWriter`, et
  sur Android `ocr/` (`OcrLanguageCatalog`, `OcrLanguageDownloader`, `OcrLanguages`, `TesseractTextRecognizer`),
  `ImageSegmentation`, `crop/` (sauf `PageCrop`, de Notes) et `scan/` de `presentation/view/note/document/`,
  `MagnifyingGlassTest`.
- **Fichiers non Kotlin repris** : `TesseractGlyphLessFont.ttf` (Tesseract, Apache-2.0, identique à celui de FairScan) et les
  deux photos de référence réduites (`scan-core/src/fixtures/scan/fairscan-img0{1,2}.jpg`), cités dans `CONTRIBUTORS.md`.
- **Une dépendance de plus** : voir « Ajouter un composant » ci-dessus.

Vérifier les en-têtes (dépôt de FairScan v2.4.0 dans `../not-our-apps/FairScan`) :

```bash
# 1. Les fichiers qui ont l'en-tête (47 au 2026-11-22), et ceux où il n'est pas en tête du fichier (aucun)
git ls-files '*.kt' | xargs grep -l 'The FairScan authors' | while read f; do head -3 "$f" | grep -q 'FairScan authors' || echo "pas en tête : $f"; done
# 2. Un fichier qui porte le nom d'un fichier de FairScan sans en avoir l'en-tête. Au 2026-11-22 : Color.kt, Type.kt,
#    MainActivity.kt, SettingsViewModel.kt, SettingsScreen.kt (PC), OcrLanguagesScreen.kt : du code de Notes au même nom
#    (OcrLanguagesScreen : écran M7 A écrit en 16, 7 lignes en commun avec celui de FairScan)
find ../not-our-apps/FairScan -name '*.kt' -not -path '*/build/*' -printf '%f\n' | sort -u > /tmp/fairscan-names.txt
git ls-files '*.kt' | while read f; do grep -qx "$(basename "$f")" /tmp/fairscan-names.txt && ! head -3 "$f" | grep -q 'FairScan authors' && echo "$f"; done
```

Une troisième vérification a été faite en 20 : les lignes de plus de 30 caractères communes avec le code de FairScan, pour chaque
fichier sans en-tête ; aucun n'en a plus de 8, toutes des lignes ordinaires de Compose (modificateurs, imports exclus).
