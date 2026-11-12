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

### Synchro et appairage (desktop)

L'app écoute sur **47231/tcp** et s'annonce sur le réseau local par mDNS (`_notes-sync._tcp`), avec ou sans fenêtre. Pendant les
essais qui n'ont pas besoin du téléphone : `--sync-port 0 --no-discovery` (port libre choisi par le système, aucune annonce) ou
`--no-sync` (aucun réseau). Une seule app par dossier de données (code de sortie 4 sinon).

```bash
# Sans fenêtre, comme les tests : port libre, pas d'annonce
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --sync-port 0 --no-discovery &

# Commandes envoyées à l'app déjà lancée avec ce dossier de données (code 0 : ok, 1 : refus, 3 : aucune app lancée)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control status        # JSON : port, appairage en cours, appareils
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing open"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing accept 123456"   # le code affiché par status
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing reject"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing close"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "forget <identité>"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "send <identité> <texte>"  # essais du canal
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control received                   # derniers textes reçus

# Fenêtre ouverte sur l'écran « Appareils » (les demandes d'appairage ne sont acceptées que tant qu'il est ouvert)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --devices"
./gradlew :desktop:captureWindow -Pcapture.devices        # capture de cet écran (port libre, pas d'annonce)

# Vérifier l'annonce mDNS depuis le laptop (avahi-utils)
avahi-browse -rt _notes-sync._tcp
```

- **Fichiers** : `<dossier de données>/sync/identity.p12` (clé de l'appareil, lisible par l'utilisateur seul) et `sync/devices.json`
  (appareils appairés). Le canal de commandes est le socket Unix `control.sock` du dossier de données (dans `$XDG_RUNTIME_DIR` si le
  chemin est trop long).
- **Côté Android (build debug seulement)**, envoyer un texte à l'appareil appairé et lire sa réponse :
  `adb -s <série> shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC_SEND --es text "bonjour"`,
  puis `adb -s <série> logcat -d -s NotesSyncDebug`. Ouvrir directement l'écran « Appareils » : extra entier
  `notallyx.intent.extra.FRAGMENT_TO_OPEN` = `R.id.Devices` (valeur dans `android/build/intermediates/runtime_symbol_list/debug/*/R.txt`).
- Détails du protocole et de l'interface pour la synchro : `app-linux-synchro/05-transport-appairage.md`.

### Divers (desktop)

- **Dossier de données** : option `--data-dir <dossier>`, sinon variable `NOTES_DATA_DIR`, sinon `$XDG_DATA_HOME/com.klaver.notes`
  (par défaut `~/.local/share/com.klaver.notes`, le vrai dossier de l'utilisateur : jamais pendant les essais). `:desktop:test` fixe
  `NOTES_DATA_DIR` sur `desktop/build/tmp/test-data` ; les tests créent leurs propres dossiers temporaires.
- **Journal** : sortie d'erreur et `<dossier de données>/logs/notes-desktop.log`.
- **Captures** : jamais d'outil de capture du système (`spectacle`, `grim`, `import`…), seulement `captureWindow`/`--capture` ou les
  tests Roborazzi. Le journal donne la taille de la fenêtre, l'échelle (HiDPI) et le rendu utilisé. La fenêtre d'une capture ne prend
  pas le focus (l'utilisateur continue de taper ailleurs) ; préférer quand même les tests hors écran, et éviter d'ouvrir la fenêtre en
  série.
- **Arrêt avec fenêtre** : `Main.kt` arrête lui-même le processus après la fermeture de la fenêtre (synchro fermée, courte attente,
  code de sortie). Ne pas revenir à l'arrêt immédiat par Compose (`exitProcessOnExit`) : le processus se bloque une fois sur deux.
- **Wayland** : l'app tourne par XWayland (`XToolkit`, rendu OpenGL). Avec le réglage KDE actuel (applications X11 mises à l'échelle
  par KWin), l'app voit une échelle 1 et KWin l'agrandit.
- **Hook pre-commit** (`.scripts/pre-commit`) : formate les `.kt` indexés des trois modules (`:<module>:ktfmtPrecommit`).
- **Ardoise sur le PC** (sous-étape 08) : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/`.
  Thème `ArdoiseTheme` et composants `Ardoise*` dans `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` ; jetons
  générés (`ArdoiseColors`, `ArdoiseDimens`, `ArdoiseTextStyles`, `ArdoiseIcons`, `NotesIcons`…) ; textes par
  `stringResource(Res.string.x)` (paquet `com.klaver.notes.desktop.resources`), tirés des chaînes de Notes Android (et de
  Commons quand Notes ou le PC s'en servent). Un texte propre au PC va aussi dans `android/src/main/res/values*/strings.xml`
  (bloc commenté « app PC », inutilisé sur le téléphone ; exemple : écran « Appareils », `sync/DevicesScreen.kt`). Galerie : `ArdoiseGallery` (images `desktop/src/screenshots/ArdoiseGallery_*`).
  Mode d'emploi : `app-linux-synchro/08-ardoise-compose.md`.
