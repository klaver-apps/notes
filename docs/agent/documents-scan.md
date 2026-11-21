# Documents et scan

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Chantier en cours : un troisième type de note, **Document** (scan au téléphone, import d'images et de PDF, export PDF), qui reprend
le code de [FairScan](https://github.com/pynicolas/FairScan) v2.4.0 (commit `1f0fce5`). Spec, décisions (D1 à D37) et une page par
sous-étape : `feat/document-scanning/document-scanning.md` et `feat/document-scanning/document-scanning/`. Chaque sous-étape met
cette page à jour.

## État

| Sous-étape | Ce qui existe                                                                                                       |
| ---------- | ------------------------------------------------------------------------------------------------------------------- |
| 02 Build   | Compose et thème Ardoise de Commons dans `:android`, dépendances de FairScan au catalogue, modèle TFLite et langues `fra` / `eng` téléchargés au build, APK `arm64-v8a` seulement. Rien de visible pour l'utilisateur. |
| 03 Images  | Module `:scan-core` (traitement d'images de FairScan, JVM pur, ses tests), OpenCV Android 4.12.0 dans `:android`, OpenCV JVM 4.9.0 dans `:desktop`, chargé sur le PC depuis un fichier (jamais `/tmp`) et mis dans le `.deb`. Rien de visible pour l'utilisateur. |

## Build Android (sous-étape 02)

### Compose dans `:android`

- Plugin `org.jetbrains.kotlin.plugin.compose` (`commonsLibs.plugins.compose.compiler`, à la version de Kotlin de Commons) et
  `buildFeatures.compose = true`. Compose ne sert qu'aux écrans des documents et du scan (D18) : le reste de l'app reste en Views.
- Bibliothèques : `commonsLibs.bundles.compose` et `commonsLibs.bundles.lifecycle` (celles de Commons), `compose.preview` en debug.
- Thème : `com.klaver.commons.compose.theme.AppTheme` (Ardoise : couleurs, Figtree, accent, contraste élevé), jetons par
  `ArdoiseTheme` (`colors`, `spacing`, `textStyles`…), composants `com.klaver.commons.compose.components.ardoise` (`ArdoiseButton`,
  `ardoiseTopAppBarColors`, `ArdoiseFab`…). Un composant qui manque s'ajoute dans Commons (D34), jamais une copie dans Notes.
- Les API Material 3 expérimentales (`TopAppBar`…) demandent `@OptIn(ExperimentalMaterial3Api::class)` : pas d'opt-in global
  dans `:android`.
- Écran de démonstration : `android/src/debug/java/com/klaver/notes/debug/ComposeDemoScreen.kt` (builds debug seulement, atteint par
  aucun écran). Test Roborazzi `android/src/testDebug/kotlin/com/klaver/notes/debug/ComposeDemoScreenTest.kt` (`captureRoboImage { }`
  de `roborazzi-compose`), images `android/src/screenshots/ComposeDemoScreenTest/` en clair et en sombre (`+night`). Il pourra
  disparaître quand les vrais écrans auront leurs images.
- **Environnement des tests Robolectric** : tout test qui démarre l'application (un écran Compose aussi) prend la même
  configuration que les tests d'écrans de l'app : `shadows = [ShadowContextImplMedia::class]`, `FakeAndroidKeyStore.setup` en
  `@BeforeClass`, `@SQLiteMode(NATIVE)`. Les classes de test tournent dans une seule JVM, par ordre alphabétique : sans le faux
  dossier média, la première application de la JVM garde des préférences sans dossier de sauvegarde par défaut, et les images
  de `ScreenshotTests` (`settings`, `redesignHome*`) et d'`EditListUnindentSubtaskTest` ne correspondent plus (vu en 02 :
  `com.klaver.notes.debug` passe avant `com.klaver.notes.preference` et `presentation`).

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
- Pas de DataStore ni d'`aboutlibraries` (préférences par `NotesPreferences` ; crédits en 20). OpenCV : voir « Module de traitement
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
  jamais relu). Le modèle (GPL-3.0, comme Notes) et les langues (Apache-2.0) sont à citer dans les crédits (20).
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
4.12 n'existe pour Linux. `:scan-core` compile contre l'API Java 4.9.0 et tourne sur 4.12 côté Android (test instrumenté vert). **À
vérifier en 19** : même rendu des filtres et de la perspective des deux côtés (risque de la spec) ; si ça diffère, comparer une
même image traitée par les deux.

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
  premier usage seulement (65 Mo) : rien ne l'appelle encore (19).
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
./gradlew :android:downloadScanAssets                       # télécharger ou reprendre du cache les fichiers embarqués
./gradlew :android:checkDebugAarMetadata                    # les dépendances tiennent-elles en compileSdk 36 ?
./gradlew testDebugUnitTest --tests '*ComposeDemoScreenTest*'
./gradlew recordRoborazziDebug --tests '*ComposeDemoScreenTest*'   # (verifyRoborazziDebug : vérifier)
unzip -l android/build/outputs/apk/debug/Notes-*.apk | grep -E ' lib/|tflite|traineddata'
./gradlew :scan-core:test                                   # tests repris de FairScan
./gradlew :desktop:test --tests '*OpenCvNativeTest*'        # OpenCV du PC, hors de /tmp
adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.OpenCvLoadTest
./gradlew :desktop:packageDebian && dpkg-deb -c desktop/build/package/notes-desktop_*_amd64.deb | grep native/
```
