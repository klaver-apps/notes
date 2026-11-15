# App Linux (desktop) : commandes

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Toujours avec `export JAVA_HOME=~/android-studio/jbr`. Options de lancement : `notes-desktop --help`
(`LaunchOptions.kt`) ; commandes `--control` : commentaire de `ControlSocket` (`desktop/…/sync/ControlSocket.kt`).

```bash
# Compiler
./gradlew :desktop:classes            # app desktop (et :shared)
./gradlew :shared:assemble             # module commun, cibles JVM et Android

# Lancer avec une fenêtre (toujours un dossier de données isolé pendant les essais, et refermer la fenêtre ensuite)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial"   # --trial : dossier d'essai (voir [desktop-regles.md](desktop-regles.md))

# Lancer sans Gradle (script avec le classpath, utile au mode sans fenêtre et aux signaux)
./gradlew :desktop:launcher
desktop/build/launcher/notes-desktop --help

# Mode sans fenêtre : démarre, écrit dans le journal, s'arrête proprement (code 0) sur SIGTERM ou SIGINT
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --trial &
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
# Autres propriétés : -Pcapture.sampleData, -Pcapture.theme=light|dark, -Pcapture.devices, -Pcapture.settings,
# -Pcapture.note=<identité> (voir les pages des écrans, dans l'index de `CLAUDE.md`)
./gradlew :desktop:captureWindow
./gradlew :desktop:captureWindow -Pcapture.file=/tmp/capture.png -Pcapture.delay=3000
# Équivalent en option de lancement (code de sortie 1 si la capture échoue)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --capture /tmp/capture.png [--capture-delay 1500]

# Ardoise (design system) : généré depuis ../commons à chaque compilation, dans desktop/build/generated/ardoise
./gradlew :desktop:generateArdoise        # forcer la génération ; rapport de ce qui est généré ou écarté
./gradlew :desktop:checkArdoiseSources    # (dans :desktop:check) les composants Ardoise de Commons ont-ils changé ?
./gradlew :desktop:updateArdoiseSources   # après avoir reporté leur changement dans les composants du PC
```
