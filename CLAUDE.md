# CLAUDE.md

Voir aussi `AGENTS.md` pour les conventions du projet, et **`CLAUDE.local.md`** (non suivi par git, à la racine) : numéros de série
des téléphones (`PIXEL7_SERIAL`, `PIXEL9A_SERIAL`), chemin du JBR et autres valeurs propres à la machine, qui ne vont jamais dans le
dépôt.

Ce fichier ne tient que ce qui sert **à chaque session** : règles impératives, dépôt, commandes courantes. Le détail de chaque
sujet est dans `docs/agent/` : **lire la page du sujet avant d'y toucher** (table « Où lire quoi » en fin de fichier), pas avant.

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

## Après une modification : donner la commande de test

À la fin de toute modification, le rapport donne à l'utilisateur les commandes prêtes à copier, sans qu'il ait à les demander :

- **pour essayer à la main** : app PC lancée sur un dossier d'essai neuf (`export JAVA_HOME=…` compris, par exemple
  `./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-<sujet> --trial --sample-data"`), ou installation sur le Pixel 7
  (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), avec la commande pour effacer le dossier d'essai ensuite ;
- **pour relancer les tests** ajoutés ou touchés (`--tests '*NomDuTest*'`, et la vérification des images Roborazzi s'il y en a).

Une fois que l'utilisateur a validé ou demandé le commit, et si le build est stable (compilation et tests du ou des modules touchés
au vert), lui **proposer d'installer la dernière version** de l'app concernée :

- app PC : `scripts/install-desktop-deb.sh` (construit le `.deb`, ferme l'app, l'installe avec `sudo apt`, puis la relance comme
  elle était) ; à lancer **par l'utilisateur** (`! scripts/install-desktop-deb.sh`), jamais par l'agent ;
- app Android : `installDebug` sur le téléphone choisi, avec son accord pour le Pixel 9a (`adb -s`, jamais sans série).

## Dépôt

Quatre modules Gradle : `:android` (app Android, `android/`), `:shared` (Kotlin Multiplatform, cibles Android et JVM, code commun aux
deux apps, `shared/`), `:desktop` (app Linux, Compose Desktop, dépend de `:shared`, `desktop/`) et `:scan-core` (traitement d'images
des documents, JVM pur sur OpenCV, commun aux deux apps, `scan-core/`). Les tâches sans préfixe
(`ktfmtCheck`, `ktfmtFormat`…) s'appliquent à tous les modules ; `assembleDebug`, `testDebugUnitTest`, etc. ne concernent que
`:android`. Le build inclut Commons (`../commons`, build composite). Conventions et carte du dépôt : `AGENTS.md`.

- **App Linux et synchro** : spec `archive/app-linux-synchro.md`, détails de chaque partie (protocole, choix, limites, listes de
  vérification) dans `archive/app-linux-synchro/<NN>-*.md`, cités dans les pages de `docs/agent/`.
- **Scripts d'essai** : `scripts/` (`sync-e2e.sh`, `backup-e2e.sh`, `e2e-desktop/`) ; `scripts/*.sh` est ignoré par `.gitignore`,
  un nouveau script s'ajoute avec `git add -f`.
- **Téléphones** : essais et tests instrumentés sur le **Pixel 7 seulement** (`ANDROID_SERIAL=$PIXEL7_SERIAL`, toujours vérifier
  `adb devices -l`, `adb -s`) ; jamais le Pixel 9a (`installDebug` sans série installe sur tous les téléphones branchés). Les
  numéros de série sont dans `CLAUDE.local.md` (variables `PIXEL7_SERIAL`, `PIXEL9A_SERIAL`, lues aussi par `scripts/*-e2e.sh`) :
  jamais de numéro de série, de nom de réseau Wi-Fi, d'adresse IP réelle ni de chiffre tiré des vraies données dans un fichier suivi.
- **Documentation utilisateur** : site Docusaurus dans `documentation/` (page [documentation-site](docs/agent/documentation-site.md)).
- **Nouveau design de l'app PC** (menu à gauche, colonne, éditeur à onglets, chantier clos le 17/11/2026) : historique dans `archive/design/app-linux/`
  (`implementation.md`, une page par sous-étape avec ses notes et choix, `maquette.html`).

## Règles impératives (toujours valables)

