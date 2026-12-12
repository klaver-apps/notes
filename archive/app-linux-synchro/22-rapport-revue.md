# Rapport de la deuxième revue : synchro et bases ligne à ligne

> Sous-étape [22](22-revue-2.md) de [app-linux-synchro](../app-linux-synchro.md). Revue **sans contexte**, après les corrections
> de la [21](21-corrections-revue.md). Premier rapport : [20-rapport-revue.md](20-rapport-revue.md).

## En-tête

| | |
| --- | --- |
| Commit vérifié | `68d55bd9` (`main`) ; code de l'app identique à `24252b7a` (fin de la 21) |
| Date | 2026-11-13 |
| Revue par | sous-agent `fable` / `high`, sans le contexte des autres sous-agents |
| Méthode | lecture de `CLAUDE.md`, `AGENTS.md`, de la spec, des fichiers 20, 20-rapport et 21 ; lecture **ligne à ligne** de la synchro et des bases (liste dans « Ce qui a été lu ») ; pour chaque doute, un test ou une simulation qui échoue sur le code actuel ; diff de la 21 relu en entier ; tests fragiles relancés sous charge ; commandes des conditions de succès relancées. Aucun code de l'app modifié. |

## Synthèse

Le moteur est bien construit et ses choix prudents tiennent à la lecture : rien n'est accusé avant d'être écrit, une session coupée
reprend sans doublon, les écritures sont des transactions, les migrations n'ajoutent que des tables, le transport refuse tout
appareil non appairé avant la moindre donnée. La suite complète passe deux fois de suite et le bout en bout passe en entier.

La lecture ligne à ligne trouve pourtant **trois chemins où du contenu est perdu sans rien dire**, tous hors de ce que les
simulations parcourent, et tous **prouvés par un test qui échoue** :

1. une ancienne copie de la base remise en place (ou une base refaite), puis une modification avant la synchro suivante : la
   modification est écrasée par la version de l'autre appareil ;
2. une note reçue pendant que son éditeur s'ouvre sur le téléphone : l'éditeur a lu l'ancienne version, l'enregistre en entier,
   et ce que l'autre appareil avait écrit est perdu des deux côtés. C'est le cas d'usage principal (la même note modifiée tour à
   tour sur le PC et sur le téléphone), dans une fenêtre courte ;
3. une note reçue par la synchro pendant qu'une sauvegarde est restaurée sur le PC : elle est écrasée par sa version de la
   sauvegarde, sur les deux appareils.

