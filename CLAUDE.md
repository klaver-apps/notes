# CLAUDE.md

Voir aussi `AGENTS.md` pour les conventions du projet.

## Commandes

Compiler avec le JBR d'Android Studio (le JDK 25 système n'a pas de compilateur Java utilisable par Gradle) :

```bash
export JAVA_HOME=~/android-studio/jbr
```

Il n'y a pas de flavor `foss` : les tâches sont `assembleDebug`, `installDebug`, etc. (pas `assembleFossDebug`).

```bash
# Compiler l'APK debug
./gradlew assembleDebug

# Compiler et installer le debug sur le téléphone connecté (adb)
./gradlew installDebug

# Tests unitaires / Robolectric
./gradlew testDebugUnitTest

# Tests de captures Roborazzi
./gradlew recordRoborazziDebug   # enregistrer les références
./gradlew verifyRoborazziDebug   # vérifier

# Formatage ktfmt
./gradlew ktfmtFormat
./gradlew ktfmtCheck

# Régénérer les schémas Room (après migration)
./gradlew kspDebugKotlin
```

## Desktop

Trois modules Gradle : `:android` (app Android), `:shared` (Kotlin Multiplatform, cibles Android et JVM, code commun) et `:desktop`
(app Linux, Compose Desktop, dépend de `:shared`). Les tâches sans préfixe (`ktfmtCheck`, `ktfmtFormat`…) s'appliquent à tous les
modules. Toujours avec `export JAVA_HOME=~/android-studio/jbr`.

```bash
# Compiler
./gradlew :desktop:classes            # app desktop (et :shared)
./gradlew :shared:assemble             # module commun, cibles JVM et Android

# Lancer avec une fenêtre (toujours un dossier de données isolé pendant les essais, et refermer la fenêtre ensuite)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai"

# Lancer sans Gradle (script avec le classpath, utile au mode sans fenêtre et aux signaux)
./gradlew :desktop:launcher
desktop/build/launcher/notes-desktop --help

# Mode sans fenêtre : démarre, écrit dans le journal, s'arrête proprement (code 0) sur SIGTERM ou SIGINT
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai &
kill -TERM $!

# Tests : :shared (JVM et Android) et :desktop (unitaires, mode sans fenêtre, interface hors écran)
./gradlew :shared:allTests            # = :shared:jvmTest :shared:testAndroidHostTest
./gradlew :desktop:test

# Tests d'interface desktop rendus hors écran (Roborazzi, thèmes clair et sombre) ; références dans desktop/src/screenshots,
# différences dans desktop/build/outputs/screenshots_comparison
./gradlew :desktop:recordRoborazziJvm   # enregistrer les références
./gradlew :desktop:verifyRoborazziJvm   # vérifier

# Capture PNG du contenu de la fenêtre de l'app réellement lancée (rendu de l'app elle-même, jamais une capture d'écran) :
# ouvre la fenêtre, capture, ferme. Sortie : desktop/build/captures/window.png ; dossier de données dans desktop/build/tmp.
./gradlew :desktop:captureWindow
./gradlew :desktop:captureWindow -Pcapture.file=/tmp/capture.png -Pcapture.delay=3000
# Équivalent en option de lancement (code de sortie 1 si la capture échoue)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --capture /tmp/capture.png [--capture-delay 1500]

# Ardoise (design system) : généré depuis ../commons à chaque compilation, dans desktop/build/generated/ardoise
./gradlew :desktop:generateArdoise        # forcer la génération ; rapport de ce qui est généré ou écarté
./gradlew :desktop:checkArdoiseSources    # (dans :desktop:check) les composants Ardoise de Commons ont-ils changé ?
./gradlew :desktop:updateArdoiseSources   # après avoir reporté leur changement dans les composants du PC
```

- **Dossier de données** : option `--data-dir <dossier>`, sinon variable `NOTES_DATA_DIR`, sinon `$XDG_DATA_HOME/com.klaver.notes`
  (par défaut `~/.local/share/com.klaver.notes`, le vrai dossier de l'utilisateur : jamais pendant les essais). `:desktop:test` fixe
  `NOTES_DATA_DIR` sur `desktop/build/tmp/test-data` ; les tests créent leurs propres dossiers temporaires.
- **Journal** : sortie d'erreur et `<dossier de données>/logs/notes-desktop.log`.
- **Captures** : jamais d'outil de capture du système (`spectacle`, `grim`, `import`…), seulement `captureWindow`/`--capture` ou les
  tests Roborazzi. Le journal donne la taille de la fenêtre, l'échelle (HiDPI) et le rendu utilisé.
- **Wayland** : l'app tourne par XWayland (`XToolkit`, rendu OpenGL). Avec le réglage KDE actuel (applications X11 mises à l'échelle
  par KWin), l'app voit une échelle 1 et KWin l'agrandit.
- **Hook pre-commit** (`.scripts/pre-commit`) : formate les `.kt` indexés des trois modules (`:<module>:ktfmtPrecommit`).
- **Ardoise sur le PC** (sous-étape 08) : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/`.
  Thème `ArdoiseTheme` et composants `Ardoise*` dans `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` ; jetons
  générés (`ArdoiseColors`, `ArdoiseDimens`, `ArdoiseTextStyles`, `ArdoiseIcons`, `NotesIcons`…) ; textes par
  `stringResource(Res.string.x)` (paquet `com.klaver.notes.desktop.resources`), tirés des chaînes de Notes Android (et de
  Commons quand Notes ou le PC s'en servent). Galerie : `ArdoiseGallery` (images `desktop/src/screenshots/ArdoiseGallery_*`).
  Mode d'emploi : `app-linux-synchro/08-ardoise-compose.md`.
