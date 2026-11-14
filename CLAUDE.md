# CLAUDE.md

Voir aussi `AGENTS.md` pour les conventions du projet.

## Corriger un bug : d'abord un test qui échoue

Toute correction de bug (Android, PC ou `:shared`) commence par un test qui **reproduit le bug et échoue** sur le code actuel. Ensuite
seulement vient la correction, et le même test doit alors passer.

- Lancer le test avant la correction et constater l'échec, avec le message ou la pile d'appel attendus. Un test qui passe déjà ne
  prouve rien : le refaire jusqu'à ce qu'il reproduise vraiment le bug, par exemple en rejouant les vrais gestes ou le vrai ordre de
  démarrage.
- Quand une correction a plusieurs parties, retirer chaque partie une à une, le temps d'un essai, pour vérifier que son test échoue
  sans elle.
- Noter dans le rapport ou la description du commit que le test échouait avant la correction et passe après.
- Si le bug touche l'affichage, ajouter une image Roborazzi. Si la logique des listes est concernée, corriger et tester des deux
  côtés, Android et PC, puisque l'éditeur de listes du PC est un portage de celui d'Android.

## Dépôt

Trois modules Gradle : `:android` (app Android, `android/`), `:shared` (Kotlin Multiplatform, cibles Android et JVM, code commun aux
deux apps, `shared/`) et `:desktop` (app Linux, Compose Desktop, dépend de `:shared`, `desktop/`). Les tâches sans préfixe
(`ktfmtCheck`, `ktfmtFormat`…) s'appliquent à tous les modules ; `assembleDebug`, `testDebugUnitTest`, etc. ne concernent que
`:android`. Le build inclut Commons (`../commons`, build composite). Conventions et carte du dépôt : `AGENTS.md`.

- **App Linux et synchro** : spec `archive/app-linux-synchro.md`, détails de chaque partie (protocole, choix, limites, listes de
  vérification) dans `archive/app-linux-synchro/<NN>-*.md`, cités dans les sections ci-dessous.
- **Scripts d'essai** : `scripts/` (`sync-e2e.sh`, `backup-e2e.sh`, `e2e-desktop/`) ; `scripts/*.sh` est ignoré par `.gitignore`,
  un nouveau script s'ajoute avec `git add -f`.
- **Téléphones** : essais et tests instrumentés sur le **Pixel 7 seulement** (`ANDROID_SERIAL=$PIXEL7_SERIAL`, toujours vérifier
  `adb devices -l`, `adb -s`) ; jamais le Pixel 9a (`installDebug` sans série installe sur tous les téléphones branchés).
- **Documentation utilisateur** : site Docusaurus dans `documentation/` (voir « Documentation » en fin de fichier).

## Commandes (Android)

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

# Tout vérifier (Android, :shared, :desktop), environ 13 min. Les tests de :shared passent après ceux des apps
# (shared/build.gradle.kts) : TransportReview22Test occupe tous les processeurs une demi-minute
./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test \
  :desktop:verifyRoborazziJvm :desktop:check --continue
```

### Tests instrumentés (Android)

Dans `android/src/androidTest` (Espresso, UI Automator, orchestrateur de tests). Sur le **Pixel 7 seulement**
(`ANDROID_SERIAL=$PIXEL7_SERIAL`, vérifier `adb devices -l` ; jamais le Pixel 9a). Ils **effacent les données de l'app avant
chaque test** (`clearPackageData`) **puis la désinstallent** : réinstaller ensuite. Garder l'écran du téléphone allumé et
déverrouillé (sans code de verrouillage) ; certains tests l'éteignent et le rallument. Animations du téléphone coupées pendant
l'essai (`settings put global window_animation_scale 0`, idem `transition_animation_scale`, `animator_duration_scale`), remises
à `1.0` ensuite.

```bash
# Compiler seulement (APK de test)
./gradlew assembleDebugAndroidTest

# Tous les tests instrumentés (43, environ 8 min), puis remettre l'app
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug

# Une classe (ou une méthode : …Test#methode). Avec l'orchestrateur de tests, une liste séparée par des virgules ne
# lance que la première classe : une commande par classe
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.utils.WorkersCreatedByWorkManagerTest

# Rapport : android/build/reports/androidTests/connected/debug/index.html
# (résultats bruts : android/build/outputs/androidTest-results/connected/debug/)
```

## App Linux (desktop)

Toujours avec `export JAVA_HOME=~/android-studio/jbr`. Options de lancement : `notes-desktop --help`
(`LaunchOptions.kt`) ; commandes `--control` : commentaire de `ControlSocket` (`desktop/…/sync/ControlSocket.kt`).

```bash
# Compiler
./gradlew :desktop:classes            # app desktop (et :shared)
./gradlew :shared:assemble             # module commun, cibles JVM et Android

# Lancer avec une fenêtre (toujours un dossier de données isolé pendant les essais, et refermer la fenêtre ensuite)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial"   # --trial : dossier d'essai (voir « Règles et repères »)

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
# -Pcapture.note=<identité> (voir les sections ci-dessous)
./gradlew :desktop:captureWindow
./gradlew :desktop:captureWindow -Pcapture.file=/tmp/capture.png -Pcapture.delay=3000
# Équivalent en option de lancement (code de sortie 1 si la capture échoue)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --capture /tmp/capture.png [--capture-delay 1500]

