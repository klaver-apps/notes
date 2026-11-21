# 03 Module de traitement d'images

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 02 (tourne pendant 01, D37).
> Statut : tableau de la spec.

## Objectif

Le code `imageprocessing` de FairScan (v2.4.0, commit `1f0fce5`) est copié dans un module commun aux deux apps, avec ses tests verts.
OpenCV est branché sur Android et sur le PC. Sur le PC, la bibliothèque native se charge hors de `/tmp`, que l'app soit lancée par
Gradle ou installée par le `.deb`.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Shared Code, Synchronisation & Linux App » : où va le code commun).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D10, D19, D20, D26, D37, « Contexte technique », « Règles du
   chantier » (PC : OpenCV hors de `/tmp`), « Risques » (rendu Android / PC).
3. Ce fichier, puis les « Notes du sous-agent » de [02](02-build-android.md) et `docs/agent/documents-scan.md`.
4. FairScan : `imageprocessing/` en entier (`build.gradle.kts`, `src/main`, `src/test`), et dans `app/build.gradle.kts` la façon dont
   l'app Android exclut `org.openpnp:opencv` et prend OpenCV Android.
5. `docs/agent/desktop-bureau-paquet.md` (paquet `.deb`, `libsqlitejdbc.so` hors du jar) et la façon dont l'app PC charge SQLite natif
   quand elle est lancée par Gradle (`desktop/build.gradle.kts`).
6. `settings.gradle.kts`, `shared/build.gradle.kts`, `desktop/build.gradle.kts`, `android/build.gradle.kts`.

## Contexte utile

- **Même worktree que 02** (`../Notes-fondations`, branche `feat/documents-fondations`). Ne pas modifier le tableau de la spec : remplir
  ce fichier, l'orchestrateur fusionne la branche dans `main` et met les lignes 02 et 03 à jour.
- FairScan `imageprocessing` :
  - module JVM pur, Kotlin, JVM 11 (Notes est en JVM 17) ;
  - OpenCV `org.openpnp:opencv:4.9.0-0` ;
  - environ 2 800 lignes : `DocumentDetection`, `quad/`, `Perspective`, `PostProcessing`, `ColorDetection`, `BitonalPacking`, `Ocr`,
    `Geometry`, `Utils` ;
  - tests avec AssertJ et `kotlin("test")`.
- **Où le mettre** : un nouveau module (par exemple `:scan-core`) ou `:shared/jvmCommonMain` ? La spec laisse le choix « selon le poids
  d'OpenCV pour `:shared` ». Le jar `openpnp` embarque les natifs de tous les systèmes : sur Android, on l'exclut et on prend OpenCV
  Android. Dans les deux cas, les règles de `:shared` valent : pas de code Android, pas de code PC.
- **Versions d'OpenCV** : FairScan prend 4.12.0 sur Android et 4.9.0 sur JVM. Le rendu des filtres et de la perspective doit être le même
  des deux côtés (19). Aligner les versions si un artefact le permet ; sinon, le noter pour 19.
- **PC** : `nu.pattern.OpenCV.loadLocally()` d'`openpnp` extrait la bibliothèque native dans le dossier temporaire, ce qui est interdit
  pour l'app (règles du chantier). La charger comme SQLite natif :
  - depuis le dossier du paquet dans le `.deb` ;
  - depuis un dossier du build pour `:desktop:run` et les tests.

  `:desktop:packageDebian` construit le `.deb` : vérifier son contenu (`dpkg-deb -c`), ne jamais l'installer (c'est à l'utilisateur).
- **Android** : les natifs d'OpenCV ne se chargent pas sous Robolectric (`arm64` seulement, D26). Le chargement se vérifie par un petit
  test instrumenté sur le Pixel 7 (`docs/agent/android-tests-instrumentes.md`, toujours avec la série).
- En-têtes de copyright de FairScan gardés (`LICENSE_HEADER` de FairScan) : vérifier que `ktfmt` ne les retire pas. Le nom du package
  (`org.fairscan.imageprocessing` gardé ou renommé) est au choix du sous-agent, à noter.

## Tâches

