# Rapport de revue finale : app Linux synchronisée avec Notes

> Sous-étape [20](20-revue-finale.md) de [app-linux-synchro](../app-linux-synchro.md). Revue **sans contexte** des sous-étapes 01 à
> 19 et des ajoutées 02b, 07b, 08b, 16b, 17b à 17f.

## En-tête

| | |
| --- | --- |
| Commit vérifié | `cb92d6ff` (`main`), chantier depuis `280c83d5` (66 commits, ~1 180 fichiers) |
| Date | 2026-11-13, 12:40 à 13:30 |
| Revue par | sous-agent `opus` / `high`, sans le contexte des autres sous-agents |
| Méthode | lecture de `CLAUDE.md`, `AGENTS.md`, de la spec et de chaque fichier de sous-étape (consignes, conditions de succès, questions, choix à vérifier ; notes survolées) ; lecture ciblée du code à risque (transport et appairage, `ControlSocket`, clé et stockage du PC, notes masquées, migrations Room, `AndroidSyncStore`, récepteur de debug, pièces jointes reçues, manifeste) ; commandes relancées (tableau ci-dessous) ; deux anomalies reproduites par un essai (dossier d'essai du PC, Pixel 7) ; suite de bout en bout rejouée sur le Pixel 7. Aucun code corrigé. |

## Synthèse

Le travail est solide et cohérent avec la spec. La suite complète (Android, `:shared`, `:desktop`, images) passe **du premier coup**
(795 + 210 + 210 + 706 tests, 0 échec, 13 min 25 s) et la suite de bout en bout rejouée sur le Pixel 7 passe entièrement (102
vérifications, 0 échec), comme à la 18. Le transport est bien conçu : TLS 1.3 avec clé par appareil, appairage par engagement puis révélation (le code à six chiffres ne
peut pas être choisi par un tiers), refus des appareils inconnus avant toute donnée, limite de 64 Kio par message tant que l'autre
n'est pas reconnu. Les migrations Android 13 → 14 → 15 n'ajoutent que des tables, les identifiants hérités de NotallyX sont intacts,
les noms de fichiers reçus d'un autre appareil sont filtrés des deux côtés, les notes masquées ne sont lues sur le PC qu'une fois
déverrouillées, le mot de passe de session n'est jamais vu (polkit `auth_self`, sujet `pid,start-time,uid`).

Deux trous de sécurité sont à corriger **avant** d'installer la nouvelle version sur le Pixel 9a ou de se servir de l'app PC sur les
vraies données :

1. le récepteur de debug d'Android est ouvert à toutes les apps du téléphone (appairage forcé vers une adresse quelconque, suppression
   de notes, chemins `../`) : or, d'après les habitudes notées, c'est le build **debug** qui va sur le téléphone personnel ;
2. les commandes `--control` du PC `data dump`, `pairing open` et `pairing accept` marchent sur le vrai dossier de données, app
   verrouillée ou non : elles contournent le mot de passe des notes masquées et la règle « appairage seulement écran Appareils
   ouvert ».

Le reste est de l'ordre de la remarque. Les points ouverts connus (HiDPI, KDE Wallet réel, vrai micro, restauration Android qui
renomme les pièces jointes, affichage par Plasma) restent ouverts et sont repris plus bas.

## Vérifications relancées

