# 02 Build Android

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : — (tourne pendant 01, D37). Statut :
> tableau de la spec.

## Objectif

Les fondations du build Android, sans rien de visible pour l'utilisateur :

- `:android` compile avec Compose et le thème Compose commun de Commons, avec un écran de démonstration testé par Roborazzi ;
- les dépendances de FairScan sont au catalogue, accordées avec celles de Notes et de Commons ;
- le modèle TFLite et les langues `fra` et `eng` sont embarqués, téléchargés au build, gardés en cache et contrôlés par SHA-256 ;
- l'APK ne contient que `arm64-v8a`.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D18, D19, D26, D30, D32, D34, D37, « Contexte technique », « Règles
   du chantier », notes de l'orchestration (worktree).
3. Ce fichier.
4. `settings.gradle.kts`, `android/build.gradle.kts`, `gradle/libs.versions.toml`, `../commons/gradle/libs.versions.toml`,
   `../commons/commons/build.gradle.kts`.
5. Thème Compose de Commons : `../commons/commons/src/main/kotlin/com/klaver/commons/compose/theme/` (`AppTheme.kt`, `Theme.kt`,
   `ardoise/`) et `compose/components/ardoise/` ; les samples de Commons (`../commons/samples/`).
6. FairScan : `~/projects/android-apps/not-our-apps/FairScan/app/build.gradle.kts` (dont `DownloadTFLiteModelTask`) et
   `gradle/libs.versions.toml`.
7. `docs/agent/android-tests-instrumentes.md` ; `archive/app-linux-synchro/08-design-compose.md` (design commun en Compose sur le PC, pour
   rester cohérent).

## Contexte utile

- **Worktree (D37)** : cette sous-étape tourne pendant le design (01). Créer le worktree à côté du dépôt, depuis `main` :
  `git worktree add ../Notes-fondations -b feat/documents-fondations`. `settings.gradle.kts` inclut `../commons` par un chemin relatif :
  un worktree placé ailleurs ne trouverait pas Commons. Travailler et compiler là ; 03 continue dans le même worktree. **Ne pas modifier
  le tableau de la spec** : remplir les sections de ce fichier, l'orchestrateur met la ligne à jour sur `main` après la fusion. Ne pas
  toucher à `archive/document-scanning/design/`. Commons (`../commons`) est commun aux deux arbres, mais 01 ne compile pas : pas de conflit.
- **Versions** (au 2026-11-21) :
  - Notes : AGP 9.4.1 ; compileSdk, targetSdk et minSdk 36 viennent de `commonsLibs` (`app-build-*`).
  - Commons : Compose 1.7.6, Material 3 1.4.0, lifecycle 2.10.0, `activity-compose` 1.12.4. Le catalogue de Notes note déjà que
    navigation 2.10 exige lifecycle 2.11, dont les artefacts Compose exigent compileSdk 37.
  - FairScan : AGP 9.5.1, compileSdk et targetSdk 37, lifecycle 2.11, Compose BOM 2026.09, CameraX 1.6.2, LiteRT 1.4.1, OpenCV
    Android 4.12.0, `pdfbox-android` 2.0.27.0, `tesseract4android-openmp` 4.9.0, `reorderable` 3.1.0, `zoomable` 2.16.0.
- **D32** : SDK 37 dans Commons **seulement si les dépendances l'exigent**. Chercher d'abord des versions qui marchent en compileSdk 36.
  Si 37 est nécessaire :
  - commit à part sur `klaver` ;
  - relire les changements de comportement de l'API 37 pour Notes (permissions, réseau local : la synchro en dépend, arrière-plan) ;
  - vérifier que les autres apps de `~/projects/android-apps` qui incluent `../commons` compilent toujours (les trouver dans leurs
    `settings.gradle.kts`) ;
  - le noter dans `docs/agent/documents-scan.md`.
- **Pas de** DataStore (préférences par `NotesPreferences`) ni d'`aboutlibraries` ici (les crédits sont pour 20). OpenCV n'est pas pour
  cette sous-étape : 03 ajoute OpenCV des deux côtés et accorde ses versions.
- **D30** : le modèle `fairscan-segmentation-model.tflite` vient de la release `v1.2.0` de `pynicolas/fairscan-segmentation-model`.
  La tâche de FairScan n'a ni empreinte ni cache durable. Ici :
  - téléchargement au build, en HTTPS ;
  - cache gardé, pour que le réseau ne serve qu'au premier build (le choix du dossier revient au sous-agent) ;
  - SHA-256 vérifié : le build échoue si l'empreinte diffère ;
  - aucun binaire dans le dépôt.

  Même chose pour `fra.traineddata` et `eng.traineddata` de `tessdata_fast` (licence Apache 2.0), à un commit épinglé. Ces fichiers vont
  dans les assets de `:android`. Vérifier la licence du modèle et la noter.