Les **tests fragiles** signalés par la 21 ont une cause établie : **deux vraies courses du transport** (un appairage accepté des
deux côtés qui finit « échec » sur l'un ; un canal ouvert par un serveur déjà arrêté), reproduites à volonté sous charge, et deux
défauts mineurs autour de « Oublier ». Aucune ne perd de note.

Les **10 points de la 21** sont corrigés dans le code, sauf le point 9 en partie (images des notes masquées encore gardées en
mémoire dans deux cas) et le point 3 en partie (les causes ci-dessus). Les changements de comportement de la 21 sont sûrs ; deux
ont un revers à connaître (ce qui est gardé pour un appareil oublié n'est plus jamais effacé ; la clé déplacée dans le
portefeuille l'est sans retour).

Décompte : **0 bloquant**, **7 à corriger** (1 à 3 : pertes de contenu ; 4 à 7 : courses et tests fragiles), **5 remarques**
(8 à 12, la 12 regroupe des points mineurs).

## Ce qui a été lu

Ligne à ligne : `SyncSession`, `SyncStore`, `MemorySyncStore`, `SyncRunner` ; `NoteMerge` (`mergeNote`), `LabelMerge` ;
`SyncFormat` ; transport (`SyncServer`, `SyncClient`, `PairingSession`, `SyncConnection`, `TlsChannel`, `ControlChannel`,
`TransportProtocol`, `PairedDevices`) ; Android : `SyncManager`, `SyncWorker`, `AndroidSyncStore`, `SyncDao`, `SyncTracking`
(triggers), `SyncEntities`, `SharedModels`, `NotesBeingEdited`, migrations 14 et 15, `applyRemoteChanges`, `importZip` et
`CommonDao.importBackup`, ouverture de l'éditeur (`EditActivity.onCreate`, `NoteModel.setState` / `saveNote`) ; PC :
`SyncService`, `DesktopSyncStore`, `Schema`, `NotesDatabase`, `NotesAccess` (`NotesReader`, `NotesWriter`), `Sql`,
`NotesStorage`, `NotesRestore` et `BackupArchive.restore`, réception des fichiers (`AttachmentStore.receive`). Diff complet de la
21 (`3426f4fc..24252b7a`).

## Vérifications relancées

| # | Vérification | Résultat |
| --- | --- | --- |
| 1 | `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue`, premier passage (code de `68d55bd9`, résultats de tests effacés) | **Vert**, 12 min 21 s : Android 802, `:shared` 210 + 210, `:desktop` 714, 0 échec |
| 2 | Même commande, deuxième passage (avec les tests de cette revue, ignorés) | **Vert**, 12 min 35 s : Android 804 (dont 2 ignorés), `:shared` 215 + 215 (5 ignorés), `:desktop` 715 (1 ignoré), 0 échec ; images Android et PC identiques ; `ktfmtCheck` et `checkArdoiseSources` verts |
| 3 | `scripts/sync-e2e.sh --build --usb --window` (Pixel 7) | **102 vérifications réussies, 0 en échec**, code 0 (22 scénarios, app PC en fond fenêtre fermée sur un bus D-Bus privé) ; le téléphone a gardé ses notes et ses appairages |
| 4 | Site Docusaurus (`NO_UPDATE_NOTIFIER=1 npm run build`) | Construit, aucun lien ni ancre cassés (seul avertissement : option `onBrokenMarkdownLinks` dépréciée) |
| 5 | Paquet (`:desktop:packageDebian`) | Construit (tâche relancée, `--rerun`) : `notes-desktop_7.11.4_amd64.deb`, 64 Mo, mainteneur `Notes for Linux <noreply@notes.invalid>`, dépend de `ffmpeg`, `polkitd` ; action polkit, entrée de menu et entrée de démarrage dedans. Non installé |
| 6 | Tests de preuve de cette revue, lancés **sans** leur `@Ignore` | 8 tests, **8 rouges** sur le code actuel (détail dans chaque anomalie) ; remis ignorés |
| 7 | `DevicesViewModelTest` en classe entière sous charge (`--rerun`, 24 puis 40 boucles actives sur 12 cœurs) | 8 passages : `forgettingADevice…` 0 échec ; `deviceThatHasForgottenThisPhoneIsRemovedAndTold` **1 échec** (anomalie 7) |
| 8 | `TransportReview22Test` : appairage et arrêt du serveur répétés 300 fois, 36 fils actifs dans la JVM, délais longs | Sous charge : appairage « PAIRED / FAILED » **4 fois sur 300** ; canal ouvert après `stop()` **environ une fois sur deux**. Sans charge : 0 sur 300 pour les deux |
| 9 | Pixel 7 : récepteur de debug par adb (`status`), nom en `../` (`backup-export`) | `status` répond ; `../r22.zip` refusé (« not a plain file name of the folder »), rien d'écrit hors de `files/sync-debug/` |
| 10 | Liens vers l'amont (`git grep` sur `crustack`, `github.com/…/notallyx`) | Restent seulement `CHANGELOG.md` (historique de l'amont) et la mention d'origine d'`AGENTS.md` ; aucun lien dans le code des apps |

## Anomalies

Gravités : **bloquant** (à corriger avant l'usage réel concerné), **à corriger**, **remarque**. Les tests de preuve sont commités
**ignorés** (`@Ignore`, avec le numéro de l'anomalie) : retirer l'`@Ignore` pour les voir échouer, et le retirer pour de bon avec
la correction.

### 1. Une ancienne copie de la base remise en place : ce qui est écrit ensuite est écrasé — à corriger

- **Où** : `shared/src/commonMain/kotlin/com/klaver/notes/shared/sync/engine/SyncSession.kt:616-625` (`onHello`), `:636-652`
  (`acknowledgeLost`).
- **Constat** : quand les deux appareils concluent qu'il faut tout comparer de nouveau (`startedAgain` : la base de cet appareil
  est revenue en arrière ou a été refaite), l'état gardé pour l'autre est remis à zéro, puis la ligne 625 appelle quand même
  `acknowledgeLost` avec cet état vide et le `received` de l'autre appareil, qui parle de l'ancienne vie de la base. L'appareil
  prend alors **ses propres notes**, jusqu'à cette révision, pour des versions que l'autre détient, et les garde comme bases.
  Quand la version de l'autre arrive, la fusion voit « base = ma version » et prend l'autre version telle quelle, écrite comme
  reçue : elle n'est jamais renvoyée. De plus `acknowledgedRevision` est posée au-dessus de la révision réelle de l'appareil.
- **Scénario** : le dossier de données du PC est remis depuis une sauvegarde du système (ou un instantané) plus ancienne. Avant
  que le téléphone ne se reconnecte, l'utilisateur ajoute « Thé » à sa liste de courses sur le PC ; le téléphone y avait ajouté
  « Confiture ». À la synchro : les deux appareils ont « Confiture », « Thé » a disparu des deux, sans conflit ni copie.
  Deuxième effet : tant que la révision du PC n'a pas dépassé l'ancienne, une note supprimée sur le PC téléphone absent voit sa
  trace purgée trop tôt (`SyncService.kt:401-416`, `SyncManager.kt:572-580`) : elle reste sur le téléphone pour toujours.
- **Preuve** : `SyncReview22Test.whatIsWrittenAfterAnOlderCopyOfTheDatabaseIsPutBackIsKept` (`shared/src/commonTest/…/sync/engine/`)
  échoue : « what the computer wrote after the copy is lost: Milk Bread Eggs Jam », les deux appareils étant « à jour » et
  identiques. Variantes essayées : même résultat avec les tailles de messages par défaut, avec 4 ou 250 notes nouvelles, et avec
  une base refaite (autre identité de base) ; `acknowledgedRevision` vaut alors 401 pour une révision réelle de 9.
  `./gradlew :shared:jvmTest --tests '*SyncReview22Test*'`.
- **Pourquoi les simulations ne le voient pas** : `databaseMadeAnewIsComparedAgainWithoutLosingAnything` donne à la base refaite
  une note nouvelle seulement, jamais une note que l'autre appareil a aussi.
- **Correctif proposé** : ne pas appeler `acknowledgeLost` quand l'état vient d'être remis à zéro, et ne jamais accuser au-delà de
  `store.revision()`.

### 2. Une note reçue pendant que son éditeur s'ouvre sur le téléphone est écrasée — à corriger (la plus importante)

- **Où** : `android/…/presentation/activity/note/EditActivity.kt:269` (`prefetch` : la note est lue au début de `onCreate`),
  `android/…/presentation/viewmodel/edit/NoteModel.kt:387-431` (`setState` : la note n'est tenue, `hold`, qu'à la fin, ligne 431) ;
  `SyncSession.kt:713` (`isEditing` regardé avant le calcul de la fusion) ; `android/…/data/sync/AndroidSyncStore.kt:290-353`
  (`applyIncoming` ne le regarde plus au moment d'écrire).
- **Constat** : toute la protection de l'éditeur d'Android repose sur « une note tenue attend ». Or l'éditeur lit la note puis
  ne la tient qu'une fois son écran construit ; entre les deux (le temps de créer l'écran, de l'ordre du dixième de seconde), la
  synchro écrit ce qu'elle reçoit. L'éditeur montre alors l'ancienne version et, à la première modification, enregistre la note
  **entière** par-dessus. Le PC, lui, a pour base la version qu'il a envoyée : il prend celle du téléphone. Une deuxième fenêtre
  existe dans le moteur : la session regarde `isEditing`, calcule la fusion de tout le message (jusqu'à 50 notes), puis écrit
  sans regarder de nouveau.
- **Scénario** : l'utilisateur ajoute une ligne à une liste sur le PC, prend son téléphone, ouvre Notes (synchro immédiate) et
  touche la liste au moment où la synchro l'écrit, puis coche un élément. La ligne ajoutée sur le PC disparaît des deux
  appareils. Le PC n'a pas ce défaut : son éditeur fusionne à l'enregistrement (`EditorStore.save`).
- **Preuve** : `AndroidSyncStoreTest` « a note received while its editor opens is not written over » (l'éditeur rejoué dans son
  ordre réel : lire, tenir, enregistrer) échoue : attendu « Zéro Un Deux Trois », obtenu « Zéro Un Deux ».
  `SyncReview22Test.aNoteOpenedInItsEditorWhileItsMergeIsComputedIsNotWrittenOver` (fenêtre du moteur) échoue : « the note was
  written while its editor holds it ».
- **Correctif proposé** : comme sur le PC, faire fusionner l'éditeur d'Android à l'enregistrement quand la note en base n'est
  plus celle qu'il a lue (`mergeNote` avec `originalNote` pour base) ; à défaut, tenir la note **avant** de la lire et faire
  refuser par `applyIncoming`, dans sa transaction, une note tenue.

### 3. Une note reçue pendant la restauration d'une sauvegarde sur le PC est écrasée — à corriger

- **Où** : `desktop/src/main/kotlin/com/klaver/notes/desktop/backup/BackupArchive.kt:361-410` (`NotesRestore.restore`).
- **Constat** : la restauration décide quelles notes gardent leur identité (ligne 366, une lecture), restaure ensuite tous les
  fichiers de la sauvegarde, puis écrit les notes (ligne 410, `putNote`, qui écrit par-dessus). Les trois temps ne sont pas une
  transaction : une note arrivée entre-temps sous une de ces identités est remplacée par sa version de la sauvegarde, comme un
  changement du PC, que le téléphone reprend ensuite. Android n'a pas ce défaut (`adoptNoteSyncId` décide dans la transaction).
- **Scénario** : PC neuf. L'utilisateur appaire son téléphone et, pendant que la première synchro tourne, restaure une sauvegarde
  d'il y a un mois (avec des pièces jointes : la fenêtre dure le temps de les restaurer). Les notes déjà reçues reviennent à leur
  état d'il y a un mois, sur le PC puis sur le téléphone.
- **Preuve** : `RestoreReview22Test.aNoteReceivedWhileABackupIsRestoredIsNotWrittenOver` (`desktop/src/test/…/backup/`) échoue :
  « the note received was written over by the backup ». `./gradlew :desktop:test --tests '*RestoreReview22Test*'`.
- **Correctif proposé** : décider de l'identité dans la transaction qui écrit (une identité connue entre-temps : autre note,
  fichiers à elle), comme le commentaire de la classe le promet (« it never writes over a note »).

### 4. Appairage accepté des deux côtés, « échec » sur l'un — à corriger (vraie course, cause de tests fragiles)

- **Où** : `shared/src/jvmCommonMain/kotlin/com/klaver/notes/shared/transport/PairingSession.kt:70-85` (`answer`), `:104-121`
  (`readLoop`), `:136-161` (`finish`).
- **Constat** : l'appareil qui répond en dernier envoie sa réponse (ligne 77), sort du verrou, puis conclut (ligne 84). Entre les
  deux, l'autre appareil a pu conclure « appairé » et fermer ; le fil qui lit ici voit la fin du canal et conclut `FAILED`
  (ligne 118) avant que le premier fil ne conclue `PAIRED`. Résultat : un appareil a gardé l'autre, l'autre affiche un échec.
- **Scénario** : rare sur une machine au repos (quelques microsecondes), visible quand le processeur est occupé. Le téléphone est
  appairé, le PC dit « échec » : à la connexion suivante le PC refuse, le téléphone retire l'appairage et dit que le PC l'a
  oublié. Il suffit de recommencer, mais c'est incompréhensible pour l'utilisateur.
- **Preuve** : `TransportReview22Test.aPairingAcceptedOnBothDevicesIsPairedOnBoth` : 300 appairages sous charge, délais longs
  (aucun délai du transport n'expire) : « round 57: PAIRED / FAILED, round 59, round 206, round 243 ». Sans charge : 0 sur 300.
  C'est ce que la 21 a vu comme « appairages `FAILED` en 0,3 s » dans `TransportTest`.
- **Correctif proposé** : à la fin du canal, conclure d'après les réponses connues (les deux « oui » sont là : `PAIRED`) ; ou
  conclure dans le même verrou que l'envoi.

### 5. Canal ouvert par un serveur déjà arrêté — à corriger (vraie course, sans effet sur les notes)

- **Où** : `shared/…/transport/SyncServer.kt:107-114` (`stop`), `:116-148` (`acceptLoop`), `:184-215` (`connected`).
- **Constat** : `stop()` ferme la prise d'écoute et les canaux ouverts, mais le fil qui attend les appareils peut encore recevoir
  une connexion du système après la fermeture (la prise n'est vraiment fermée que quand ce fil revient ; une connexion arrivée
  entre-temps lui est remise). `acceptLoop` la sert, `connected` l'ajoute aux canaux ouverts et prévient l'app : plus rien ne la
  ferme. C'est l'échec « connexion acceptée après `stop()` » de `TransportTest.aChannelCutIsToldToBothEnds`.
- **Scénario** : le téléphone se connecte à l'instant où l'app PC s'arrête : une session démarre sur des données en train d'être
  fermées. Sans conséquence pour les notes (les écritures sont des transactions, la session finit en erreur), mais le test a raison.
- **Preuve** : `TransportReview22Test.noChannelIsOpenedOnceTheServerIsStopped` : sous charge, un canal s'ouvre après `stop()`
  environ une fois sur deux (300 essais) ; 0 sur 300 sans charge.
- **Correctif proposé** : un drapeau « arrêté » regardé après `accept()` et dans `connected()` (le canal est alors fermé).

### 6. « Oublier » ne prévient pas l'autre appareil quand un autre canal du même téléphone vient d'arriver — à corriger (test)

- **Où** : `shared/…/transport/SyncClient.kt:88-95` (`forget`), `SyncConnection.kt:240-243` (`close` : « already over », rien
  n'est envoyé), `SyncServer.kt:204-205` (un canal par appareil : le nouveau ferme l'ancien).
- **Constat** : `forget` ouvre un canal pour prévenir. Si un autre canal du même téléphone atteint le PC au même moment (la
  vérification de l'écran « Appareils »), le PC ferme le premier ; le téléphone n'envoie alors rien, sans erreur, et le PC garde
  le téléphone dans sa liste. Prévenir est « au mieux » par choix (le PC l'apprend sinon… jamais, puisque le téléphone ne
  l'appelle plus) ; c'est la cause probable de `DevicesViewModelTest.forgettingADeviceTellsItSoThatItForgetsThisPhone`, où la
  vérification lancée à la fin de `pair()` est encore en route (le `stopDiscovery()` ajouté par la 21 n'arrête pas celle-là).
- **Preuve** : mécanisme prouvé par `TransportReview22Test.aPhoneThatForgetsTheComputerTellsItEvenWhenAnotherChannelTookThePlace`
  (échoue : le PC garde le téléphone). L'échec du test d'Android lui-même n'a **pas** été reproduit (0 sur 8 passages de la classe
  sous charge) : cause **probable**, pas établie.
- **Correctif proposé** : dans le test, attendre la fin de la vérification (`status == AVAILABLE`) avant « Oublier » ; dans le
  code, si le canal qui devait prévenir est déjà fermé, en rouvrir un (une fois).

### 7. Oublié par le PC pendant qu'un canal est ouvert : le téléphone retire le PC sans rien dire — à corriger (mineur)

- **Où** : `shared/…/transport/SyncConnection.kt:323-331` (`control` → `onUnpaired`), `SyncClient.kt:44-49` ;
  `android/…/viewmodel/main/fragment/DevicesViewModel.kt:153-154` et `:273-280` (le message n'est dit qu'après un refus à la
  connexion).
- **Constat** : quand le PC oublie le téléphone alors qu'un canal est ouvert (le cas courant : Notes à l'écran), le téléphone
  l'apprend sur ce canal et retire le PC de sa liste ; le message « … a oublié ce téléphone : appairez-le de nouveau » n'est
  jamais affiché. Il ne l'est que si le téléphone était absent et se fait refuser plus tard.
- **Preuve** : `DevicesViewModelTest.deviceThatForgetsThisPhoneOnAnOpenChannelIsToldToo` échoue (« never told »). C'est aussi la
  cause de l'échec de `deviceThatHasForgottenThisPhoneIsRemovedAndTold` sous charge (1 sur 8 : sa vérification était encore
  ouverte côté PC), test que la 21 ne listait pas.
- **Correctif proposé** : dire le message aussi quand l'appairage est retiré par `onUnpaired`.

### 8. Ce qui est gardé pour un appareil oublié n'est jamais effacé — remarque (à discuter, choix 1 de la 21)

`android/…/data/sync/SyncManager.kt:242-255`, `:572-580` ; `desktop/…/sync/SyncService.kt:289-312`, `:401-416`. Depuis la 21, un
appareil oublié garde son état, ses bases et retient la purge des traces. Pour un appareil qui ne reviendra pas (téléphone
vendu, PC réinstallé : nouvelle identité), cela reste pour toujours : une copie de chaque note (`SyncNoteBase` / `NoteBase`), y
compris **le contenu des notes supprimées définitivement depuis** (leur base n'est retirée qu'à l'accusé de la suppression, qui
ne viendra jamais), et toutes les traces de suppression. Sur Android ces tables partent dans les sauvegardes (copie de la base
entière, en clair sans mot de passe). Proposition : un délai (par exemple 90 jours sans synchro) ou un « oublier pour de bon »
qui efface l'état, comme `forgetDevice` le faisait.

### 9. Images des notes masquées encore gardées en mémoire dans deux cas — remarque (point 9 de la 21, en partie)

`desktop/…/editor/EditorAttachments.kt:274` : l'éditeur appelle `rememberThumbnail` sans `keep = false` : les images d'une note
masquée ouverte dans l'éditeur restent dans le cache après le reverrouillage. `desktop/…/main/NoteCard.kt:181` : une note dont la
miniature était déjà en cache quand on la masque y reste jusqu'à être chassée par d'autres. En mémoire seulement.

### 10. Dossier d'essai ou vrai dossier : décidé par l'emplacement seul — remarque

`desktop/…/data/NotesStorage.kt:162-174`, `desktop/…/sync/ControlSocket.kt` (`userData`). Les protections de la 21 (`data dump`,
`pairing open | accept` refusés) et la clé dans le portefeuille ne valent que pour `$XDG_DATA_HOME/com.klaver.notes`. Un
utilisateur qui garde ses vraies notes ailleurs (`--data-dir`, `NOTES_DATA_DIR`) est traité comme un essai : clé dans un fichier,
`data dump` accepté, notes masquées comprises. À dire dans la documentation, ou à remplacer par une option explicite d'essai.

### 11. `prepareDataDirectory` change les droits d'un dossier qu'il n'a pas créé — remarque

`desktop/…/DataDirectory.kt:51-72` : un dossier existant donné par `--data-dir` est remis en `rwx------`, lui et ses
sous-dossiers `attachments`, `sync`, `logs`, même s'il sert à autre chose (`--data-dir .` dans un dossier partagé). Sans effet
sur le vrai dossier. Proposition : ne corriger que le dossier par défaut, ou un dossier que l'app a créé.

### 12. Divers — remarques

- `SyncServer.kt:190-196` et `SyncClient.kt:37-43` : `devices.save(…)` (nom ou adresse mis à jour) juste après un `remove`
  concurrent remet dans la liste un appareil qui vient d'être oublié. Fenêtre de quelques microsecondes, non reproduit.
- `PairedDevices.kt:165-167` : une erreur de lecture de `devices.json` donne une liste vide sans rien garder ; le prochain
  appairage réécrit le fichier et les autres appairages sont perdus (seul un fichier illisible est gardé en `.unreadable`).
- `SyncSession.kt:428` : `notes.last()` lève une exception si les 50 premières notes changées n'ont plus de ligne `BaseNote`
  (`AndroidSyncStore.changesSince` les écarte) ; ne devrait pas arriver (`repairSyncTracking`), la session échouerait en boucle.
- `MainModel.kt:1135` : `hiddenNotesRelocks.drop(1)` ignore un reverrouillage survenu avant que la collecte ne démarre
  (théorique : la collecte démarre à la création du modèle).
- Android, « Annuler » d'une suppression après que la trace a été purgée (synchro à jour entre la suppression et l'appui) : la
  note revient sous une **nouvelle identité** (`SyncTracking.kt:162-179`). Sans perte ni doublon ; un lien `note://` du PC vers
  elle ne la trouve plus.
- La tâche de fond et la synchro de l'app ouverte peuvent ouvrir chacune un canal au même instant (`SyncManager.kt:602-615`,
  test `runners[device.id]` sans verrou) : le PC ferme le plus ancien, la session perdante recommence. Sans effet relevé.

## Les 10 points de la 21

| Point | Verdict |
| --- | --- |
| 1. Récepteur de debug | **Corrigé.** `android:permission="android.permission.DUMP"`, noms limités à `files/sync-debug/` (`SyncDebugFiles`), vérifié sur le Pixel 7 par adb. Non vérifié : le refus d'une autre app (aucune app d'essai ; garanti par Android, la permission est `signature\|privileged\|development`). Une app à qui l'utilisateur a donné les droits du shell (Shizuku) passe : c'est son choix. |
| 2. `--control` sur le vrai dossier | **Corrigé** pour le dossier par défaut ; voir la remarque 10. Restent permis : `status`, `data status`, `forget`, `pairing close \| reject`, `window`, `quit` (ni notes ni appairage). |
| 3. Tests sensibles au temps | **En partie.** Les corrections du modèle (`setBackStack`, `followSettings`, `openHiddenNotes`, `lastCheck`) sont justes. Restent deux courses du transport (4, 5) et deux défauts autour de « Oublier » (6, 7). |
| 4. `--help` | **Corrigé** (aide faite de `COMMANDS` / `TRIAL_COMMANDS`, toute autre commande refusée). |
| 5. Liens amont | **Corrigé** (vérification 10). |
| 6. Appareil oublié | **Corrigé** et sûr : réappairé, rien de supprimé ne revient ; un appareil oublié ne peut toujours pas ouvrir de canal. Revers : remarque 8. |
| 7. Clé vers le portefeuille | **Corrigé** : écrite, relue, `key.json` changé, puis `master.key` supprimé ; un échec à chaque étape laisse la clé dans son fichier. Revers : voir l'avis. |
| 8. Dossier `rwx------` | **Corrigé** ; voir la remarque 11. |
| 9. Divers | **En partie** : miniatures (remarque 9) ; visionneuse, mainteneur, `/dev/shm` (dossier vérifié : propriétaire, droits, pas un lien), commande du site : corrigés. |
| 10. Noms des pièces jointes à la restauration Android | **Corrigé** : nom gardé seulement si la note garde son identité et qu'aucun fichier n'a ce nom ; jamais d'écrasement. |

## Avis sur les choix nouveaux ou changés par la 21

| Choix | Avis |
| --- | --- |
| 1. Un appareil oublié est gardé, pas effacé | **Garder**, c'est le sens le plus sûr pour les suppressions ; **à discuter** : un délai d'expiration ou un « oublier pour de bon » (remarque 8). |
| 2. Clé déplacée vers le portefeuille au premier lancement où il répond | **Garder**, mais **à discuter** : le fichier `master.key` est supprimé sans rien demander ; si le portefeuille est ensuite perdu ou refusé, les données du PC sont illisibles (le téléphone en a une copie). Le dire dans les réglages (« Avancé ») et pas seulement au journal. L'essai réel de KDE Wallet reste à faire. |
| 3. Mainteneur `Notes for Linux <noreply@notes.invalid>` | **Garder.** |
| 4. `PrivateTemp` dans `/dev/shm` sans `XDG_RUNTIME_DIR` | **Garder** (vérifications correctes). |
| 5. Visionneuse aux couleurs du design commun sombre ; miniatures | **Garder** ; finir le point des miniatures (remarque 9). |
| 6. Liens amont retirés, `url: 'http://localhost'` | **Garder** tant qu'il n'y a pas de dépôt public. |
| 7. `--control` refuse toute commande hors liste | **Garder.** |
| 8. `forget`, `pairing close \| reject`, `status` permis sur le vrai dossier | **Garder** ; `status` donne le code d'un appairage en cours, sans effet puisque `pairing accept` est refusé. |
| Gravité de l'anomalie 2 (cette revue) | **À décider** : classée « à corriger » et non « bloquant » parce que la fenêtre est courte (l'ouverture de l'éditeur), mais elle touche le critère « une modification simultanée des deux côtés ne perd aucun contenu ». À corriger avant l'usage réel sur le Pixel 9a si l'utilisateur modifie souvent la même note des deux côtés. |

## Ce qui n'a pas été vérifié par cette revue

- Non lus ligne à ligne : l'intérieur des fusions de texte, de listes et de mise en forme (`TextMerge`, `ItemsMerge`,
  `SpanMerge`, `Diff`, `OrderMerge`), couverts par leurs simulations ; `MdnsResponder` et `DnsMessage` ; `DeviceIdentity` et
  `SelfSignedCertificate` (survolés) ; `AttachmentCipher`, `KeyVault` hors du diff de la 21, `SessionBus` ; `AndroidDatabase`
  (écriture de la base d'une sauvegarde) et `NotesImporter` ; `BackupService` (sauvegardes automatiques) ; toute l'interface.
- L'échec de `DevicesViewModelTest.forgettingADevice…` n'a pas été reproduit (cause probable seulement, anomalie 6) ; le
  « Nothing happened in 10 s » de `TransportTest` sous double charge n'a pas été cherché (sans doute une suite des anomalies 4 et 5).
- L'anomalie 2 n'a pas été reproduite sur un vrai téléphone (fenêtre d'un dixième de seconde) : prouvée par les tests seulement.
- Le refus du récepteur de debug à une autre app ; tests instrumentés Android et `backup-e2e.sh` (ils vident ou désinstallent
  l'app du Pixel 7) ; essai en Wi-Fi ; tout ce qui demande le vrai bureau (portefeuille, polkit, barre système, notification,
  micro, paquet installé) ; le Pixel 9a.