| # | Vérification | Résultat |
| --- | --- | --- |
| 1 | `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue` (critères d'acceptation, 01 à 19) | **Vert du premier coup**, 13 min 25 s : Android 795 tests, `:shared` 210 JVM + 210 Android, `:desktop` 706, 0 échec ; images Android et PC identiques ; `checkArdoiseSources` vert. Aucun test sensible au temps n'a échoué sur ce passage. |
| 2 | Tests sensibles au temps relancés seuls, 3 fois chacun (`--rerun`) : `:shared:jvmTest *TransportTest*` ; `:desktop:test *HiddenNotesModelTest* *BackupSettingsScreenTest* *MainModelTest*` ; `:android:testDebugUnitTest *DevicesViewModelTest* *EditListCheckedSubtasksTest*` | 9 passages, tous verts (machine au repos) ; ils restent fragiles sous charge (anomalie 3) |
| 3 | `scripts/sync-e2e.sh --build --usb --window` (Pixel 7, suite complète de la 18) | **102 vérifications, 0 échec** (détail plus bas) |
| 4 | 01 : `git grep -nE '(^\|[^a-z])app/(src\|schemas\|build)\|:app:'` ; `git log --follow android/src/main/AndroidManifest.xml` | Textes historiques seulement (fichiers de sous-étapes, un lien amont) ; 50 commits d'historique suivis |
| 5 | Identifiants NotallyX (`NotallyDatabase`, alias Keystore, noms des tâches WorkManager, `NotallyX_*`) | Intacts (Android et PC) ; aucune ligne `notallyx`/`philkes` retirée du code Android |
| 6 | Migrations Room 14 et 15 (`NotesDatabase.kt:616-634`, `SyncTracking.kt`) | `CREATE TABLE IF NOT EXISTS` et triggers seulement ; pas de `fallbackToDestructiveMigration` |
| 7 | Permissions Android (manifeste `main`) | `INTERNET`, `ACCESS_LOCAL_NETWORK`, `ACCESS_NETWORK_STATE` ajoutées, justifiées ; aucun service au premier plan pour la synchro (`setExpedited` sur API ≥ 36 : sans notification) |
| 8 | Manifeste `debug` | **`SyncDebugReceiver` exporté sans permission** (anomalie 1) |
| 9 | Essai : `--control` sur un dossier que l'app prend pour le vrai (`XDG_DATA_HOME` d'essai, `--key-store file`, jeu d'essai) | `note get` refusé (code 1) ; **`data dump` accepté (code 0, 4 notes masquées en clair)** ; **`pairing open` accepté** (anomalie 2). Dossier d'essai supprimé ensuite |
| 10 | Essai sur le Pixel 7 : `backup-export` du récepteur avec `file=../revue20-traversal.zip` | **Fichier écrit dans `files/`, hors de `files/sync-debug/`** (anomalie 1) ; supprimé ensuite |
| 11 | Hors du dépôt : `~/.local/share/com.klaver.notes`, `~/.config/autostart`, `~/.local/share/applications`, action polkit, paquet installé | Rien (aucun essai n'a touché aux données ni au bureau de l'utilisateur) |
| 12 | « Outils installés sur le laptop » | JBR 21 de `mise` présent (`mise ls java`), `documentation/node_modules` présent : le tableau est exact |
| 13 | `notes-desktop --help` | Incomplet (anomalie 4) |
| 14 | Choix à vérifier : valeurs citées (`SAVE_DELAY_MILLIS` 1 s, `HIDDEN_NOTES_IDLE_MILLIS` 2 min, `retryMaxMillis` 2 min, `graceMillis` 8 s, `idleMillis` 45 s, `pairingMillis` 2 min, `CATCH_UP_MILLIS` 1 jour, `UPDATE_INTERVAL_MILLIS` 1 s, attente du portefeuille 15 min, `UNUSED_AFTER_MILLIS` 1 jour, `IMAGE_HEIGHT` 320dp, `BIT_RATE` 64 kb/s, `CARD_MIN_WIDTH` 240dp, `KEEP_BOTH` des deux côtés) | Conformes au code |
| 15 | Site Docusaurus (`npm run build`) | Construit sans lien cassé avec `NO_UPDATE_NOTIFIER=1` ; échoue sans (remarque 9). Détail plus bas |
| 16 | Paquet `.deb` (`:desktop:packageDebian`, contenu, dépendances) | Construit, conforme à la 16. Détail plus bas |
| 17 | Code : textes en dur (PC), valeurs de tokens recopiées, dépendances | Textes en dur seulement dans le jeu d'essai et l'aide `--help` ; une couleur locale (`ImageViewer.kt:156`) ; dépendances ajoutées justifiées (`sqlite-jdbc` chiffré, zip4j, Compose, Material 3, ressources Compose) |

Non relancé : tests instrumentés Android (16b, ~8 min, désinstallent l'app du Pixel 7) ; `scripts/backup-e2e.sh` (15) ; essai en
Wi-Fi (la suite par le câble couvre le code ; le réseau a été mesuré par la 18) ; captures de fenêtre (aucune nécessaire pour la revue).

### Bout en bout (tâche 4)

`ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` (Pixel 7 seul branché, build de `cb92d6ff` installé
par-dessus, app PC en fond fenêtre fermée sur un bus D-Bus privé, 22 scénarios) : **102 vérifications réussies, 0 en échec**, code 0.
Le téléphone a gardé ses 7 notes et ses appairages. Seule mention « attendu » : la tâche de fond n'envoie pas la modification faite
app fermée, le Pixel 7 étant sur un Wi-Fi mesuré (partage de connexion) ; elle part à l'ouverture, comme prévu par la 18. Même résultat que la 18
(102/102).

### Documentation (tâche 5)

- `npm run build` dans `documentation/` : **échoue ici** sur `yarn --version` (l'avertisseur de mise à jour de Docusaurus cherche
  `yarn`, absent de ce Node 24) ; avec `NO_UPDATE_NOTIFIER=1 npm run build` : construit, aucun lien ni ancre cassés (seul
  avertissement : option `onBrokenMarkdownLinks` dépréciée). La commande de `CLAUDE.md` est donc fragile (remarque 9).
- Pages `linux-app/` relues en partie (appairage, oubli, dépannage) : conformes au code ; la conséquence du réappairage n'y est pas
  (anomalie 6) ; aucune mention des commandes `--control` (normal : outil d'essai).
- `CLAUDE.md` et `AGENTS.md` : cohérents avec le code relu (modules, chemins, commandes, codes de sortie, règles des essais).
- « Outils installés sur le laptop » : exact (ligne 12 ci-dessus).

### Paquet (16)

`./gradlew :desktop:packageDebian` : `desktop/build/package/notes-desktop_7.11.4_amd64.deb` (64 Mo, 150 Mo installés). Dépend de
`ffmpeg`, `polkitd` et des bibliothèques X11 / ALSA ; recommande `kdialog | zenity`, `polkit-1-auth-agent`. Contenu :
`/usr/lib/notes-desktop` (lanceur jpackage, JVM réduite, jars, `native/libsqlitejdbc.so`), `/usr/bin/notes-desktop`, entrée
`com.klaver.notes.desktop`, icône SVG, action polkit, entrée de démarrage avec la session (copiée seulement à la demande). Conforme
aux choix de la 16. Les jars en deux versions (`runtime-desktop` 1.12.1 / 1.12.2…) sont les jars de redirection de JetBrains vers
ceux d'AndroidX (quelques Ko) : pas de doublon de classes. Non installé (règle).

## Anomalies

Gravités : **bloquant** (à corriger avant l'usage réel concerné), **à corriger**, **remarque**.

Décompte : **1 bloquant** (1), **2 à corriger** (2, 3), **6 remarques** (4 à 9 ; la 9 regroupe cinq points mineurs).

### 1. Récepteur de debug d'Android ouvert à toutes les apps — bloquant (pour le Pixel 9a)

- **Où** : `android/src/debug/AndroidManifest.xml:11` (`android:exported="true"`, sans `android:permission`) ;
  `android/src/debug/java/com/klaver/notes/debug/SyncDebugReceiver.kt:318` (`pair`), `:305` (`delete`), `:332` (`unpair`),
  `:474` (`backup-restore`), `:174`, `:462`, `:476` (nom de fichier pris tel quel).
- **Constat** : n'importe quelle app installée peut envoyer l'intention `com.klaver.notes.debug.SYNC`, sans aucune permission.
  - `pair` avec `host=<adresse quelconque>` fait demander l'appairage par le téléphone **et l'accepte côté téléphone** ; aucune
    restriction au réseau local (`SyncClient.pair`). Un serveur à l'autre bout qui accepte aussi est appairé : le téléphone lui envoie
    ensuite **toutes les notes, masquées comprises**, à chaque synchro.
  - `delete`, `bin`, `unpair`, `backup-restore` : suppression de notes, oubli du PC, restauration.
  - `file` n'est pas contrôlé : `../` sort de `files/sync-debug/`. Prouvé sur le Pixel 7 (`backup-export` a écrit
    `files/revue20-traversal.zip`). `backup-export` commence par `file.delete()` : `file=../../databases/NotallyDatabase` supprimerait
    la base ; `create` avec `file=…` copie n'importe quel fichier de l'app dans une pièce jointe (donc vers le PC appairé).
- **Scénario** : le build debug est sur le Pixel 9a (mémoire « Installation automatique » : `installDebug` sur le 9a après chaque
  modification, hors de ce chantier). Une app quelconque du téléphone envoie `--es do pair --es host <son serveur>` : toutes les notes
  partent vers ce serveur, sans rien à l'écran.
- **Règle** : confidentialité des données (AGENTS.md « User privacy », intégrité des données) ; le commentaire du manifeste ne
  prévoit que adb.
- **Correctif proposé** : `android:permission="android.permission.DUMP"` sur le `<receiver>` (le shell d'adb l'a, les apps non,
  comme `ProfileInstallReceiver`) ; refuser un `file` qui contient `/` ou `..`. Test : un test Robolectric qui vérifie la permission
  dans le manifeste fusionné, un autre qui refuse `../x`.

### 2. Commandes `--control` du PC qui contournent les notes masquées et la règle d'appairage — à corriger

- **Où** : `desktop/src/main/kotlin/com/klaver/notes/desktop/sync/ControlSocket.kt:276-281` (`data dump`, `data status`),
  `:211-222` (`pairing open | accept | reject | close`), `:223` (`forget`).
- **Constat** : seules les commandes d'essai (`note`, `label`, `attachment`, `edit`, `backup`) sont refusées sur le vrai dossier de
  données (`:240`, `:271`). `data dump` sort **tout** le contenu des notes en JSON, notes masquées comprises, sans mot de passe polkit
  et que l'app soit verrouillée ou non. `pairing open` puis `pairing accept <code>` (le code est donné par `status`) appairent un
  appareil sans que l'écran « Appareils » soit ouvert ni l'app déverrouillée.
- **Preuve** : app lancée sans fenêtre sur `$XDG_DATA_HOME/com.klaver.notes` d'un dossier d'essai (donc vue comme le vrai dossier),
  clé dans un fichier : `--control "note get x"` → `error: not on the data of the user` (code 1) ; `--control "data dump"` → code 0,
  20 notes dont 4 masquées en clair (« Codes de la maison »…) ; `--control "pairing open"` → `ok`, `status` → `"pairingOpen":true`.
- **Scénario** : la session est ouverte, l'app Notes est verrouillée (ou les notes masquées fermées) ; quelqu'un au clavier tape
  `notes-desktop --control "data dump"` dans un terminal : il lit les notes masquées sans le mot de passe de session. Ou il ouvre
  l'appairage par `--control` et appaire son propre téléphone : la synchro lui envoie tout.
- **Règle** : spec « Notes masquées sur PC : déverrouillage par le mot de passe de la session » ; choix 3 de la 05 (« demandes
  d'appairage seulement écran Appareils ouvert », `pairing open` y est cité comme commande d'essai) ; le commentaire de `dumpJson`
  dit « for trials ».
- **Correctif proposé** : traiter `data dump` comme les commandes d'essai (refusé sur le vrai dossier) ; refuser `pairing open` et
  `pairing accept` sur le vrai dossier (ou tant que l'app est verrouillée) : l'appairage réel se fait dans la fenêtre. Test dans
  `ControlSocketTest` avec un `isUserDataDirectory` vrai.

### 3. Tests sensibles au temps — à corriger

- **Où** : `shared/src/jvmCommonTest/…/transport/TransportTest.kt:557` (`aChannelCutIsToldToBothEnds`),
  `android/src/test/…/viewmodel/DevicesViewModelTest.kt:286` (`forgettingADeviceTellsItSoThatItForgetsThisPhone`, boucle sur
  `System.currentTimeMillis()` avec de vrais sockets), `HiddenNotesModelTest.theirSearchFindsOnlyThem`,
  `BackupSettingsScreenTest.backUpNowThenRestoreWithItsPassword`, `MainModelTest.theNotesWithoutLabel`,
  `EditListCheckedSubtasksTest`.
- **Constat** : chacun a échoué au moins une fois dans les passages complets des 15, 17, 17e, 18 et 19, puis passé relancé seul. Ce
  passage-ci est vert du premier coup, et 3 passages de chacun, seuls, aussi (machine au repos), mais le critère « suite verte » dépend de la charge de la machine (une app PC lancée en même
  temps suffit, d'après la 19).
- **Scénario** : un passage complet rouge sans défaut de l'app ; à force, un vrai échec risque d'être pris pour un faux.
- **Correctif proposé** : attendre des conditions avec un délai large (ou l'horloge de test de `kotlinx-coroutines-test`) au lieu de
  délais courts ; pour `TransportTest`, accepter `null` ou une fermeture propre selon l'ordre de fermeture des deux bouts.

### 4. `--help` incomplet — remarque

`desktop/src/main/kotlin/com/klaver/notes/desktop/LaunchOptions.kt:70-77` : la liste des commandes `--control` oublie `window
show-unfocused | close`, `reminders status | close`, `backup …`, `attachment record-synthetic | probe` (le commentaire de
`ControlSocket` est complet). Le texte est en français en dur (sortie de terminal, pas d'interface : acceptable). Correctif :
compléter ou renvoyer à `ControlSocket`.

### 5. Liens du dépôt amont dans le site et le README — remarque

`documentation/docusaurus.config.ts:13-21, 44, 96` (`url`, `baseUrl: '/NotallyX/'`, `organizationName: 'Crustack'`, liens
« Edit » et GitHub) ; `README.md:75-85` (issues, rapports de plantage et versions bêta vers `Crustack/NotallyX`). Un utilisateur de ce
fork qui signale un bogue de la synchro ou de l'app Linux arriverait chez l'amont, qui n'a pas ce code. Correctif : URL du fork ou
retrait des liens d'édition (choix de l'utilisateur ; aucun dépôt public du fork n'est connu).

### 6. Une note supprimée pendant qu'aucun appareil n'est appairé revient au réappairage — remarque (à discuter)

`android/…/data/sync/SyncManager.kt:567-572` et `desktop/…/sync/SyncService.kt:408-418` : sans appareil appairé, toutes les traces
de suppression sont purgées (choix 11 de la 07). Scénario : oublier le PC sur le téléphone, supprimer des notes sur le téléphone,
appairer de nouveau : le PC a gardé ces notes, le téléphone n'a plus de trace, elles reviennent sur le téléphone. Rien n'est perdu
(c'est le sens prudent), mais la doc dit seulement « Forgetting a device doesn't delete any note »
(`documentation/docs/linux-app/pairing-and-sync.mdx:77`). Correctif : une phrase dans la doc, ou garder les traces quelques jours
même sans appareil.

### 7. Clé gardée dans un fichier pour toujours si le portefeuille ne répond pas au premier lancement — remarque

`desktop/src/main/kotlin/com/klaver/notes/desktop/data/KeyVault.kt:144-178` : en `auto`, si KDE Wallet n'est pas disponible
(`walletAvailable()` faux, ou erreur) au tout premier lancement sur le vrai dossier, la clé va dans `master.key` et `key.json` le
retient : elle n'ira jamais dans le portefeuille ensuite. Seul le journal le dit (`Main.kt:358`). Lié à la question ouverte de la 06
(KDE Wallet jamais essayé en vrai). Correctif : le dire dans « Avancé » des réglages, et/ou proposer de déplacer la clé dans le
portefeuille.

### 8. Dossier de données créé avec l'umask — remarque

`desktop/src/main/kotlin/com/klaver/notes/desktop/data/NotesStorage.kt:111` (`dataDir.mkdirs()`) : le dossier, `logs/`,
`key.json`, `settings.json`, `devices.json` suivent l'umask (`drwxrwxr-x` observé ici). Rien de lisible n'en sort (base et pièces
jointes chiffrées, `master.key` et `identity.p12` en `rw-------`, journaux sans contenu de note), mais un dossier `rwx------` serait
plus sûr à peu de frais.

### 9. Divers — remarques

- Miniatures déchiffrées des notes masquées gardées en mémoire après le reverrouillage (`Thumbnails`, limite connue de la 13).
- `ImageViewer.kt:156` : fond de la visionneuse en couleur locale (`0xFF101010`) plutôt qu'un token du design commun.
- Paquet : mainteneur `Notes <notes@localhost>` (`desktop/build.gradle.kts:674`), à remplacer par une vraie adresse si le paquet est
  diffusé.
- `PrivateTemp` retombe sur `<dossier de données>/tmp` (disque) sans `$XDG_RUNTIME_DIR` (`PrivateTemp.kt:58-62`) : les copies en
  clair iraient alors sur le disque ; sans effet sous Plasma.
- `CLAUDE.md` (section « Documentation ») : `npm run build` échoue sur cette machine sans `NO_UPDATE_NOTIFIER=1` (Docusaurus appelle
  `yarn --version`, absent) ; ajouter la variable à la commande, ou installer `yarn` par `corepack`.

## Avis sur les choix à vérifier

### Les plus structurants (regroupés)

| Sujet | Sous-étapes, choix | Avis |
| --- | --- | --- |
| Suivi des changements par triggers dans des tables à côté, compteur par base, identités aléatoires | 03 : 1, 2, 7, 8, 10 | **Garder.** Aucun chemin d'écriture oublié, migration sans toucher aux notes. `DatabaseConfiguration.copy` (API réservée) : garder, la compilation casserait si Room la retire. |
| Conflit de texte : les deux versions dans la note | 04 : 1 ; 07 : 1 | **Garder**, mais **à discuter** pour le titre (« A / B ») : à montrer à l'utilisateur sur un vrai conflit. |
| Suppression d'un côté, modification de l'autre : la note revient ; corbeille contre réécriture : sort de la corbeille | 04 : 2 | **Garder** (rien de perdu). |
| Éléments de liste sans identité (fusion par texte et place) | 04 : 7 | **À discuter** : source possible de doublons d'éléments après deux modifications croisées d'une même liste ; à surveiller à l'usage avant d'ajouter une identité aux éléments (changement du modèle Android). |
| Traces de suppression gardées sans limite tant qu'un appareil appairé ne les a pas, purgées sans appareil | 03 : 3 ; 07 : 3, 11 | **Garder**, documenter l'effet du réappairage (anomalie 6). |
| Le téléphone appelle, le PC écoute ; appairage par code à six chiffres confirmé des deux côtés ; demandes seulement écran « Appareils » ouvert | 05 : 1, 2, 3 | **Garder** ; **changer** l'exception de `--control` sur le vrai dossier (anomalie 2). |
| TLS 1.3 de la plateforme, sans bibliothèque ; clé du téléphone dans le Keystore ; répondeur mDNS de l'app | 05 : 4, 5, 6 | **Garder** (code relu : solide). |
| Base PC SQLCipher par `sqlite-jdbc` de willena ; clé dans KDE Wallet sinon fichier ; refus de démarrer sans clé | 06 : 1, 2, 3 | **Garder** ; **à discuter** : repli silencieux et définitif vers le fichier (anomalie 7) ; l'essai réel du portefeuille reste à faire. |
| Note tenue par l'éditeur pendant toute l'édition | 07 : 2 ; 10 : 4 | **À discuter**, plutôt **changer** côté PC : une note laissée ouverte des heures sur le PC ne reçoit rien du téléphone ; comme `EditorStore.save` fusionne déjà, ne tenir la note que tant qu'elle a des changements non enregistrés (piste de la 10) donnerait le direct sans risque d'écrasement. |
| Synchro de fond seulement en Wi-Fi non mesuré, 15 min ; tâche accélérée à la sortie ; 8 s de grâce | 07 : 0, 4, 5, 6 ; 07b : 6 | **Garder** ; savoir que sur le partage de connexion (mesuré) rien ne part app fermée. |
| Logique des listes portée et non partagée | 11 : 1 | **Garder** à court terme ; les 17c à 17f ont montré le coût (chaque correction faite deux fois). **À discuter** à long terme : un `ListManager` commun dans `:shared`. |
| Apparence : structure du téléphone gardée (titre repliable, barre du bas de l'éditeur, pas de côte à côte) | 09 : 1 ; 10 : 1, 2 | **Garder** pour la cohérence ; le côte à côte reste une évolution possible. |
| Titre des cartes et de l'éditeur en demi-gras sur le PC, normal sur le téléphone | 09 : 9 ; 10 : 14 | **À discuter** : aligner d'un côté (question de goût de l'utilisateur). |
| polkit plutôt que PAM ; reverrouillage après 2 min sans usage ; verrou de l'app désactivé par défaut | 13 : 1 à 4 | **Garder** (le mot de passe n'est jamais vu ; `auth_self` à chaque fois). |
| Réglages aux clés et au format d'Android ; seulement les options actuelles d'Android | 14 : 1, 2 | **Garder.** |
| Sauvegardes au format d'Android, restauration qui ajoute seulement, identité gardée si inconnue | 15 : 1, 3, 6, 8 | **Garder.** |
| Sauvegardes du PC avec les notes masquées, sans mot de passe par défaut | 15 : 2 | **À discuter** : sans mot de passe des sauvegardes, les notes masquées sont en clair dans le ZIP (comme sur Android) ; proposer de poser un mot de passe à l'activation des sauvegardes automatiques. |
| Imports d'autres apps offerts sur le PC, plus sur Android | 15 : 4 | **À discuter** (cohérence entre les deux apps). |
| Question de la 15 : pièces jointes en double après restauration d'un téléphone remis à neuf | 15, question 1 | **Changer** (corriger `importZip` d'Android pour garder les noms des fichiers quand l'identité est gardée, comme le PC) : défaut visible, scénario réaliste (changement de téléphone). |
| Barre système par StatusNotifierItem écrit dans l'app ; fermer la fenêtre laisse l'app en fond ; `.deb` avec JVM embarquée | 16 : 1, 2, 7, 8 | **Garder.** |
| HiDPI non traité | 02 ; 16 : 11 ; 19 : 6 | **À discuter** avec l'utilisateur (flou à ×1,15) : essai du réglage KDE « mise à l'échelle par les applications » + `sun.java2d.uiScale`. |
| Suppression automatique de la corbeille figée à « jamais » | 16b : 1 | **À discuter** (le travailleur est réparé mais ne tourne pas). |
| Rappels : chaque appareil notifie, PC coupable, rattrapage d'un jour, un seul dialogue | 17 : 1 à 3 ; 17b : 1 à 3 | **Garder.** |
| Listes 17c à 17f (sortie d'une sous-tâche, repli, tâche sous le doigt, tâche déplacée jamais sous-tâche) | 17c à 17f | **Garder** : validés par l'utilisateur sur le Pixel 7 ; les choix remplacés (17c : 5, 17d : 3 et 4) sont bien remplacés dans le code (`movedTask`). |

### Par sous-étape (le reste)

- **01** : `:android` garder ; liens `app/translations.xlsx` vers l'amont : garder ; hook : garder (étendu par la 02) ;
  `pre-commit.bat` non adapté : garder (Windows non utilisé).
- **02** : dossier `$XDG_DATA_HOME/com.klaver.notes`, noms des options, Compose 1.12.2, plugins dans le build racine, `:desktop` en
  JVM, capture par `SkiaLayer.screenshot()`, `:desktop:launcher` : garder. Thème M2 provisoire : remplacé par le design commun (08), sans objet.
- **02b** : test `hiddenNotes` réparé en fixant la vue, références réenregistrées : garder. Chevron « déplié » pendant un glisser :
  réglé par la 17e (chevron juste), sans objet.
- **03** : choix 4 (identité gardée à la restauration) garder ; 5 (étiquette recréée = nouvelle) garder ; 6 (empreintes au démarrage)
  garder ; 9 (vérification à chaque ouverture) garder ; 11 sans objet.
- **04** : 3 (base par appareil) garder ; 4 (horloges jamais décisives) garder ; 5 (étiquettes : renommée des deux côtés → premier
  nom alphabétique) à discuter, rare ; 6 (ce qui s'échange) garder ; 8 à 14 garder.
- **05** : 7 (`ACCESS_LOCAL_NETWORK` dès Android 17) garder ; 8 (appareil oublié retiré seul) garder ; 9 à 23 garder ; 14 (textes
  PC provisoires) et 18 (écho) remplacés par 08b et 07, sans objet. Les constats « appuis fantômes » et « permission Réseau coupée
  après mise à jour » restent à transmettre pour le Pixel 9a.
- **06** : 4 à 17 garder ; 14 : changer pour `data dump` (anomalie 2).
- **07** : 7 à 17 garder.
- **07b** : 1 à 6 garder (3 et 4 étaient des actions ponctuelles sur le Pixel 7).
- **08** : génération à chaque compilation, générateur en jeu de sources, Material 3, accent Menthe, écarts du générateur, chaînes,
  composants repris, `ArdoiseCard(selected)`, dialogue, grande barre, `checkArdoiseSources` dans `check` : garder. Module KMP
  « Compose commun » dans Commons : à discuter à long terme.
- **08b** : 1 à 6 garder.
- **09** : 2 (grille par défaut) garder ; 3, 4 garder ; 5 à 16 garder ; 6 (Appareils dans ⋮) remplacé par la 14.
- **10** : 3 (pas de bouton lecture / édition) garder ; 5 (dates de l'éditeur d'Android) garder ; 6 (note vidée supprimée) garder ;
  7 (1 s) garder ; 8 à 19 garder ; 11 (`example.com` seul non reconnu) et 12 (« Supprimer le lien » garde le gras) : petits écarts à
  Android, à aligner un jour.
- **11** : 2 à 11 garder.
- **12** : 1 à 4 garder ; 5 à 18 garder ; 10 (fichier retiré supprimé après un jour) garder.
- **13** : 5 à 12 garder.
- **14** : 3 à 14 garder.
- **15** : 5 (pas de PDF) garder ; 7 (correction Android des doublons de listes) garder ; 9 à 18 garder.
- **16** : 3 à 6, 9, 10, 12 garder ; mainteneur du paquet : changer si diffusé (remarque 9).
- **16b** : 2 et 3 (tests alignés sur le comportement actuel) garder.
- **17** : 4 à 13 garder.
- **17b** : 4 (réinscription bloquante non corrigée) à corriger un jour, sans effet constaté ; 5 (`IconName` vide) petit plus à
  faire quand le paquet est installé.
- **18** : 1 à 10 garder. À rendre au Pixel 7 si l'utilisateur le veut : connexion automatique au partage de connexion, autorisation des
  alarmes exactes.
- **19** : 1 à 4, 6 à 8 garder ; 5 (liens amont) : changer, voir anomalie 5.

## Points ouverts connus (repris, non vérifiés ici)

- **HiDPI** (02, 16) : rendu un peu flou sous XWayland à ×1,15.
- **KDE Wallet réel** (06) : jamais essayé ; lié à l'anomalie 7.
- **Vrai micro** (12) : jamais essayé.
- **Restauration Android qui renomme les pièces jointes** (15) : doublons d'images ou de fichiers après la restauration d'un
  téléphone remis à neuf puis réappairé.
- **Plasma** (17, 17b) : affichage réel de la notification et de l'icône de la barre système par Plasma, à constater par
  l'utilisateur ; la commande `gdb` au prochain blocage.
- **Pixel 9a** (base 13 → 15) : jamais passé ; à faire après l'anomalie 1.
- Listes de vérification à la main des 09 à 14, 16, 17, 17b et la liste finale de la 18 (52 points).

## Ce qui n'a pas été vérifié par cette revue

- Le moteur de synchro (`SyncSession`, fusion) n'a pas été relu ligne à ligne : la revue s'appuie sur ses tests (simulations des 04
  et 07, relancées dans le passage complet) et sur la suite de bout en bout.
- L'éditeur de listes Android et son portage PC (17c à 17f) : relus seulement par leurs tests et les validations de l'utilisateur.
- L'apparence des écrans du PC face au téléphone : seulement par les images de référence vérifiées (aucune capture regardée).
- Tests instrumentés Android, `backup-e2e.sh`, essai en Wi-Fi, essais demandant le vrai bureau (barre système, notification,
  polkit, portefeuille, micro, démarrage avec la session, paquet installé).