1. Créer le module commun, ou la partie de `:shared`, avec le code et les tests d'`imageprocessing`, en-têtes gardés.
2. Brancher OpenCV :
   - Android : `:android` dépend du module, sans `openpnp`, avec OpenCV Android ;
   - PC : `:desktop` dépend du module, avec OpenCV JVM ;
   - versions alignées si possible.
3. Sur le PC, charger OpenCV natif hors de `/tmp` (lancement par Gradle, tests, paquet) et l'ajouter au `.deb`.
4. Un test du PC qui charge OpenCV et vérifie que la bibliothèque ne vient pas du dossier temporaire (`java.io.tmpdir`, `/tmp`). Un test
   instrumenté Android qui charge OpenCV sur le Pixel 7.
5. Mesurer la taille de l'APK debug avec OpenCV et la noter à côté de celles de 02.
6. Mettre à jour `AGENTS.md` (modules Gradle, carte du dépôt) et `docs/agent/documents-scan.md` (module, versions d'OpenCV, chargement
   natif). Si le paquet change, mettre aussi à jour `docs/agent/desktop-bureau-paquet.md`.

## Hors périmètre

L'usage du traitement d'images dans les écrans (10, 11, 19) ; les dépendances autres qu'OpenCV (02).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr`, dans le worktree :