- **Compilation** : `export JAVA_HOME=~/android-studio/jbr` (voir `CLAUDE.local.md` ; le JDK 25 système n'a pas de compilateur Java utilisable
  par Gradle). Pas de flavor `foss` : `assembleDebug`, `installDebug`, etc. (pas `assembleFossDebug`).
- **App Linux, essais** : toujours un dossier de données isolé et marqué (`--data-dir /tmp/notes-essai --trial`), jamais le vrai
  dossier de l'utilisateur (`~/.local/share/com.klaver.notes`) ; refermer la fenêtre ensuite. Une seule app par dossier de données.
- **Jamais sans l'accord de l'utilisateur** : `--key-store wallet` (son gestionnaire de mots de passe) ; un autre port que
  47231/tcp ; installer le paquet `.deb` ; installer l'action polkit (`sudo`, jamais par un agent) ; rien dans
  `~/.config/autostart` ou `~/.local/share/applications` (utiliser un `XDG_CONFIG_HOME` d'essai).
- **Jamais dans un test ni un essai** : le vrai mot de passe de session (`pkcheck --allow-user-interaction`), le micro et les
  haut-parleurs, les vraies notifications, les dialogues de fichiers ou d'applications, le presse-papiers ou le navigateur de la
  session, le bus D-Bus de la session : utiliser les faux des tests (voir les pages concernées).
- **Captures de l'app PC** : seulement `:desktop:captureWindow` / `--capture` ou les tests Roborazzi, jamais un outil de capture du
  système (`spectacle`, `grim`, `import`…).
- **Ardoise sur le PC** : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/` ; un texte propre au
  PC va aussi dans `android/src/main/res/values*/strings.xml` (clés `desktop_*`). Détail : [desktop-regles](docs/agent/desktop-regles.md).
- **Préférences de la session sur le PC** : l'app PC suit les préférences de l'utilisateur (dates, heures 12/24 h, premier jour de
  la semaine, nombres), pas la langue de l'app, qui ne donne que les mots. Toute date, heure ou nombre affiché passe par
  `integration/SystemFormats` (`dateFormat`, `timeFormat`, `dateTimeFormat`, `percent`, `calendarLocale`), jamais par
  `DateFormat.get*Instance` / `DateTimeFormatter.ofLocalized*` / `NumberFormat.get*Instance` (`SystemFormatsUsageTest`). Une
  nouvelle préférence du système (tri, unités…) se lit au même endroit. Détail : [desktop-regles](docs/agent/desktop-regles.md).
- **Base et écritures du PC** : jamais de SQL hors de `NotesWriter` ; ne jamais répondre `UNPAIRED` sans avoir pu lire
  `devices.json` ; deux notes ne partagent jamais une révision. Détail : [desktop-donnees](docs/agent/desktop-donnees.md),
  [synchronisation](docs/agent/synchronisation.md).
- **Listes** : un changement de comportement se fait des deux côtés (Android `ListManager`, PC `editor/list/`), test compris.

## Commandes courantes

```bash
# Android : compiler, installer (Pixel 7 seulement : ANDROID_SERIAL=$PIXEL7_SERIAL), tests, formatage
./gradlew assembleDebug
./gradlew installDebug
./gradlew testDebugUnitTest
./gradlew recordRoborazziDebug   # enregistrer les références Roborazzi
./gradlew verifyRoborazziDebug   # vérifier
./gradlew ktfmtFormat            # et ktfmtCheck
./gradlew kspDebugKotlin         # régénérer les schémas Room (après migration)

# PC et module commun
./gradlew :desktop:classes :shared:assemble
./gradlew :shared:allTests :scan-core:test :desktop:test   # allTests ne prend pas --tests
./gradlew :desktop:verifyRoborazziJvm           # (recordRoborazziJvm : enregistrer)
./gradlew :desktop:launcher && desktop/build/launcher/notes-desktop --help

# Images du README (Android et PC, cadre du PC compris) : enregistrer, ou contrôler (docs/agent/documentation-site.md)
./gradlew updatePublishedScreenshots             # checkPublishedScreenshots : contrôler

# Tout vérifier (Android, :shared, :scan-core, :desktop), environ 13 min. Les tests de :shared passent après ceux des apps
# (shared/build.gradle.kts) : TransportReview22Test occupe tous les processeurs une demi-minute
./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :scan-core:test :desktop:test \
  :desktop:verifyRoborazziJvm :desktop:check --continue
```

Hook pre-commit (`.scripts/pre-commit`) : formate les `.kt` indexés des quatre modules. Lancer le PC avec une fenêtre, en mode sans
fenêtre, les captures, Ardoise : [desktop-commandes](docs/agent/desktop-commandes.md).

## Où lire quoi

Pages dans `docs/agent/` (en français, chemins relatifs à la racine du dépôt). Les titres reprennent les anciennes sections de ce
fichier : une référence « `CLAUDE.md`, section X » des documents de `archive/` se retrouve ici.

| Si tu touches à…                                                                                   | Lire                                                                                             |
| -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| Tests instrumentés Android (`android/src/androidTest`, `connectedDebugAndroidTest`, Pixel 7)        | [android-tests-instrumentes](docs/agent/android-tests-instrumentes.md)                           |
| Éditeur de listes Android (`EditListActivity`, liste qui recycle ses lignes, glisser, sondes)        | [android-editeur-listes](docs/agent/android-editeur-listes.md)                                   |
| Lancer, compiler, capturer l'app PC ; Ardoise générée ; options de lancement                       | [desktop-commandes](docs/agent/desktop-commandes.md)                                             |
| Règles et repères du PC : dossier d'essai, clé, codes de sortie, journal, Wayland, échelle, Ardoise, formats de la session (dates, heures, nombres) | [desktop-regles](docs/agent/desktop-regles.md) |
| Base du PC (`NotesStorage`, `NotesWriter`), fichiers du dossier de données, clé, schéma            | [desktop-donnees](docs/agent/desktop-donnees.md)                                                 |
| Appairage, transport, mDNS, pare-feu, `SyncDebugReceiver`, permissions réseau                      | [appairage-transport](docs/agent/appairage-transport.md)                                         |
| Moteur de synchro, `SyncSession`, révisions, fusion, appareil oublié, limites connues, `sync-e2e.sh` | [synchronisation](docs/agent/synchronisation.md)                                              |
| Cadre du PC : menu de gauche, colonne des notes, cartes, raccourcis, mise à jour en direct         | [desktop-ecran-principal](docs/agent/desktop-ecran-principal.md)                                 |
| Éditeur de texte du PC (onglets, barre d'outils, enregistrement, raccourcis, synchro de la note)   | [desktop-editeur](docs/agent/desktop-editeur.md)                                                 |
| Éditeur de listes du PC (portage de `ListManager`, clavier, glisser)                               | [desktop-editeur-listes](docs/agent/desktop-editeur-listes.md)                                   |
| Pièces jointes du PC (images, fichiers, son, `PrivateTemp`)                                        | [desktop-pieces-jointes](docs/agent/desktop-pieces-jointes.md)                                   |
| Notes masquées, verrouillage de l'app, polkit                                                      | [desktop-notes-masquees-verrouillage](docs/agent/desktop-notes-masquees-verrouillage.md)         |
| Réglages du PC (`SettingsStore`, `AppSettings`, sections, thème, langue)                           | [desktop-reglages](docs/agent/desktop-reglages.md)                                               |
| Sauvegardes, restauration, imports, exports (format d'Android, `backup-e2e.sh`)                    | [desktop-sauvegardes](docs/agent/desktop-sauvegardes.md)                                         |
| Rappels et notifications du bureau                                                                 | [desktop-rappels](docs/agent/desktop-rappels.md)                                                 |
| Barre système, instance unique, fenêtre, autostart, paquet `.deb`, D-Bus                           | [desktop-bureau-paquet](docs/agent/desktop-bureau-paquet.md)                                     |
| Documents et scan (chantier clos le 2026-12-10, historique dans `archive/document-scanning/`) : type `DOCUMENT`, modèle des pages (`NotePage`, `DocumentPages`, `PageTexts`), `:scan-core`, build (Compose, FairScan, modèle et langues OCR, `arm64-v8a`), écrans d'Android (onglet, éditeur, caméra, recadrage, OCR, imports, export, langues), PDF commun, synchro, sauvegardes, PC (colonne, import, visionneuse, export, retravail), crédits de FairScan | [documents-scan](docs/agent/documents-scan.md) |
| Site Docusaurus, `README.md`, `Privacy-Policy.md`                                                  | [documentation-site](docs/agent/documentation-site.md)                                           |

Une page qui devient fausse après un changement du code se corrige dans le même commit. Une nouvelle page s'ajoute à cette table.
