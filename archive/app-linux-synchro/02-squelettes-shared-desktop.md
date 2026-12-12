# 02 Squelettes shared et desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Le dépôt compile trois modules : `android/` (existant), `shared/` (Kotlin Multiplatform, cibles Android et JVM) et `desktop/` (app Compose
Desktop qui ouvre une fenêtre vide intitulée Notes). Les outils dont toutes les sous-étapes desktop ont besoin sont en place : tests
d'interface rendus hors écran, capture de la fenêtre de l'app seule, dossier de données isolé, mode sans fenêtre, formatage ktfmt.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : « Décisions prises », « Environnement de test », « Règles communes » (surtout les règles 2, 3 et 6)
3. Ce fichier
4. `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `../commons/gradle/libs.versions.toml` (catalogue
   `commonsLibs` : versions Kotlin, AGP, KSP), `android/build.gradle.kts`, `.scripts/pre-commit`

## Contexte utile

- Kotlin 2.4.20 et AGP 9.4.1 viennent de `commonsLibs` : choisir une version de Compose Multiplatform compatible. Avec AGP 9, la cible
  Android d'un module KMP passe par le plugin `com.android.kotlin.multiplatform.library` (à vérifier dans la documentation).
- JDK : le JBR d'Android Studio (`~/android-studio/jbr`, JDK 21).
- Bureau : KDE Plasma 6 sous Wayland. Compose Desktop peut tourner via XWayland : vérifier le rendu, la mise à l'échelle (HiDPI) et noter
  le résultat.
- Règle 3 de la spec : aucune capture système de l'écran. La capture de la fenêtre doit venir de l'app elle-même (rendu de son propre
  contenu en PNG) ou des tests Compose (rendu hors écran) ; outils système interdits pour ça (`spectacle`, `grim`, `import`…).
- Le hook `.scripts/pre-commit` lance `ktfmtPrecommit` avec des chemins relatifs au module Android (adapté par la 01).

## Tâches

1. Créer `shared/` (KMP, cibles Android et JVM, un test commun d'exemple) et `desktop/` (Compose Desktop, dépend de `:shared`). Le module
   Android dépend de `:shared`. Les versions passent par les catalogues.
2. **Dossier de données** : chemin par défaut selon XDG (`$XDG_DATA_HOME`), remplaçable par une variable d'environnement et une option de
   ligne de commande (noms au choix, documentés). Les tests utilisent toujours un dossier temporaire.
3. **Mode sans fenêtre** : une option de lancement qui démarre l'app sans fenêtre (la 05 et la 07 y brancheront la synchro, la 16 la barre
   système). Pour l'instant, elle démarre, écrit dans le journal et s'arrête proprement sur signal.
4. **Tests d'interface** : infrastructure de tests Compose Desktop avec image de référence rendue hors écran (Roborazzi pour Compose
   Desktop si compatible, sinon `captureToImage`), thème clair et sombre, un test d'exemple. Une tâche pour enregistrer et une pour
   vérifier, comme `recordRoborazziDebug` / `verifyRoborazziDebug`.
5. **Capture de la fenêtre de l'app** : un mécanisme utilisable par les agents (option de lancement, tâche Gradle ou outil de debug) qui
   produit un PNG du contenu de la fenêtre de l'app réellement lancée, et rien d'autre.
6. **ktfmt** sur `shared/` et `desktop/` (`ktfmtCheck`, `ktfmtFormat`), et le hook pre-commit pour les trois modules.
7. Ajouter dans `CLAUDE.md` une section « Desktop » : compiler, lancer, lancer sans fenêtre, tests, captures, dossier de données isolé.
8. Lancer l'app une fois sous Wayland, vérifier rendu et HiDPI par la capture de l'app, fermer la fenêtre.

## Hors périmètre

Modèles et fusion (04), base de données (06), réseau (05), design commun (08) : la fenêtre reste vide, le thème est celui par défaut.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Android toujours vert : `./gradlew assembleDebug testDebugUnitTest verifyRoborazziDebug`.
- `ktfmtCheck` vert sur les trois modules ; tests de `:shared` (JVM et Android) et de `:desktop` verts ; vérification des images desktop
  verte.
- Lancement de l'app desktop : la fenêtre s'ouvre ; le mécanisme de capture produit un PNG de la fenêtre seule ; le mode sans fenêtre
  démarre et s'arrête proprement.
- `CLAUDE.md` décrit toutes ces commandes.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Statut** : `done`, commit `fb0f00aa` (« feat: modules shared (Kotlin Multiplatform) et desktop (Compose Desktop) »), non poussé.
- **Modules** : `settings.gradle.kts` inclut `:android`, `:shared`, `:desktop`. Versions : Kotlin 2.4.20 et AGP 9.4.1 viennent de
  `commonsLibs` ; `commonsLibs` ne déclare ni `org.jetbrains.kotlin.multiplatform`, ni `org.jetbrains.kotlin.jvm`, ni
  `com.android.kotlin.multiplatform.library` : ils sont déclarés dans le `build.gradle.kts` racine (`apply false`) avec
  `version commonsLibs.versions.kotlin.asProvider().get()` / `commonsLibs.versions.gradlePlugins.agp.get()` (Commons non modifié). Le
  plugin de compilation Compose est `commonsLibs.plugins.compose.compiler`. Ajouts au catalogue `libs` : `composeMultiplatform = "1.12.2"`
  (dernière stable au 2026-11-11), plugin `compose-multiplatform`, bibliothèques `compose-desktop-ui-test-junit4` et
  `roborazzi-compose-desktop` (même version Roborazzi qu'Android, 1.76.0 ; elle tire `ui-test-junit4` 1.10.3, relevé à 1.12.2 sans
  problème).
- **`:shared`** (`shared/build.gradle.kts`) : KMP, cibles `android` (plugin `com.android.kotlin.multiplatform.library`, DSL
  `kotlin { android { … withHostTest {} } }`, namespace `com.klaver.notes.shared`, SDK de `commonsLibs`) et `jvm`, JVM 17. Exemple :
  `Platform` (`expect val currentPlatform`, actuals `androidMain`/`jvmMain`) et `commonTest/PlatformTest`. Tests :
  `:shared:allTests` = `jvmTest` + `testAndroidHostTest`. `:android` dépend de `project(":shared")` (`android/build.gradle.kts`).
- **`:desktop`** (`desktop/build.gradle.kts`, paquet `com.klaver.notes.desktop`) : plugin `org.jetbrains.kotlin.jvm` (pas KMP),
  `compose.desktop.currentOs`, classe principale `MainKt`. Fichiers : `Main.kt` (lancement, fenêtre 960×680 dp intitulée « Notes »),
  `App.kt` (`NotesApp(darkTheme)` : `MaterialTheme` Material 2 clair/sombre + `Surface` vide, tag `app-root`), `LaunchOptions.kt`,
  `DataDirectory.kt`, `AppLog.kt`, `Headless.kt`, `WindowCapture.kt`. Le thème suit `isSystemInDarkTheme()` (sombre détecté sur le
  laptop).
- **Options de lancement** : `--data-dir <dossier>`, `--headless`, `--capture <png>`, `--capture-delay <ms>` (défaut 1500), `--help`
  (formes `--opt valeur` et `--opt=valeur`) ; option invalide → usage et code 2.
- **Dossier de données** : `--data-dir` > `NOTES_DATA_DIR` > `$XDG_DATA_HOME/com.klaver.notes` (absolu seulement) >
  `~/.local/share/com.klaver.notes`. `:desktop:test` fixe `NOTES_DATA_DIR=desktop/build/tmp/test-data` ; `captureWindow` utilise
  `desktop/build/tmp/capture-data`. Journal (java.util.logging) : stderr + `<données>/logs/notes-desktop.log` (un fichier, 5 Mo max).
  Le vrai dossier `~/.local/share/com.klaver.notes` n'a jamais été créé.
- **Mode sans fenêtre** : `java.awt.headless=true` avant tout accès AWT, gestionnaires `sun.misc.Signal` sur TERM et INT, attente
  sur un loquet, arrêt propre avec **code 0** (un SIGTERM reçu avant l'installation des gestionnaires donne l'arrêt JVM par défaut,
  code 143). Testé par `HeadlessModeTest` (sous-processus + SIGTERM) et à la main via le script `:desktop:launcher`.
- **Tâche `:desktop:launcher`** : écrit `desktop/build/launcher/notes-desktop` (JVM de Gradle + classpath d'exécution), pour lancer
  l'app sans Gradle au milieu et lui envoyer des signaux. `:desktop:run --args="…"` marche aussi.
- **Tests d'interface** : Roborazzi pour Compose Desktop compatible ; `NotesAppScreenshotTest` (API
  `androidx.compose.ui.test.v2.runDesktopComposeUiTest`, 480×320, clair et sombre) ; références `desktop/src/screenshots/*.png`,
  différences dans `desktop/build/outputs/screenshots_comparison`. Tâches : `:desktop:recordRoborazziJvm` /
  `:desktop:verifyRoborazziJvm` (nom imposé par le plugin pour un module `kotlin("jvm")`). Vérifié qu'un changement de couleur fait
  échouer `verifyRoborazziJvm`.
- **Capture de la fenêtre** : `--capture <png>` ouvre la vraie fenêtre, attend le délai, appelle `SkiaLayer.screenshot()` (skiko
  0.150.2, trouvé en parcourant les composants AWT de la fenêtre) : c'est la dernière image rendue par l'app elle-même, en pixels
  physiques, sans décoration ni rien d'autre de l'écran ; écrit le PNG, ferme l'app (code 1 si la capture échoue). Tâche
  `:desktop:captureWindow` (`-Pcapture.file`, `-Pcapture.delay`), sortie par défaut `desktop/build/captures/window.png`.
- **Essai sous Wayland (tâche 8)** : la fenêtre s'ouvre par XWayland (`XToolkit`, rendu `OPENGL`), capture 950×650 px (contenu de la
  fenêtre de 952×680 unités AWT, décorations de KWin exclues), fond sombre uniforme comme attendu, fenêtre refermée seule. **HiDPI** :
  l'app voit une échelle 1.0 (DPI 96, `Xft.dpi` 96). L'écran actif est un moniteur externe à l'échelle 1.15 (dalle du laptop, échelle 2,
  désactivée) et KDE a `XwaylandClientsScale=false` : KWin agrandit lui-même les fenêtres X11, donc rendu légèrement flou à 1.15 (et
  flou ×2 sur la dalle du laptop). Un essai avec `JAVA_TOOL_OPTIONS=-Dawt.toolkit.name=WLToolkit` n'a pas changé de boîte à outils (la
  variable n'atteint pas la JVM lancée par Gradle) ; pas creusé. À traiter en 16 (voir « Choix à vérifier »).
- **ktfmt** : plugin ktfmt (kotlinLangStyle) dans `:shared` et `:desktop` ; `ktfmtCheck`/`ktfmtFormat` sans préfixe couvrent les trois
  modules (scripts `.gradle.kts` des modules compris). Chaque module a une tâche `ktfmtPrecommit` (chemins relatifs au module).
  `.scripts/pre-commit` : regroupe les `.kt` indexés par module (`android/`, `shared/`, `desktop/`) et lance
  `./gradlew :<module>:ktfmtPrecommit --include-only=…` pour chacun en une seule commande ; ne prend plus les fichiers supprimés
  (`--diff-filter=ACMR`). Testé avec un fichier mal formaté dans `shared/` et un dans `desktop/` (formatés et ré-indexés).
  `.scripts/pre-commit.bat` (Windows) non modifié.
- **Vérifications** (JBR) : `./gradlew assembleDebug testDebugUnitTest verifyRoborazziDebug ktfmtCheck :shared:allTests
  :desktop:verifyRoborazziJvm --continue` : `assembleDebug` vert, `ktfmtCheck` vert sur les trois modules, `:shared` 1+1 tests verts
  (JVM et Android), `:desktop` 12 tests verts, `verifyRoborazziJvm` vert. Android : 668 tests, **seulement les 5 échecs connus**
  (ScreenshotTests.hiddenNotes, redesignEditorLight, redesignEditorDark, deux de EditListCheckedSubtasksTest) : aucune régression.
  Capture et mode sans fenêtre vérifiés à la main (voir plus haut). Aucun téléphone utilisé.
- **Pour la suite** : avertissement AGP « android.dependency.excludeLibraryComponentsFromConstraints » répété dans les builds
  (sans effet ; laissé). Le JBR n'a pas `jpackage` : `createDistributable`/`packageDeb` de Compose ne marcheront pas avec lui (16 :
  autre JDK, installé par `mise`). `AGENTS.md` ne décrit pas encore `shared/` et `desktop/` (19). La 08 remplacera le
  `MaterialTheme` Material 2 de `App.kt` par le design commun ; les références `desktop/src/screenshots` seront à réenregistrer.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

- Dossier de données par défaut `$XDG_DATA_HOME/com.klaver.notes` (identifiant de l'app, évite un dossier `notes` générique) et
  variable `NOTES_DATA_DIR` : `DataDirectory.kt` (`DATA_DIR_NAME`, `DATA_DIR_ENV`).
- Noms des options : `--data-dir`, `--headless`, `--capture`, `--capture-delay` (`LaunchOptions.kt`).
- Compose Multiplatform 1.12.2 (dernière stable ; 1.13 en bêta) : `gradle/libs.versions.toml`.
- Plugins Kotlin multiplatform/JVM et KMP Android déclarés dans le `build.gradle.kts` racine avec les versions de `commonsLibs`, plutôt
  qu'ajoutés au catalogue de Commons (aucun commit dans `../commons`).
- `:desktop` en `kotlin("jvm")` et non en KMP : les tâches d'images s'appellent `recordRoborazziJvm`/`verifyRoborazziJvm`.
- Thème provisoire Material 2 (`lightColors`/`darkColors`, déjà fourni par `compose.desktop`) en attendant le design commun (08) ; titre
  « Notes » en constante non traduite (`APP_NAME`, nom propre).
- Capture par `SkiaLayer.screenshot()` (rendu de l'app, sans décorations de fenêtre) plutôt qu'un rendu hors écran séparé ; délai par
  défaut 1,5 s.
- HiDPI : rien changé. L'app tourne à l'échelle 1 et KWin l'agrandit (×1.15 sur l'écran externe) : rendu un peu flou. Pistes pour la
  16 : réglage KDE « applications X11 : mise à l'échelle par elles-mêmes » (`XwaylandClientsScale=true`, choix de l'utilisateur) avec
  `sun.java2d.uiScale` déduit de `Xft.dpi`, ou toolkit Wayland natif du JBR (`WLToolkit`) si skiko le supporte.
- Script `:desktop:launcher` ajouté en plus de `:desktop:run`, pour envoyer des signaux à l'app sans Gradle au milieu.
- Hook pre-commit : fichiers supprimés exclus (`--diff-filter=ACMR`) ; `pre-commit.bat` non adapté (Windows non utilisé).