- Les tests repris de FairScan sont verts (`./gradlew :<module>:test`, ou `:shared:allTests` si le code est dans `:shared`).
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test :desktop:check` : vert.
- Le test de chargement d'OpenCV sur le PC passe, et la bibliothèque n'est pas sous le dossier temporaire.
- Le test instrumenté passe sur le Pixel 7 : `adb devices -l`, puis
  `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=…`.
- `./gradlew :desktop:packageDebian` construit un `.deb` qui contient la bibliothèque native d'OpenCV (`dpkg-deb -c`).
- Chaque fichier repris garde l'en-tête de FairScan.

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
  tests touchés (`CLAUDE.md`, « Après une modification »). Dire que la branche `feat/documents-fondations` est prête à fusionner.
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Statut proposé** : `done` — commentaire : « `:scan-core` (FairScan imageprocessing, tests verts), OpenCV Android 4.12 / JVM 4.9,
  PC hors de `/tmp`, dans le `.deb` ». Commit sur `feat/documents-fondations` (non poussé). Commons inchangé.
- **Module** : nouveau module `:scan-core` (`scan-core/`, `org.jetbrains.kotlin.jvm`, JVM 17), plutôt que `:shared/jvmCommonMain`
  (le jar d'openpnp fait 110 Mo, la cible Android de `:shared` aurait dû l'exclure). Les 11 fichiers et 7 fichiers de test de FairScan
  copiés tels quels (dossiers `java/` renommés `kotlin/`), package `org.fairscan.imageprocessing` gardé, en-têtes gardés (vérifiés
  après `ktfmtFormat`, qui a reformaté le code). Seul changement : `BlackAndWhiteTest` appelle `OpenCvTestLibrary.load()` (nouveau,
  `scan-core/src/test/kotlin/com/klaver/notes/scancore/`) au lieu de `nu.pattern.OpenCV.loadLocally()` (extraction dans `/tmp`) ;
  la bibliothèque native vient de `scan-core/build/opencv-native/` (`:scan-core:extractOpenCvNative`). `:scan-core:test` : 33
  tests, 32 verts, 1 ignoré par FairScan (`@Ignore("known bug: Retinex…")`).
- **Versions** : pas d'alignement possible. `org.openpnp:opencv` s'arrête à 4.9.0-0 (seul artefact JVM avec la native Linux).
  `org.opencv:opencv` 4.9.0 existe pour Android, mais ses `.so` sont alignées sur 4 Kio (`readelf` : `0x1000`), 4.12.0 sur 16 Kio
  (`0x4000`) : gardé 4.12.0 comme FairScan. À comparer en 19 (rendu des filtres et de la perspective).
- **Android** : `implementation(project(":scan-core")) { exclude openpnp }` + `libs.opencv.android` ; règle R8 de FairScan.
  `OpenCvLoadTest` (instrumenté) vert sur le Pixel 7 (`adb devices -l` : Pixel 7 seul) : `OpenCVLoader.initLocal()`, version 4.12,
  une opération de `:scan-core`. Une première version vérifiait `/proc/self/maps` : la bibliothèque n'y apparaît pas par son nom,
  car elle est lue directement dans l'APK (rangée sans compression) ; vérification retirée.
- **APK debug** : 131,5 Mo → 157,1 Mo ; natifs 15,4 → 40,1 Mo (`libopencv_java4.so` 23,5 Mo, `libc++_shared.so` 1,3 Mo). Release :
  36,2 Mo → 61,1 Mo (`:android:packageRelease`, non signé).
- **PC** : `desktop/…/desktop/scan/OpenCvNative.kt` (`System.load` depuis `-Dnotes.opencv.library`, refuse un fichier absent ou du
  dossier temporaire, chargement au premier usage). `:desktop:extractOpenCvNative` → `desktop/build/native/libopencv_java490.so`,
  passé à `run` (déclarée par Compose après le script : `withType<JavaExec>().matching`), `launcher`, `captureWindow`, `test`.
  Paquet : jar d'openpnp sans natifs (370 Ko) + `lib/app/native/libopencv_java490.so`, option du lanceur
  `-Dnotes.opencv.library=$APPDIR/native/…`. `dpkg-deb -c` : la bibliothèque est dans le `.deb` (83,8 Mo). Vérifié aussi avec la
  JVM jlink du paquet et le jar allégé : un petit programme charge la native de `native/` et calcule sur une `Mat` (`4.9.0 sum=700.0`).
  `.deb` jamais installé. `OpenCvNativeTest` (3 tests) vert : chemin hors de `java.io.tmpdir` et `/tmp`, `/proc/self/maps` ne montre
  que ce fichier, `:scan-core` tourne dessus. L'app PC n'a pas été lancée (rien ne charge OpenCV au démarrage).
- **Vérification finale** (`export JAVA_HOME=~/android-studio/jbr`, worktree) : `./gradlew assembleDebug testDebugUnitTest
  ktfmtCheck :scan-core:test :shared:allTests :desktop:test :desktop:check :android:packageRelease --continue` : tout vert sauf
  `testDebugUnitTest`, dont la JVM est tombée (SIGSEGV du compilateur C2 du JBR 21.0.6 sur une méthode de `SQLiteDatabase` de
  Robolectric, `Node::uncast` : défaut de la JVM, sans lien avec OpenCV). Relancé (`testDebugUnitTest ktfmtCheck`) : vert. Totaux :
  Android 914, `:desktop` 951, `:shared` 262 (JVM) + Android, `:scan-core` 33, aucun échec. `verifyRoborazziDebug` non relancé (aucun
  écran touché). Instrumenté `OpenCvLoadTest` vert sur le Pixel 7, app réinstallée ensuite (`installDebug`).
- **Autres** : `.scripts/pre-commit` formate aussi `scan-core/` ; `scan-core/.gitignore`. Docs : `AGENTS.md` (modules, partie
  « Image processing », carte, commandes), `CLAUDE.md` (quatre modules, commandes), `docs/agent/documents-scan.md` (section 03),
  `docs/agent/desktop-bureau-paquet.md` (contenu du paquet).
- **Pour la suite** : Android appelle `OpenCVLoader.initLocal()` avant OpenCV ; le PC `OpenCvNative.load()`. Tout test de
  `:scan-core` qui touche OpenCV appelle `OpenCvTestLibrary.load()`. Rien sous Robolectric ne peut charger OpenCV.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

- **Module `:scan-core`** à part (et non dans `:shared`), **package `org.fairscan.imageprocessing` gardé** (l'origine reste
  visible, les crédits et une comparaison avec FairScan sont simples). Renommer : déplacer `scan-core/src/*/kotlin/org/fairscan`.
- **OpenCV non aligné** : 4.12.0 sur Android (pages de 16 Kio), 4.9.0 sur le PC (seul artefact JVM). `gradle/libs.versions.toml`
  (`opencvAndroid`, `opencvJava`).
- **Bibliothèque native du PC non allégée** (65 Mo, avec ses infos de débogage) : `strip` ne gagnait que 7 Mo (`--strip-unneeded`).
- **OpenCV chargé au premier usage** sur le PC, pas au démarrage de l'app.