# Ardoise (design system) : généré depuis ../commons à chaque compilation, dans desktop/build/generated/ardoise
./gradlew :desktop:generateArdoise        # forcer la génération ; rapport de ce qui est généré ou écarté
./gradlew :desktop:checkArdoiseSources    # (dans :desktop:check) les composants Ardoise de Commons ont-ils changé ?
./gradlew :desktop:updateArdoiseSources   # après avoir reporté leur changement dans les composants du PC
```

### Règles et repères (desktop)

- **Dossier de données** : option `--data-dir <dossier>`, sinon variable `NOTES_DATA_DIR`, sinon `$XDG_DATA_HOME/com.klaver.notes`
  (par défaut `~/.local/share/com.klaver.notes`, le vrai dossier de l'utilisateur : jamais pendant les essais). `:desktop:test` fixe
  `NOTES_DATA_DIR` sur `desktop/build/tmp/test-data` ; les tests créent leurs propres dossiers temporaires. Une seule app par
  dossier de données (voir « Bureau et paquet »).
- **Dossier d'essai** (sous-étape 23) : un dossier de données n'est un dossier d'essai que s'il porte la marque `.notes-trial`,
  posée par l'option **`--trial`** au premier lancement (dossier neuf seulement ; refusée, code 2, pour le dossier par défaut de
  l'utilisateur et pour un dossier qui contient déjà une base sans la marque), par les scripts d'essai, par `captureWindow` et
  par les tests (`TestDataDir`, `NotesStorage.markTrialDirectory`). Là seulement `--sample-data` et les commandes d'essai de
  `--control` (`data dump`, `pairing open | accept`, `note …`, `backup …`…) sont acceptés. Tout autre dossier est celui d'un
  utilisateur, où qu'il soit. Un dossier d'essai fait avant cette règle : le supprimer, ou y créer le fichier `.notes-trial`.
- **Codes de sortie** : 0 arrêt normal ; 1 capture ratée ou commande `--control` refusée ; 2 option invalide ou `--trial` refusé ;
  3 aucune app lancée pour `--control` ;
  4 dossier de données déjà ouvert par une autre app (qui ne peut pas prendre le relais) ; 5 clé introuvable ou base illisible (rien
  n'est supprimé).
- **Journal** : sortie d'erreur et `<dossier de données>/logs/notes-desktop.log`. `NOTES_SYNC_TRACE=1` y ajoute le type et la taille
  de chaque message de la synchro (jamais son contenu).
- **Captures** : jamais d'outil de capture du système (`spectacle`, `grim`, `import`…), seulement `captureWindow`/`--capture` ou les
  tests Roborazzi. Le journal donne la taille de la fenêtre, l'échelle (HiDPI) et le rendu utilisé. La fenêtre d'une capture ne prend
  pas le focus (l'utilisateur continue de taper ailleurs) ; préférer quand même les tests hors écran, et éviter d'ouvrir la fenêtre en
  série.
- **Arrêt avec fenêtre** : `Main.kt` arrête lui-même le processus quand l'app est quittée (synchro fermée, courte attente, code
  de sortie) ; une fenêtre fermée avec l'icône de la barre système affichée laisse l'app en fond (voir « Bureau et paquet »). Ne pas
  revenir à l'arrêt immédiat par Compose (`exitProcessOnExit`) : le processus se bloque une fois sur deux.
- **Wayland et échelle** (sous-étape 24b) : l'app tourne par XWayland (`XToolkit`, rendu OpenGL). Réglage KDE « Applications X11 :
  appliquer la mise à l'échelle elles-mêmes » actif (celui de l'utilisateur) : l'app lit l'échelle du bureau dans les XSETTINGS
  (`Gdk/UnscaledDPI`, `DesktopScale`) et agrandit son contenu par la densité de Compose (`UiScale`, ×1,15 ici) : net. Réglage inactif :
  KWin agrandit l'app (un peu floue), l'app reste à l'échelle 1. `--ui-scale <f>` force l'échelle (`1` : jamais). `--window-system
  wayland` (`NOTES_WINDOW_SYSTEM`) : `WLToolkit` du JBR, Compose dans une fenêtre Swing (`PanelWindow`), net sans le réglage mais
  dessiné ×2 par le processeur (23 im/s en plein écran, contre 180) : option seulement. Comparer les rendus : `scripts/essai-rendu-net.sh`.
- **Hook pre-commit** (`.scripts/pre-commit`) : formate les `.kt` indexés des trois modules (`:<module>:ktfmtPrecommit`).
- **Ardoise sur le PC** : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/`.
  Thème `ArdoiseTheme` et composants `Ardoise*` dans `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` ; jetons
  générés (`ArdoiseColors`, `ArdoiseDimens`, `ArdoiseTextStyles`, `ArdoiseIcons`, `NotesIcons`…) ; textes par
  `stringResource(Res.string.x)` (paquet `com.klaver.notes.desktop.resources`), tirés des chaînes de Notes Android (et de
  Commons quand Notes ou le PC s'en servent). Un texte propre au PC va aussi dans `android/src/main/res/values*/strings.xml`
  (blocs commentés « app PC », clés `desktop_*`, inutilisés sur le téléphone ; exemple : écran « Appareils »,
  `sync/DevicesScreen.kt`). Galerie : `ArdoiseGallery` (images `desktop/src/screenshots/ArdoiseGallery_*`).
  Mode d'emploi : `archive/app-linux-synchro/08-ardoise-compose.md`.

### Données (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/data/`. L'app ouvre ses données au démarrage (`NotesStorage`), avec ou sans
fenêtre.

```bash
# Lancer avec le jeu de notes d'essai (base vide, dossier d'essai seulement : --trial)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data"
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery --sample-data &

# Regarder la base de l'app lancée (elle est chiffrée : sqlite3 ne l'ouvre pas)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "data status"   # JSON : notes, révision, clé…
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "data dump"     # JSON : tout, notes comprises (dossier d'essai)

# Après un changement de schéma (nouvelle migration dans Schema.MIGRATIONS) : enregistrer desktop/schemas/<version>.sql
./gradlew :desktop:test --tests '*SchemaTest*' -Pnotes.schema.record
```

- **Fichiers du dossier de données** : `notes.db` (SQLite chiffré en entier, format SQLCipher 4), `attachments/` (pièces jointes
  chiffrées), `key.json` (où est la clé), `master.key` (la clé, quand elle est dans un fichier), `notes.lock`, `sync/`
  (`identity.p12`, clé de l'appareil, lisible par l'utilisateur seul et fermée par la clé des données ; `devices.json`, appareils
  appairés), `settings.json` (réglages), `lock.properties` (verrouillage), `backup-password.bin` (mot de passe des sauvegardes,
  chiffré), `reminders.properties` (jusqu'où les rappels ont été regardés), `logs/`, `control.sock` (canal des commandes, dans
  `$XDG_RUNTIME_DIR` si le chemin est trop long), `.notes-trial` (marque d'un dossier d'essai). Schéma actuel de la base : 3
  (`desktop/schemas/3.sql`). Le dossier est créé en `rwx------`, avec `attachments/`, `sync/` et `logs/` ; seul le dossier par
  défaut est remis en `rwx------` s'il était plus ouvert : l'app ne change jamais les droits d'un dossier existant donné par
  `--data-dir`, seulement ceux de ses sous-dossiers à elle (`prepareDataDirectory`, sous-étapes 21 et 23).
- **Clé** : option `--key-store auto|wallet|file` (ou `NOTES_KEY_STORE`). Par défaut (`auto`), KDE Wallet pour le vrai dossier de
  données de l'utilisateur, un fichier `master.key` (`rw-------`) pour tout dossier donné par `--data-dir` ou `NOTES_DATA_DIR` : les
  essais ne touchent donc jamais au portefeuille. **Ne jamais lancer un essai avec `--key-store wallet`** sans l'accord de
  l'utilisateur (c'est son gestionnaire de mots de passe) ; les tests utilisent un faux portefeuille (`FakeSessionBus`). Une clé du
  vrai dossier mise dans un fichier faute de portefeuille (`"walletLater"` dans `key.json`) y est déplacée au premier lancement où
  il répond (`KeyVault.moveToWallet`) ; Réglages › Avancé dit où est la clé, et qu'elle a été déplacée (`"movedFromFile"`).
- **Accès aux données** : l'interface lit par des `Flow` (`database.observeNotes(NoteQuery(…))`, `observe { … }`) et écrit par les
  fonctions `suspend` (`saveNote`, `updateNotes`, `write { … }`) ; la synchro utilise `readBlocking` / `writeBlocking(origin)`.
  Toute écriture d'une note ou d'une étiquette passe par `NotesWriter`, qui tient le suivi des changements (révision, origine,
  traces de suppression) ; jamais de SQL ailleurs. Les notes masquées ne sortent d'une liste qu'avec `hidden = true`.
- **Dans un test** : `NotesStorage.open(dossierTemporaire, KeyStorePreference.FILE)` puis `SampleData.fill(storage)` pour le jeu
  d'essai (20 notes, toujours les mêmes).
- Mode d'emploi complet (API pour l'interface et pour la synchro, format des fichiers) : `archive/app-linux-synchro/06-desktop-base-donnees.md`.

### Appairage et transport (desktop et Android)

L'app PC écoute sur **47231/tcp** et s'annonce sur le réseau local par mDNS (`_notes-sync._tcp`, 5353/udp), avec ou sans fenêtre ;
le téléphone appelle toujours. Pendant les essais qui n'ont pas besoin du téléphone : `--sync-port 0 --no-discovery` (port libre
choisi par le système, aucune annonce) ou `--no-sync` (aucun réseau).

```bash
# Sans fenêtre, comme les tests : port libre, pas d'annonce
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery &

# Commandes envoyées à l'app déjà lancée avec ce dossier de données (code 0 : ok, 1 : refus, 3 : aucune app lancée) ;
# « pairing open », « pairing accept » et « data dump » ne sont acceptées que dans un dossier d'essai (--trial, sous-étape 23)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control status        # JSON : port, appairage en cours, appareils
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing open"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing accept 123456"   # le code affiché par status
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing reject"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing close"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "forget <identité>"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "sync wait 30000"      # attend que les appareils connectés soient à jour

# Fenêtre ouverte sur l'écran « Appareils » (les demandes d'appairage ne sont acceptées que tant qu'il est ouvert)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --devices"
./gradlew :desktop:captureWindow -Pcapture.devices        # capture de cet écran (port libre, pas d'annonce)

# Vérifier l'annonce mDNS depuis le laptop (avahi-utils)
avahi-browse -rt _notes-sync._tcp
```