- **D26** : `abiFilters` à `arm64-v8a` seulement. Robolectric et les tests JVM ne changent pas. L'émulateur x86_64 n'est plus pris en
  charge : l'écrire dans `docs/agent/android-tests-instrumentes.md`.
- **D34** : un composant Compose ou une ressource qui manque à Commons s'ajoute dans Commons (commit à part sur `klaver`, samples à
  jour), jamais une copie dans Notes.
- Roborazzi est déjà configuré pour les Views de `:android` (`recordRoborazziDebug`, `verifyRoborazziDebug`).

## Tâches

1. Créer le worktree (voir plus haut).
2. Mesurer la taille de l'APK debug actuel (`assembleDebug` sur `main`), avant tout changement.
3. Accorder les versions (Compose, lifecycle, activity, AGP si nécessaire) et trancher D32 (SDK 37 ou non), en suivant les conditions
   ci-dessus.
4. Activer Compose dans `:android` : plugin `org.jetbrains.kotlin.plugin.compose`, à la version de Kotlin de `commonsLibs`, et
   `buildFeatures`. Brancher le thème Compose commun de Commons. Faire un écran de démonstration vide, que l'utilisateur ne peut pas
   atteindre (test seulement, ou build debug seulement). Le tester par Roborazzi en clair et en sombre.
5. Ajouter au catalogue les dépendances de FairScan qui serviront : CameraX, LiteRT, `pdfbox-android`, `tesseract4android`,
   `reorderable`, `zoomable`. Aux versions accordées, avec un commentaire sur ce qui les borne.
6. Faire les tâches de téléchargement au build : modèle TFLite, `fra` et `eng`, avec cache et SHA-256.
7. Passer à `arm64-v8a` seulement. Mesurer de nouveau la taille de l'APK et noter les deux tailles.
8. Créer `docs/agent/documents-scan.md`, en français comme les autres pages. Elle donne l'état du chantier et ce que la suite doit savoir :
   versions, téléchargements au build, tailles, SDK. L'ajouter à la table « Où lire quoi » de `CLAUDE.md`. Écrire aussi la note D26 dans
   `docs/agent/android-tests-instrumentes.md`.
9. Installer l'app debug sur le Pixel 7 (`adb devices -l`, puis `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) et vérifier
   qu'elle démarre, par `logcat` filtré sur l'app. Pas de capture d'écran.

## Hors périmètre

OpenCV et le module de traitement d'images (03) ; tout écran réel (après le design) ; le modèle des documents (04).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr`, dans le worktree :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test` : vert.
- Un second build hors ligne (`--offline`, après le premier) réussit : le cache sert. Une empreinte fausse fait échouer le build :
  essayé une fois, et noté.