- **Pare-feu** : règles ufw de 47231/tcp et 5353/udp en place (spec, « Pare-feu ») ; un autre port demande l'accord de
  l'utilisateur. Par le câble, `scripts/sync-e2e.sh --usb` passe par `adb reverse` (port 47300) et ne dépend ni du Wi-Fi ni d'ufw.
- **Côté Android (build debug seulement)**, le récepteur `SyncDebugReceiver` (`android/src/debug`) fait par adb ce qu'un
  utilisateur ferait dans l'app (créer, modifier, supprimer une note, appairer, synchroniser, sauvegarder, tout lister) :
  `adb -s <série> shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC --es do dump --es tag t1`,
  réponse dans `adb -s <série> shell run-as com.klaver.notes cat files/sync-debug/result.json`. Ouvrir directement l'écran
  « Appareils » : extra entier `notallyx.intent.extra.FRAGMENT_TO_OPEN` = `R.id.Devices` (valeur dans
  `android/build/intermediates/runtime_symbol_list/debug/*/R.txt`).
- **Permissions Android** : `INTERNET` et `ACCESS_LOCAL_NETWORK` (demandée à l'ouverture de l'écran « Appareils », dès l'API 37) ;
  sur un système où le réseau se coupe app par app, `INTERNET` peut rester coupée après une mise à jour (`pm grant` pour l'essai).
- Détails du protocole et de l'interface : `archive/app-linux-synchro/05-transport-appairage.md`.

### Synchronisation

Le moteur est dans `:shared` (`sync/engine` : `SyncSession`, `SyncStore`, `SyncRunner`), branché sur Room (`AndroidSyncStore`,
`SyncManager`, `SyncWorker`) et sur la base du PC (`DesktopSyncStore`, dans `SyncService`).

```bash
# Tests du moteur (dont les simulations : deux appareils, n'importe quel ordre, coupures) et des deux branchements
./gradlew :shared:jvmTest --tests '*engine*' :shared:testAndroidHostTest --tests '*engine*'   # allTests ne prend pas --tests
./gradlew :desktop:test --tests '*SyncSynchronisationTest*' --tests '*SyncHeadlessTest*'
./gradlew testDebugUnitTest --tests '*AndroidSyncStoreTest*' --tests '*SyncManagerTest*' --tests '*Migration15Test*'
# Base 13 de 120 notes migrée puis synchronisée, et réparation d'une base migrée par une version d'avant (sous-étape 26)
./gradlew testDebugUnitTest --tests '*SyncOfMigratedNotesTest*'
./gradlew :shared:jvmTest --tests '*SyncSharedRevisionTest*'

# Essais de bout en bout Pixel 7 ↔ app PC (dossier de données d'essai /tmp/notes-sync-e2e, jamais le Pixel 9a)
scripts/sync-e2e.sh --build            # tout (22 scénarios, liste en tête du script : listes, déplacements, conflit,
                                       # simultané, pièces jointes, sauvegarde restaurée, rappels, coupure réseau…)
scripts/sync-e2e.sh creation conflit   # seulement ces scénarios (l'appairage se fait avec « appairage »)
scripts/sync-e2e.sh --usb              # par le câble (adb reverse, port 47300) : ne dépend ni du Wi-Fi ni du port 47231
scripts/sync-e2e.sh --usb --window     # suite complète : app PC en fond, fenêtre fermée, sur un bus D-Bus privé
                                       # (faux Plasma, faux serveur de notifications : scripts/e2e-desktop/), ~15 min
# Le téléphone garde ses notes et ses appairages d'avant ; les notes faites par le script sont supprimées à la fin.
# --keep laisse l'app PC lancée et le téléphone appairé. En Wi-Fi, les scénarios à gros fichier sont sautés sans
# --big-files ; « conflit » coupe le Wi-Fi du téléphone (il doit se reconnecter seul ensuite). Sur un Wi-Fi mesuré
# (partage de connexion), la tâche de fond du téléphone ne tourne pas : c'est voulu. Résultats et limites :
# archive/app-linux-synchro/18-tests-bout-en-bout.md (avec la liste de vérifications à la main, Pixel 7 et vrai bureau)

# Commandes d'essai de l'app PC lancée avec un dossier d'essai (--trial ; refusées sur tout autre dossier)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control 'note create {"title":"Essai","body":"texte"}'
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "note get <id>"   # aussi : update, delete
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment add IMAGE /chemin/image.png"
```

- **Quand le téléphone synchronise** (`SyncManager`) : en direct tant que Notes est à l'écran ; à la sortie, quelques secondes pour
  finir puis une tâche sans notification s'il reste à envoyer ; toutes les 15 minutes en Wi-Fi non mesuré sinon (`SyncWorker`).
  Jamais par le réseau mobile, jamais de service au premier plan. Le PC écoute toujours et pousse ses changements sur le canal ouvert.
- **Appareil oublié** (sous-étapes 21 et 23) : ce que chaque appareil sait de l'autre (où en est la synchro, bases, traces de
  suppression qu'il n'a pas eues) est gardé **trois mois** (`FORGOTTEN_DEVICE_KEPT_MILLIS` ; la date de l'oubli est dans
  `devices.json`, `PairedDeviceStore.forgotten`) ; réappairé dans ce délai, il reprend où il en était, une note supprimée
  entre-temps est supprimée de l'autre côté aussi. Passé le délai, c'est effacé (`purgeTraces`) : tout est recomparé au
  réappairage. Les traces sont purgées jusqu'au plus petit accusé des appareils appairés ou gardés (toutes, sans aucun appareil).
  « Oublier » prévient l'autre appareil sur un canal fait pour cela (`ChannelPurpose.FORGET`). L'oubli appris par le
  téléphone est gardé (`SyncManager.forgottenBy`, d'un lancement à l'autre) jusqu'à ce qu'un écran l'ait dit
  (`tellForgottenBy`, sur tout écran, ou à l'ouverture suivante de Notes ; sous-étape 25).
- **Liste des appareils illisible** (sous-étape 25) : tant que `sync/devices.json` du PC ne peut pas être lu (droits, disque),
  il n'est jamais réécrit, `PairedDeviceStore.canBeRead()` est faux, et le PC répond « indisponible »
  (`Refusal.UNAVAILABLE`, lu « autre » par une version d'avant) au lieu de « non appairé » : le téléphone garde l'appairage et
  réessaie ; l'écran « Appareils » du PC le dit. Ne jamais répondre `UNPAIRED` sans avoir pu lire la liste.
- **Copie ancienne d'une base remise en place** (sous-étape 23) : chaque appareil garde jusqu'où il a envoyé
  (`SyncPeerState.sentRevision`) et ce qu'il a vu de l'autre (`seenRevision` ; les deux sur le PC seulement), et dit dans son
  `hello` ce que l'autre a accusé ; les deux appareils en concluent ensemble qu'une base est revenue en arrière (même modifiée
  au point que ses révisions ont dépassé celles d'avant) et recomparent tout, sans base : rien n'est écrasé. Format d'échange 2.
  Une seule session à la fois par appareil, des deux côtés (`sessionLocks`) : ne jamais en lancer deux pour le même appareil.
  Chaque appareil juge avec la révision qu'il a dite dans son `hello` (`SyncSession.toldRevision`, sous-étape 25).
- **Limites connues** (sous-étape 25, décision de l'utilisateur : pas de migration Room 16, le téléphone ne garde ni
  `sentRevision` ni `seenRevision`) : (a) le fichier de la base **du téléphone** remplacé par une copie plus ancienne (à la main,
  ou par un outil de synchronisation de fichiers avec les données dans le dossier public) puis réécrit au-delà de ses anciennes
  révisions avant la synchro suivante ; (b) les données du PC remises en arrière alors que le téléphone tenait un message
  appliqué en partie (une note du message était ouverte). Un changement peut alors être perdu. Les deux cas et leurs témoins :
  `SyncKnownLimitsTest` (un test de limite qui échoue = limite fermée, documentation à reprendre) ; ce qui est vu avec le
  téléphone tel qu'il est : `SyncSessionSimulationTest` (`…WithThePhoneAsItIs`). Le site le dit (`pairing-and-sync.mdx`), et
  l'app ne conseille plus de synchroniser le dossier public par un outil tiers.
- **Une révision par note** (sous-étape 26) : la synchro envoie les notes par révision, un message après l'autre, la suite
  étant lue « après la révision de la dernière note envoyée ». Deux notes ne doivent donc jamais partager une révision : les
  triggers d'Android et `NotesWriter` du PC en donnent une à chaque écriture, et `SyncTracking.heal` (migration 13 → 14, et
  avant chaque session par `AndroidSyncStore.prepare`) en redonne une à chaque note qui partage la sienne (`spread`). Avant
  cette correction, la migration donnait la révision 1 à toutes les notes d'avant le suivi : au-delà de 50 notes (un message),
  les autres n'étaient jamais envoyées et les deux écrans disaient « à jour ». La session se protège aussi : elle ne coupe
  jamais un message entre deux notes de même révision (`SyncSession.wholeRevisions`). Une base déjà migrée par une version
  d'avant se répare seule à la première session : les notes reprennent une révision chacune et repartent, celles que l'autre
  appareil a déjà sont fusionnées avec leur base, sans changement. Tests : `SyncOfMigratedNotesTest`, `SyncSharedRevisionTest`.
  Quand une synchro « à jour » semble incomplète : compter des deux côtés avant tout (`--control "data status"`, `do dump`
  du récepteur de debug) ; détails et requêtes : `archive/app-linux-synchro/26-depannage-synchro-partielle.md`.
- **Note ouverte dans un éditeur (sous-étape 27)** : l'éditeur ne **tient** la note (`NotesBeingEdited.begin/end` sur Android,
  `database.editing` sur le PC) que pendant qu'il a des changements non enregistrés (du premier changement à l'enregistrement
  qui l'écrit ; sur Android aussi pendant l'ouverture). Ce que la synchro reçoit pour une note tenue attend ; sinon la synchro
  l'écrit aussitôt et l'**éditeur ouvert le montre** : il suit sa note en base et fusionne la version écrite avec ce qu'il montre
  (`mergeNote`, changements non enregistrés compris : Android `EditActivity.showStoredChange`, PC `NoteEditorState.onStored`),
  curseur gardé, historique d'annulation repris à zéro si le titre, le texte ou les éléments changent. **Un enregistrement
  n'écrase jamais** une version écrite depuis ce que l'éditeur a lu : il fusionne dans sa transaction (Android
  `NoteModel.write`, PC `EditorStore.save`), et les pièces jointes et rappels changés dans l'éditeur Android s'appliquent à ce
  que la base tient (`NoteModel.changeInDatabase`). Sur Android, **la note est déclarée avant d'être lue** à l'ouverture
  (`NoteModel.prefetch` / `setState`, `BaseNoteDao.getForEditing`), et `applyIncoming` refuse dans sa transaction une note
  tenue (sous-étape 23) : ne jamais lire une note pour l'éditer et la déclarer après. Tests : `EditorFollowsSyncTest`,
  `AndroidSyncStoreTest` (sous-étape 27), `SyncSynchronisationTest.aNote…` (PC). Ce qui
  lit puis réécrit une note sans éditeur le fait dans une seule transaction (case cochée dans un widget,
  `WidgetProvider.checkItem`, sous-étape 25). Les commandes
  d'essai `note update` du PC et `update` / `append` du téléphone réécrivent la note sans fusionner : elles ne remplacent pas un
  éditeur dans un essai de modification simultanée (les faire entre `edit begin` et `edit end`, note tenue).
- **Ordre des versions d'une note (sous-étape 28)** : l'éditeur rend sa note sur un autre fil que la session, à n'importe quel
  moment. La session fusionne quand même les versions reçues pour une note **dans l'ordre de leur envoi** : une version attend
  tant qu'une plus ancienne de la même note attend (`SyncSession.processReceived`, `apply`). Sans cela, la note rendue entre
  deux regards de la session faisait fusionner la version récente avant l'ancienne, et un appareil perdait sa modification
  sans que rien ne le dise (le défaut rare du scénario `simultane`). Ne jamais relire `isEditing` message par message sans
  cette garde. Test : `SyncReleaseOrderTest`. Sur le PC, l'éditeur ignore une version de la base plus ancienne que celle dont
  il vient (`NoteEditorState.baseRevision`).
- **Limite connue, lignes en double (sous-étape 28)** : quand des versions de la même note se croisent sur le canal (les deux
  appareils l'écrivent au même moment), une fusion peut se faire sur un ancêtre trop ancien et doubler des lignes que les deux
  versions avaient déjà ; jamais de perte. La fusion de texte réunit maintenant les lignes ajoutées au même endroit par les
  deux versions (`TextMerge.appendUnion`), ce qui retire une partie des cas ; le reste demande que la session garde un ancêtre
  commun par note. Mesure et témoin : `SyncOnceSimulationTest` (ignoré ; chaque ligne écrite doit être là une seule fois),
  `archive/app-linux-synchro/28-relecture.md`.
- **Changement de schéma** : Android 15 (`Migration15`, `android/schemas/…/15.json`), PC 3 (`desktop/schemas/3.sql`).
- **Synchro lente ou figée** : regarder le réseau avant le code. Un partage de connexion peut relayer très mal
  entre ses clients (pertes, coupures de plusieurs minutes) : `ping` dans les deux sens, débit brut par `nc` (le téléphone écoute),
  `ss -tni` des deux côtés (`cwnd`, `retrans`, `notsent`). Pour écarter le réseau : `scripts/sync-e2e.sh --usb`. L'écran
  « Appareils » dit où en est le fichier en cours (`SyncProgress.filePercent`), le journal du PC les fichiers lents ou coupés et
  la raison d'un canal perdu, logcat `NotesSync` de même. Un canal sans aucun octet pendant 45 s est fermé puis rouvert, le
  fichier reprend où il s'était arrêté. Détails : `archive/app-linux-synchro/07b-depannage-synchro-lente.md`.
- Détails (protocole, choix, limites) : `archive/app-linux-synchro/07-synchro-bidirectionnelle.md` ; modèle commun et fusion :
  `archive/app-linux-synchro/04-shared-modeles-fusion.md`.

### Écran principal (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/main/` (écran principal ; l'éditeur est dans `editor/`, voir « Éditeur
(desktop) »). `NotesApp(darkTheme, storage, sync)` crée un `MainModel` (état et actions, comme les view models de l'écran
principal d'Android) ; `NotesWindow(darkTheme, model, thumbnails)` pour les tests.

```bash
# Fenêtre avec le jeu d'essai, thème forcé (sans --theme : celui des réglages)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --theme dark"
# Capture de l'écran principal avec le jeu d'essai (base de capture vide seulement : rm -r desktop/build/tmp/capture-data)
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light
# Tests de l'écran principal (comportement, modèle, images Main_* en français, clair et sombre)
./gradlew :desktop:test --tests '*main*'
```

- **Navigation** (`Screen`, pile dans `MainModel.backStack`) : écrans racine (vue d'ensemble Notes / Listes, une étiquette,
  rappels `Screen.Reminders`) avec grand titre, barre de recherche et puces ; écrans secondaires (archives, corbeille,
  étiquettes, appareils, éditeur, réglages `Screen.Settings`, notes masquées `Screen.HiddenNotes`) avec « Retour ».
- **Puces de l'accueil, comme Android** (`MainActivity.rootFilters`) : les étiquettes de l'onglet ; « Rappels » seulement quand
  une note du dossier Notes (non masquée) a un rappel, ou que l'écran des rappels est affiché (`OverviewSummary.hasReminders`).
  Pas de puce ni d'écran « Sans libellé » : Android n'y mène plus (tiroir retiré, écran de départ fixe depuis le schéma 4 de
  ses préférences) ; `startView` d'un `settings.json` d'Android (`START_VIEW_UNLABELED`) est ignoré, l'app s'ouvre sur l'accueil.
  `DesktopFeatures` garde les drapeaux des écrans ajoutés au fil des sous-étapes (tous à `true`).
- **Options d'affichage** (`DisplayOptions` : grille ou liste, tri ; onglets) : gardées dans les réglages (`AppSettings`), aux
  valeurs par défaut d'Android (grille sur le PC) ; `CardOptions` des cartes fixes, comme sur Android.
- **Raccourcis** (`App.kt`, `handleShortcut`) : Ctrl+F, Ctrl+N (Ctrl+Maj+N : l'autre type), Ctrl+A, Suppr, Ctrl+Z (« Annuler » du
  snackbar), Ctrl+1 / Ctrl+2, Échap, Alt+←, Ctrl+Q (quitter, `Main.kt`). Souris : clic droit ou Ctrl+clic sélectionne, Maj+clic
  sélectionne une plage.
- Notes masquées jamais affichées (requêtes sans `hidden = true`) ; images des cartes déchiffrées et réduites hors du fil de
  l'interface (`Thumbnails`) ; celles d'une note masquée ne sont jamais gardées en mémoire (oubliées dès que la note est masquée,
  `NotesDatabase.hiddenImages`). Détails : `archive/app-linux-synchro/09-desktop-ecran-principal.md`.

### Éditeur (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/editor/`. `NoteEditor(model, screen)` (ouvert par `Screen.Editor`) : cadre de
l'éditeur d'Android (barre du haut : retour, titre compact, épingler, menu ⋮ avec les dates ; titre, étiquettes, texte ; barre du
bas : « Aa », couleurs, « + », annuler, rétablir). L'état et les règles sont dans `NoteEditorState` (testé sans interface), la
mise en forme dans `RichText.kt` (une `StyleRun` par style, comme les spans d'Android), l'accès à la base dans `EditorStore`. Les
listes ont leur éditeur dans `editor/list/` (voir « Éditeur de listes (desktop) »).

```bash
# Fenêtre ouverte sur une note du jeu d'essai (la première : 5a3b1e00000000000000000000000001)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --no-sync --open-note 5a3b1e00000000000000000000000001"
# Capture de la vraie fenêtre sur cette note (base de capture vide la première fois : rm -r desktop/build/tmp/capture-data)
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=5a3b1e00000000000000000000000001 -Pcapture.theme=dark
# Tests de l'éditeur (logique, base réelle, souris et clavier, images Editor_* en français, clair et sombre)
./gradlew :desktop:test --tests '*editor*'
# Règles des dates d'enregistrement (communes, dans :shared, celles de NoteModel d'Android)
./gradlew :shared:jvmTest --tests '*NoteEditsTest*'
```

- **Enregistrement** : 1 s après le dernier changement, à la fermeture (« Retour », Échap, fenêtre fermée : `PendingWrites`,
  attendu par `Main.kt` avant de fermer les données) et par Ctrl+S. Dates : `Note.datedForSave` de `:shared` (une modification
  date la note, un simple déplacement garde sa date, la corbeille la date de la suppression, un repli de tâches la garde). Une
  note neuve n'est créée qu'une fois non vide ; une note vidée puis fermée est supprimée définitivement (comme Android).
- **Synchro** : l'éditeur ne tient sa note (`database.editing.begin/end`) que pendant qu'il a des changements non enregistrés
  (`changed` → `releaseIfSaved`, sous-étape 27). Ce qui change la note en base pendant l'édition (version reçue du téléphone,
  étiquette renommée, commande d'essai, action de l'écran principal) est fusionné dans l'éditeur (`NoteEditorState.onStored`,
  `mergeNote`), et un enregistrement ne l'écrase jamais (`EditorStore.save` fusionne dans la même transaction si la base a
  changé).
- **Raccourcis** (dans l'éditeur) : Ctrl+B, Ctrl+I, Ctrl+E (chasse fixe), Ctrl+Maj+X (barré), Ctrl+K (lien), Ctrl+M (effacer la
  mise en forme), Ctrl+Z, Ctrl+Maj+Z ou Ctrl+Y, Ctrl+F (rechercher dans la note), Ctrl+S, Échap (ferme la recherche ou le
  panneau, puis l'éditeur), Ctrl+N (nouvelle note). Ctrl+clic sur un lien l'ouvre ; le curseur dans un lien montre sa bulle
  (ouvrir, copier, modifier, supprimer). Liens vers une note : `note://<identité>/<NOTE|LIST>`.
- **Tests** : `LocalClipboard` et `LocalLinkOpener` remplacés par des faux (`EditorTesting.kt`) : jamais le presse-papiers de la
  session ni le navigateur.
- Détails (choix, limites) : `archive/app-linux-synchro/10-desktop-editeur-texte.md`.

### Éditeur de listes (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/editor/list/`. Les règles sont un **portage du `ListManager` d'Android**
(`ListManager.kt`, `ListItem.kt` : mêmes fonctions, mêmes positions, mêmes `order`, sans les vues) ; ses tests sont ceux d'Android,
portés (`ListManager*Test`, `ClosingCheckedSubtasksTest`). Un changement de comportement des listes se fait des deux côtés, test
compris. `ListEditorState` (ce que l'écran montre et demande, focus, replis, recherche) et `ListEditor.kt` (l'écran,
glisser-déposer `ListDrag`) ; `NoteEditorState.list` les relie à la note (historique `ListStep`, enregistrement, fusion).

```bash
# Logique (tests d'Android portés, dont la cohérence aléatoire), écran (souris, clavier), images List_* (clair, sombre)
./gradlew :desktop:test --tests '*editor.list*' --tests '*NoteEditorListTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*ListEditorScreenshotTest*'
```

- **Élément vide** (sous-étape 28) : un élément sans texte n'est pas un élément de la note, des deux côtés : il n'est jamais
  enregistré ni envoyé (`ListEditorState.noteItems`, comme `NoteModel.getBaseNote` d'Android ; sauf une tâche vide qui a des
  sous-tâches), et celui qu'on est en train d'écrire reste à l'écran, avec le curseur, quand une version de l'autre appareil
  est montrée (`ListEditorState.load`, `ListManager.load` d'Android). Après une telle version, le curseur reste dans son
  élément (retrouvé par son texte, son niveau et son rang), pas à sa place d'avant.
- **Note.items** reste dans l'ordre de la liste : `openList` le met comme Android l'enregistre (`storedLayout`, puis `init`
  et `splitByChecked`), `toNoteItems` le remet dans l'ordre (comme `toNote()`). Une liste ouverte puis fermée sans changement
  n'est pas réécrite.
- **Tri des éléments cochés** : `ListItemSort` (trois valeurs d'Android) ; fixe à la valeur par défaut d'Android
  (`ListItemSort.DEFAULT`, passé à `NoteEditorState(listSorting = …)`), comme sur Android où ce n'est plus un réglage.
- **Clavier** (dans un élément) : Entrée (élément après), Retour arrière dans un élément vide (supprimé), Tab / Maj+Tab
  (indenter, désindenter), Alt+↑ / Alt+↓ (déplacer), Ctrl+Entrée (cocher), ↑ / ↓ (élément précédent, suivant). Souris : poignée
  (survol) pour glisser, décalage latéral pour indenter (une tâche seulement sur place : déplacée, elle reste une tâche, comme sur
  Android, sous-étape 17f).
- Détails (choix, limites) : `archive/app-linux-synchro/11-desktop-editeur-listes.md` ; corrections des listes faites des deux côtés :
  `17c` à `17f`.

### Pièces jointes (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/attachments/` (import, fichiers en clair temporaires, dialogues de fichiers, son)
et, dans l'éditeur, `editor/AttachmentsController.kt`, `EditorAttachments.kt`, `ImageViewer.kt`, `RecordAudioDialog.kt`. Bouton
« + » de la barre du bas (images, fichier, enregistrement, « Lier une note »), images au-dessus du titre, fichiers sous le titre,
enregistrements à la fin ; glisser-déposer de fichiers depuis le bureau.

```bash
# Tests : son (enregistrement, encodage, décodage, lecteur), import, éditeur (souris, clavier), images Attachments_*
./gradlew :desktop:test --tests '*attachments*' --tests '*EditorAttachments*' --tests '*NoteEditorAttachmentsTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*AttachmentsScreenshotTest*'
# Essai de bout en bout : enregistrement du PC lu par Android, enregistrement du téléphone lu par le PC (par le câble)
scripts/sync-e2e.sh --usb appairage audio
# Commandes d'essai (app lancée avec un dossier d'essai) : enregistrer un son synthétique, décoder un enregistrement
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment record-synthetic 3 440"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment probe <nom> 440"
```

- **Micro et haut-parleurs : jamais dans les tests ni les essais.** `LocalAudioDevices` (micro `MicrophoneCapture`, sortie
  `SpeakerOutput`) est remplacé dans les tests par `TestAudioDevices` (son synthétique `SyntheticCapture`, sortie muette
  `SilentOutput`) ; de même `LocalFilePicker` (dialogues `kdialog`, `zenity` ou Swing) et `LocalFileOpener` (`xdg-open`) par des
  faux (`editor/AttachmentTesting.kt`) : aucun test n'ouvre de dialogue ni d'application.
- **Format des enregistrements** : celui d'Android (AAC LC dans un MPEG-4, `.m4a`), encodé par `ffmpeg` pendant
  l'enregistrement ; sans `ffmpeg` (`NOTES_FFMPEG=none` pour essayer), WAV, qu'Android lit aussi. La lecture décode par `ffmpeg`
  (sans lui : WAV seulement). Le paquet dépend de `ffmpeg`.
- **Fichiers en clair** (enregistrement en cours, lecture, fichier ouvert avec une autre application) : seulement dans
  `PrivateTemp` (`$XDG_RUNTIME_DIR/com.klaver.notes/<pid>`, en mémoire, `rwx------` ; sans `XDG_RUNTIME_DIR`, un dossier de
  l'utilisateur seul dans `/dev/shm`, vérifié ; le dossier de données en dernier recours, avec un avertissement au journal), vidé à
  l'arrêt et, après un arrêt brutal, au lancement suivant. Les pièces jointes restent chiffrées dans `attachments/`.
- Une pièce jointe retirée d'une note n'est pas supprimée aussitôt : `deleteUnused` la retire après un jour. Un fichier
  attendu de l'autre appareil (`PendingAttachment`) s'affiche « En attente de la synchronisation » puis apparaît à son arrivée.
- Détails (choix, limites) : `archive/app-linux-synchro/12-desktop-pieces-jointes.md`.

### Notes masquées et verrouillage (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/lock/`. Les notes masquées et le verrouillage de l'app s'ouvrent avec le **mot
de passe de la session Linux**, demandé par polkit (`pkcheck`, dialogue de l'agent du bureau : l'app ne voit jamais le mot de
passe). `NotesLock` tient les deux verrous (créé par `Main.kt`, gardé d'une fenêtre à l'autre, passé à `NotesApp` puis à
`MainModel.lock`) ; `PolkitAuthenticator` pose la question ; options dans `<dossier de données>/lock.properties`.

```bash
# Tests : verrou (faux mot de passe, horloge de test), polkit (faux pkcheck ; sur le vrai système seulement ce qui ne demande rien),
# notes masquées dans la fenêtre (modèle, souris, clavier), images Hidden_* et Lock_*
./gradlew :desktop:test --tests '*lock*' --tests '*HiddenNotes*'
./gradlew :desktop:recordRoborazziJvm --tests '*HiddenNotesScreenshotTest*'
# L'action polkit de Notes est-elle installée ? (ne demande rien)
pkaction --action-id com.klaver.notes.unlock
```

- **Jamais le vrai mot de passe dans un test ou un essai** : les tests passent un `FakeAuthenticator` (`lock/FakeAuthenticator.kt`) ;
  `NotesLock.unavailable()` (défaut de `NotesApp` et `MainModel`) ne déverrouille jamais rien. Ne jamais lancer `pkcheck` avec
  `--allow-user-interaction` dans un test.
- **Action polkit** : `desktop/polkit/com.klaver.notes.policy` (deux actions `auth_self`, `com.klaver.notes.show-hidden-notes` et
  `com.klaver.notes.unlock`, rien de gardé par polkit). Sans elle, masquer est refusé et un dialogue dit pourquoi. Installée par le
  paquet ; pendant les essais, par l'utilisateur seulement :
  `sudo install -m 644 desktop/polkit/com.klaver.notes.policy /usr/share/polkit-1/actions/` (jamais par un agent).
- **Notes masquées** : menu ⋮ « Notes masquées » → mot de passe → `Screen.HiddenNotes(folder)` (onglets, puces Archivées / Corbeille,
  recherche à elles) ; « Masquer » / « Ne plus masquer » dans le menu de la sélection et de l'éditeur, avec « Annuler ». Reverrouillées
  en quittant leurs écrans, fenêtre réduite ou fermée, 2 min sans usage (`HIDDEN_NOTES_IDLE_MILLIS`), app verrouillée ; leurs écrans
  (et l'éditeur ouvert depuis eux) sont alors quittés. Lues seulement déverrouillées (`hiddenNotesOf`, `hiddenSummary`).
- **Verrouillage de l'app** (désactivé par défaut) : section « Sécurité » des réglages (`LockSettingsSection`, options à part dans
  `lock.properties`) ; l'activer demande le mot de passe. Verrouillée au lancement puis après le délai
  sans usage (touche ou souris dans la fenêtre) ou dès que la fenêtre est quittée ; la fenêtre ne montre alors que `LockScreen`.
- Détails (choix, limites) : `archive/app-linux-synchro/13-desktop-notes-masquees-verrouillage.md`.

### Réglages (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/settings/`. Menu ⋮ → « Paramètres » (`Screen.Settings`), comme l'écran des
réglages d'Android. Sections, dans l'ordre (`SettingsSections.all`, `SettingsSlot`) : Apparence (thème, accent ; langue, propre au
PC), Sauvegardes, Synchronisation (Appareils, si la synchro tourne), Sécurité, Rappels, Bureau, Avancé (dossier des données),
Paramètres (exporter, importer, réinitialiser).

```bash
# Fenêtre ouverte sur les réglages (dossier d'essai) ; capture de la vraie fenêtre sur les réglages
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --no-sync --settings"
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.settings -Pcapture.theme=light
# Tests : stockage, langue, écran (souris, clavier), réglages gardés par l'écran principal, images Settings_*, Labels_hidden_*
./gradlew :desktop:test --tests '*settings*' --tests '*MainModelSettingsTest*'
```

- **Stockage** : `SettingsStore`, `<dossier de données>/settings.json` (objet JSON) lu au lancement, changé aussitôt en mémoire
  (`set`, `edit`, depuis le fil de l'interface) et écrit en fond (`flush`, `close` à l'arrêt) ; observable (`flow`, `state`).
  Seules les valeurs choisies sont écrites ; un fichier illisible donne les valeurs par défaut et n'est jamais supprimé.
- **Clés d'Android** : `AppSettings` (thème `themeMode`, accent `accentChoice`, `view`, `notesSorting`, `notesSortingDirection`,
  `overviewTab`, `hiddenOverviewTab`, `labelsHiddenInNavigation`) a les clés et le format de `NotesPreferences` : un fichier
  exporté par l'un s'importe dans l'autre. Les clés propres au PC commencent par `desktop` (`desktopLanguage`,
  `desktopBackupsFolder`, `desktopRunInBackground`, `desktopReminderNotifications`). Le verrouillage reste dans `lock.properties`
  (ni exporté, ni importé, ni réinitialisé, comme le verrou d'Android).
- **Ajouter une section** : un `SettingsSection` (emplacement `SettingsSlot`, `Content`, `keys` exportées et réinitialisées, `pages`
  ouvertes par `context.openPage(id)`), dans son propre fichier, listé dans `SettingsSections.all`, avec ses propres `SettingKey`
  (`booleanSetting`, `stringSetting`…). Message d'une section : `model.showMessage(FeedbackKind.TEXT, texte)`.
- **Thème, accent, langue** : appliqués à toute la fenêtre aussitôt (`NotesWindow`) ; `--theme` force le thème (essais,
  captures). La langue change la locale par défaut de la JVM (`AppLanguage`, textes et dates) ; « Langue de la session » remet
  celle d'avant. Liste des langues générée depuis les traductions de Notes (`NotesLanguages`, par `generateArdoise`).
- Détails (tableau des options d'Android reprises ou non, choix) : `archive/app-linux-synchro/14-desktop-reglages.md`.

### Sauvegardes, imports et exports (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/backup/` et `settings/BackupSettingsSection.kt`. Les sauvegardes du PC ont **le
format de Notes Android dans les deux sens** : un ZIP (zip4j, AES avec un mot de passe) qui contient la base d'Android
`NotallyDatabase` (SQLite en clair, tables de Room version 15, identités de synchro comprises), `appearance.json` et les fichiers des
pièces jointes (`Images/`, `Files/`, `Audios/`). Réglages → Sauvegardes : « Sauvegarder maintenant… », dossier, sauvegardes
automatiques (fréquence, nombre gardé, en quittant une note), mot de passe ; Restaurer : « Restaurer une sauvegarde… » (ZIP d'Android
ou du PC, XML de Notally, base nue), « Importer des notes depuis une application externe » (Google Keep, Evernote, Quillpad, texte /
Markdown, JSON ; sur Android, ce code existe mais n'a plus d'entrée dans les réglages). « Exporter… » (TXT, MD, HTML, JSON ; pas de
PDF) dans le menu ⋮ de la sélection et de l'éditeur.

```bash
# Tests : format (base d'Android écrite et relue, anciennes bases), sauvegarde et restauration, identités, imports (fichiers des
# tests d'Android), exports, sauvegardes automatiques, écran des réglages (images Settings_backups_*), restauration et synchro
./gradlew :desktop:test --tests '*backup*' --tests '*BackupSettingsScreenTest*' --tests '*SyncSynchronisationTest*'
# Android : la sauvegarde faite par le PC est restaurée sans perte (Android → PC → Android), vérification des doublons
./gradlew testDebugUnitTest --tests '*DesktopBackupCompatibilityTest*' --tests '*ImportDuplicatesTest*'
# Refaire les deux sauvegardes de référence (commitées) après un changement du format ou du jeu de données, dans cet ordre
NOTES_RECORD_FIXTURES=1 ./gradlew :android:testDebugUnitTest --tests '*DesktopBackupCompatibilityTest*'
NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*AndroidBackupFixtureTest*'
# Essai réel Pixel 7 ↔ app PC par adb (dossiers d'essai, sans réseau) ; sans option, rien ne change sur le téléphone ;
# --reset-phone vide Notes sur le téléphone puis lui rend ses notes (ses appairages sont perdus)
scripts/backup-e2e.sh --build
scripts/backup-e2e.sh --reset-phone
# Commandes d'essai de l'app PC lancée avec un dossier d'essai (refusées sur les données de l'utilisateur)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup export /tmp/essai.zip"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup restore /tmp/essai.zip"   # restore-all : sans vérifier les doublons
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup import GOOGLE_KEEP /chemin/Takeout.zip"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup folder /tmp/sauvegardes"  # dossier existant ; puis : backup periodic | on-save
# Côté téléphone (debug) : --es do backup-export --es file x.zip [--es password …] ; backup-restore (fichiers de files/sync-debug/)
```

- **Sauvegardes d'Android** : la copie de la base mise dans une sauvegarde (`copyDatabaseForBackup`) n'a pas ce que le téléphone
  garde pour ses appareils appairés (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`) ; les identités des notes y restent.
- **Format** : `AndroidDatabase` écrit et lit la base d'Android (colonnes JSON de `Converters.kt`, `AndroidJson`). Quand Android change
  de version de base, `AndroidDatabaseTest` échoue : reporter le schéma (`android/schemas/…/<version>.json`) dans
  `AndroidDatabase.SCHEMA`, `VERSION`, `IDENTITY_HASH`, les colonnes de `insertNote` et de `toNote`, puis refaire les sauvegardes de
  référence. Noms hérités de NotallyX jamais renommés : `NotallyDatabase`, `NotallyX_Backup_<date>.zip`, `NotallyX_AutoBackup.zip`.
- **Rien en clair sur le disque** : la base d'une sauvegarde est écrite et lue dans `PrivateTemp` (mémoire de la session), les pièces
  jointes vont de leur fichier chiffré au ZIP (et retour) en flux. Le ZIP lui-même est en clair sans mot de passe (c'est ce qu'est
  une sauvegarde sans mot de passe). Le mot de passe des sauvegardes est dans `backup-password.bin` (AES-GCM, clé dérivée de la clé
  des données), jamais dans `settings.json`.
- **Restauration** (`NotesRestore`) : ajoute, ne remplace ni ne supprime jamais. Une note garde l'identité de la sauvegarde (et les
  noms de ses fichiers) si le PC ne la connaît pas (ni note, ni trace de suppression) ; sinon c'est une autre note (nouvelle
  identité, fichiers à elle). L'identité est décidée dans la transaction qui écrit : une note reçue par la synchro pendant la
  restauration n'est jamais écrasée (sous-étape 23). « Vérifier les doublons » (coché par défaut) écarte les notes déjà là, au contenu identique. Sur un PC
  synchronisé : rien n'est supprimé ni doublé sur le téléphone (`SyncSynchronisationTest`, scénario `sauvegarde` de `sync-e2e.sh`).
- **Sauvegardes automatiques** (`BackupService`, lancé par `Main.kt`, avec ou sans fenêtre) : tous les N jours un
  `NotallyX_Backup_<date>.zip` dans le dossier choisi, les plus anciens supprimés ; « en quittant une note » réécrit
  `NotallyX_AutoBackup.zip`. Réglages sous les clés d'Android (`autoBackupPeriodDays`, `maxBackups`, `backupOnSave`), dossier sous
  `desktopBackupsFolder`.
- **Code commun avec Android** : la lecture du HTML (Keep, Evernote) et la lecture / écriture du Markdown sont dans `:shared`
  (`com.klaver.notes.shared.text`), Android y passe par ses fonctions d'avant (`HtmlUtils.kt`, `MarkdownUtils.kt`). Le reste des
  imports est porté dans `backup/NotesImporter.kt` (mêmes règles, fichiers de test d'Android).
- Les tests ne lancent aucun dialogue de fichiers (`LocalFilePicker` remplacé) ; `LocalBackups` absent : section et « Exporter… » cachés.
- Détails (choix, limites) : `archive/app-linux-synchro/15-desktop-sauvegarde-import.md`.

### Rappels (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/reminders/` et `integration/DesktopNotifications.kt`. Mêmes rappels qu'Android :
menu ⋮ « Rappel… » de l'éditeur, pastille sous le titre, puce « Rappels » de l'accueil dès qu'une note a un rappel
(`Screen.Reminders` : à venir, passés, tous), rappel sur les cartes ; notifications du bureau (`org.freedesktop.Notifications`, par
`integration/dbus`) à l'heure prévue, avec ou sans fenêtre (`ReminderService`, lancé par `Main.kt` sauf `--headless` et capture).

```bash
# Tests : politique des notifications (horloge du test), écran et dialogues, notifications sur un bus privé, images Reminders_*
./gradlew :desktop:test --tests '*reminders*' --tests '*DesktopNotificationsTest*'
# Les dates des rappels sont les mêmes des deux côtés (2 000 rappels aléatoires)
./gradlew testDebugUnitTest --tests '*SharedReminderTimesTest*'
# Commandes de l'app lancée avec fenêtre ou --background (pas --headless : pas de rappels) : état (JSON : actif,
# notifications montrées, prochaine échéance), retirer les notifications
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "reminders status"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "reminders close"
```

- **Dates** : `ReminderTimes` de `:shared` (`shared/src/jvmCommonMain/…/shared/reminder`), portage de `ModelExtensions.kt`
  d'Android, qu'Android garde : changer les deux ensemble (`SharedReminderTimesTest`).
- **Politique** (`ReminderAlarms`) : chaque appareil notifie les siens (réglage « Notifier sur cet ordinateur »,
  `desktopReminderNotifications`, activé par défaut) ; une occurrence n'est notifiée qu'une fois ; une occurrence manquée app
  arrêtée est notifiée au lancement si elle a moins d'un jour (« Rappel manqué ») ; un rappel déjà passé quand le PC l'apprend
  n'est jamais notifié ; seules les notes du dossier Notes notifient ; une notification que le bureau ne peut pas montrer est
  retentée. `reminders.properties` du dossier de données garde jusqu'où l'app a regardé.
- **Note masquée** : notification sans rien d'elle ; le clic demande le mot de passe puis ouvre la note. Écrire des rappels ne date
  jamais la note (`MainModel.setReminders`, comme `updateReminders` d'Android).
- **Jamais de vraie notification dans un test** : faux notifieur ou `dbus-daemon` privé avec un faux serveur (`TestBus`,
  `scripts/e2e-desktop/fake_notifications.py`). L'APK installé par adb n'a ni l'autorisation des notifications ni celle de l'alarme
  exacte : le téléphone ne notifie pas un rappel créé par adb sans elles.
- Détails (politique, choix, limites) : `archive/app-linux-synchro/17-rappels.md`.

### Bureau et paquet (desktop)

`desktop/src/main/kotlin/com/klaver/notes/desktop/integration/`. L'app vit dans la **barre système** (icône `StatusNotifierItem`
par D-Bus, menu `com.canonical.dbusmenu` : ouvrir, nouvelle note, état de la synchro par appareil, quitter) ; **fermer la fenêtre
la laisse en fond** (synchro, sauvegardes et rappels compris) tant que l'icône est affichée et que le réglage « Continuer après la
fermeture de la fenêtre » est actif ; **une seule app par dossier de données** (un second lancement montre la fenêtre de la première
par `control.sock`, puis s'arrête). Ctrl+Q ou « Quitter Notes » arrêtent tout.

```bash
# Démarrer dans la barre système, sans fenêtre (ce que fait le démarrage avec la session) ; dossier et config d'essai
XDG_CONFIG_HOME=/tmp/notes-config desktop/build/launcher/notes-desktop --background --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window status"          # {"window":…,"tray":…}
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window show-unfocused"  # essais : sans prendre le clavier
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window close"           # comme le bouton de fermeture
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control quit                     # comme « Quitter Notes »
# Synchro de bout en bout avec l'app restée en fond, fenêtre fermée
scripts/sync-e2e.sh --usb --window
# Tests : D-Bus (bus privé dbus-daemon, jamais celui de la session), icône et menu, réglages, instance unique
./gradlew :desktop:test --tests '*integration*' --tests '*SingleInstanceTest*' --tests '*DesktopIntegrationSettingsTest*'
# Paquet Debian (construit, jamais installé par un agent) : desktop/build/package/notes-desktop_<version>_amd64.deb
./gradlew :desktop:packageDebian
```

- **Icône sur le bureau de l'utilisateur** : une app lancée avec fenêtre ou `--background` publie son icône sur le bus D-Bus de la
  session ; les essais automatiques passent par `--headless` ou par un bus privé (`dbus-daemon`, comme
  `scripts/sync-e2e.sh --window`).
- **D-Bus** : `integration/dbus/` (format, connexion qui appelle et exporte des objets, sans bibliothèque) ; le `SessionBus` de
  `data/` (portefeuille) reste à part. Les tests lancent leur propre `dbus-daemon` (`TestBus`, sans les dossiers de services du
  système) : jamais d'icône de test sur le bureau.
- **Fenêtre** : `Main.kt` (`runDesktop`) ouvre une fenêtre par `application {}` et la rouvre à chaque demande (`AppWindows`,
  `AppRequest` : barre système, second lancement, `--new-note`, clic sur la notification d'un rappel) ; le verrou est gardé d'une
  fenêtre à l'autre, une fenêtre fermée compte comme réduite (`lock.onWindowMinimized(true)`). Classe X11 des fenêtres
  `com.klaver.notes` (`--add-opens java.desktop/sun.awt.X11`, dans `run`, `launcher`, `captureWindow` et le paquet) : la barre des
  tâches de Plasma la relie à l'entrée du menu.
- **Réglages** : section « Bureau » (`settings/DesktopIntegrationSettingsSection.kt`) : `desktopRunInBackground` (exporté avec les
  autres), « Lancer avec la session » (copie de l'entrée du paquet dans `$XDG_CONFIG_HOME/autostart`, seulement pour l'app installée
  ; `:desktop:test` fixe `XDG_CONFIG_HOME` sur `desktop/build/tmp/test-config`). **Jamais rien dans `~/.config/autostart` ou
  `~/.local/share/applications` pendant les essais** : `XDG_CONFIG_HOME` d'essai.
- **Icône** : `files/com.klaver.notes.svg`, générée par `generateArdoise` depuis l'icône de lancement ronde d'Android
  (`AppIconGenerator`) ; dessinée par Skia pour la fenêtre et la barre système (`AppIcon`).
- **Paquet** : `.deb` (dépend de `ffmpeg`, `polkitd` ; recommande `kdialog | zenity`, un agent polkit) : `/usr/lib/notes-desktop`
  (lanceur natif de jpackage, JVM réduite par jlink, jars, `libsqlitejdbc.so` hors du jar), `/usr/bin/notes-desktop`, entrée
  `com.klaver.notes.desktop`, icône, action polkit, entrée de démarrage avec la session. Version = `app.versionName` d'Android. Il
  faut un JDK avec jlink, ses jmods et jpackage (pas le JBR d'Android Studio) : le JBR 21 de `mise`
  (`mise install java@jetbrains-21.0.11-b1163.125`, trouvé seul), ou `-Pnotes.packageJdk=<dossier>` / `NOTES_PACKAGE_JDK`.
- **Démarrage avec la session** (`--background`) : si le portefeuille du bureau ne répond pas encore, l'app réessaie pendant 15 min
  (sauf refus de l'utilisateur) au lieu de s'arrêter avec le code 5.
- Détails (choix, contenu du paquet, limites) : `archive/app-linux-synchro/16-desktop-integration-paquet.md` ; Plasma figé pendant un
  essai (défaut de Plasma, témoin `busctl --user call org.kde.plasmashell /PlasmaShell org.freedesktop.DBus.Peer Ping`) :
  `archive/app-linux-synchro/17b-enquete-plasma-barre-systeme.md`.

## Documentation

Site Docusaurus dans `documentation/` (en anglais) : guide de l'app Android, et de l'app Linux dans `docs/linux-app/`
(installation, appairage et synchro, utilisation, notes masquées, sauvegardes, rappels, dépannage). `README.md` et
`Privacy-Policy.md` à la racine. Node par nvm (`~/.nvm`).

```bash
# Vérifier le site : un lien cassé fait échouer le build ; un lien Markdown ou une ancre cassés ne donnent qu'un
# avertissement (à lire dans la sortie). Build seulement : pas de serveur (npm start, serve)
# NO_UPDATE_NOTIFIER=1 : sans elle, l'avertisseur de mise à jour de Docusaurus appelle « yarn --version » (yarn absent) et le
# build échoue
cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build   # npm ci réécrit yarn.lock : git checkout -- yarn.lock ensuite
```