- `unzip -l` de l'APK debug ne montre que `lib/arm64-v8a/` ; il contient le modèle TFLite, `fra.traineddata` et `eng.traineddata`.
- Les images Roborazzi de l'écran de démonstration existent, en clair et en sombre.
- Si Commons a changé : les autres apps qui en dépendent compilent (commandes et résultats notés).
- L'app démarre sur le Pixel 7 (`logcat` sans crash).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour les sections ci-dessous et `docs/agent/documents-scan.md`. **Pas le tableau de la spec** : l'orchestrateur le fait après
  la fusion du worktree. Écrire le statut proposé (`done`, avec un commentaire bref) dans « Notes du sous-agent ».
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers, dans le worktree, sur la branche `feat/documents-fondations` : message
  en français au format du dépôt (`feat: …`, `fix: …`, `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par
  l'environnement. Un changement de Commons se committe à part dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Statut proposé** : `done` — commentaire : « Compose + design commun, deps FairScan en SDK 36, assets au build avec SHA-256,
  arm64 ». Commit `feat: fondations du build Android des documents (Compose, dépendances de FairScan, modèle et langues OCR)`
  sur `feat/documents-fondations` (non poussé). Commons n'a pas changé (pas de SDK 37, pas de composant manquant).
- **Worktree** : `../Notes-fondations` existait déjà (branche `feat/documents-fondations`). Le build y échouait d'emblée :
  `installLocalGitHooks` copie dans `.git/hooks`, or `.git` est un fichier dans un worktree. `preBuild` ne dépend plus de cette tâche
  que si `.git` est un dossier (`android/build.gradle.kts`). La mesure de départ a été faite avec `-x installLocalGitHooks`.
- **Versions et D32** : pas de SDK 37. `./gradlew :android:checkDebugAarMetadata` a désigné ce qui exige compileSdk 37 : `zoomable`
  2.13 et plus (et Compose 1.12 qu'il tire). Pris `zoomable` **2.12.0** (minCompileSdk 36, Compose Multiplatform 1.11 → Compose
  androidx 1.11.1). CameraX 1.6.2 exige 36 : gardé. Compose, Material 3 1.4.0, lifecycle 2.10.0, `activity-compose` 1.12.4 restent
  ceux de Commons ; Compose résolu passe de 1.9.2 à 1.11.1 dans toute l'app (tiré par `zoomable`). Autres montées transitives :
  `androidx.window` 1.0.0 → 1.5.0, `androidx.transition` 1.5.0 → 1.6.0, `annotation` 1.9.1 → 1.10.0, `tracing` 1.2 → 1.3. Tableau
  complet dans `docs/agent/documents-scan.md`.
- **Compose** : plugin `commonsLibs.plugins.compose.compiler`, `buildFeatures.compose`, `commonsLibs.bundles.compose` et
  `bundles.lifecycle`, `compose.preview` en debug. Écran de démonstration `android/src/debug/java/com/klaver/notes/debug/ComposeDemoScreen.kt`
  (debug seulement, atteint par aucun écran : `AppTheme`, `TopAppBar` avec `ardoiseTopAppBarColors`, deux `ArdoiseButton`, chaînes
  existantes de Notes). Test `android/src/testDebug/kotlin/com/klaver/notes/debug/ComposeDemoScreenTest.kt` (`roborazzi-compose`,
  ajouté au catalogue), images `android/src/screenshots/ComposeDemoScreenTest/00_light.png` et `01_dark.png` (vérifiées à l'œil :
  Figtree, couleurs communes claires et sombres).
- **Piège trouvé** : la première version du test (sans `ShadowContextImplMedia`) faisait échouer 4 tests existants dans la suite
  complète (`ScreenshotTests.settings`, `redesignHomeLight`, `redesignHomeDark`, `EditListUnindentSubtaskTest` « swiped left out of
  sight ») alors qu'ils passaient seuls : la classe `com.klaver.notes.debug…` tourne avant `preference` et `presentation` dans la
  même JVM, et l'application qu'elle démarre gardait des préférences sans dossier de sauvegarde par défaut. Vérifié : suite complète
  de `main` verte (`verifyRoborazziDebug`, 16 min 55 s) ; sous-ensemble démo + `NotesPreferencesBackupsTest` + `ScreenshotTests` : 3
  échecs avec l'ancien test, vert sans lui et vert avec la configuration des tests d'écrans (`ShadowContextImplMedia`,
  `FakeAndroidKeyStore`, `SQLiteMode.NATIVE`). Noté dans `docs/agent/documents-scan.md`.
- **Dépendances de FairScan** au catalogue (`gradle/libs.versions.toml`, bloc « Documents et scan ») et dans `:android` : CameraX
  1.6.2 (bundle `camerax`), LiteRT 1.4.1 (bundle `litert` : `litert`, `-support`, `-metadata`), `pdfbox-android` 2.0.27.0 sans
  Bouncy Castle, `tesseract4android-openmp` 4.9.0, `reorderable` 3.1.0, `zoomable` 2.12.0. Pas de DataStore, d'`aboutlibraries` ni
  d'OpenCV. `gradle.properties` : `android.uniquePackageNames=false` (LiteRT 1.4.1 a deux artefacts au même namespace ; la fusion
  des manifestes échouait). `android/proguard-rules.pro` : règles de FairScan pour pdfbox et LiteRT ; `:android:packageRelease`
  passe (R8).
- **Téléchargements au build (D30)** : tâche `:android:downloadScanAssets` (`DownloadVerifiedFilesTask` dans `android/build.gradle.kts`),
  branchée sur les assets de chaque variante. Cache `~/.gradle/notes-build-downloads/<sha256>/<fichier>`. Modèle : release `v1.2.0`,
  SHA-256 `96e14d7e…` (identique à l'empreinte publiée par GitHub pour l'asset). `fra` et `eng` : `tessdata_fast` au commit
  `87416418657359cb625c412a48b6e1d6d41c29bd` (tête de `main`, 2024-08-01), empreintes calculées et blobs git vérifiés contre l'API
  GitHub. **Licences** : modèle GPL-3.0 (dépôt `pynicolas/fairscan-segmentation-model`, README et `LICENSE`, données d'entraînement
  dans `fairscan-segmentation-dataset`) ; `tessdata_fast` Apache-2.0. À citer en 20.
  - Build hors ligne : `android/build/generated/scanAssets` effacé, puis `./gradlew assembleDebug --offline` : `BUILD SUCCESSFUL`,
    la tâche a repris les trois fichiers du cache.
  - Empreinte fausse (dernier caractère de celle de `fra` changé, le temps d'un essai) : `BUILD FAILED`, « SHA-256 of
    fra.traineddata downloaded from … is ced0…45ca, expected ced0…45cb ». Depuis, un échec efface aussi le dossier vide du cache.
- **APK** : `unzip -l` ne montre que `lib/arm64-v8a/` (10 bibliothèques, 15,4 Mo), plus `assets/fairscan-segmentation-model.tflite`
  (stocké sans compression), `assets/tessdata/fra.traineddata` et `eng.traineddata`. Tailles : debug 104,2 Mo (main, 4 ABI) →
  131,5 Mo (après) ; contrôle avec les dépendances sur 4 ABI : 178,0 Mo ; release non signé (`:android:packageRelease`) 21,5 Mo →
  36,2 Mo.
- **Pixel 7** : `adb devices -l` ne montrait que le Pixel 7 ; `installDebug` avec `ANDROID_SERIAL=$PIXEL7_SERIAL` ; lancement par
  `monkey` : processus démarré et vivant, tampon `crash` vide, aucune erreur de l'app dans `logcat` filtré sur son pid (seulement un
  message système sur `android.xr`). L'écran du téléphone était éteint (`mWakefulness=Dozing`) : `MainActivity` a été créée mais n'a
  pas pu passer au premier plan ; aucune bibliothèque native nouvelle n'est chargée au démarrage (rien ne s'en sert encore).
- **Vérification finale** (`export JAVA_HOME=~/android-studio/jbr`, dans le worktree) : `./gradlew assembleDebug
  testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test --continue` : `BUILD SUCCESSFUL in 15m 17s` ;
  Android 914 tests, `:desktop` 948, `:shared` 262 (JVM) + 262 (Android), aucun échec.
- **Documentation** : `docs/agent/documents-scan.md` (créée, dans la table de `CLAUDE.md`), note D26 dans
  `docs/agent/android-tests-instrumentes.md`.
- **Pour la suite** : le code de FairScan écrit pour Compose 1.12 / Material 3 récent / `zoomable` 2.16 peut demander de petites
  adaptations. Les API Material 3 expérimentales demandent un `@OptIn` (pas d'opt-in global). Tout nouveau test Robolectric qui
  démarre l'application prend la configuration des tests d'écrans (voir le piège ci-dessus). OpenCV (03) ajoutera ses
  bibliothèques `arm64-v8a` et sa règle ProGuard (`-keep class org.opencv.core.** { *; }` chez FairScan).

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

- **`zoomable` 2.12.0 au lieu de 2.16.0** : seule façon de rester en compileSdk 36 (D32). Changer dans `gradle/libs.versions.toml`
  (`zoomable`) le jour où Commons passe à 37.
- **Compose 1.11.1 dans toute l'app** (au lieu de 1.9.2 résolu jusque-là), tiré par `zoomable` ; tests et images existants
  inchangés.
- **`android.uniquePackageNames=false`** dans `gradle.properties` (désactive pour tout le projet le contrôle des namespaces en
  double), à cause de LiteRT 1.4.1, comme FairScan. À retirer quand LiteRT corrigera.
- **Cache des téléchargements** dans `~/.gradle/notes-build-downloads/` (rangé par SHA-256, partagé par les checkouts, survit à
  `clean`). Changer `cacheDirectory` de `downloadScanAssets`.
- **Commit de `tessdata_fast`** : tête de `main` au 2026-11-21 (`8741641`, 2024-08-01). Rangement des assets : modèle à la racine
  (nom de FairScan), langues dans `tessdata/`.
- **Écran de démonstration** dans `src/debug` et son test dans `src/testDebug` (le test ne compile pas en release) ; à supprimer
  quand les vrais écrans auront leurs images.
- **`installLocalGitHooks`** ignorée dans un worktree.
