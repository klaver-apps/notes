# Rapport de la troisième revue : après les corrections de la 23

> Sous-étape [24](24-revue-3.md) de [app-linux-synchro](../app-linux-synchro.md). Revue **sans contexte**, par `opus` / `high`, après
> les corrections de la [23](23-corrections-revue-2.md). **Aucun code modifié** (règle de l'utilisateur) : les tests de preuve ne
> sont pas commités, leur source complète est en [annexe](#annexe--tests-de-preuve-et-essais-à-rejouer) pour que `fable` les rejoue.
> Rapports précédents : [20](20-rapport-revue.md), [22](22-rapport-revue.md).

## En-tête

| | |
| --- | --- |
| Commit vérifié | `dfe9f251` puis `31d9999f` (`main`, commits de documentation seulement) ; code de l'app identique à `c208ae60` (fin de la 23) |
| Date | 2026-11-13 |
| Revue par | sous-agent `opus` / `high`, sans le contexte des autres sous-agents |
| Méthode | lecture de `CLAUDE.md`, `AGENTS.md`, de la spec, des fichiers 20, 22-rapport, 23 ; lecture ligne à ligne de ce que la 24 désigne (liste dans « Ce qui a été lu ») et du diff de la 23 (`867f8ce4..c208ae60`) ; pour chaque doute, un test ou une simulation lancé sur le code actuel puis retiré ; chaque correction clé de la 23 retirée le temps d'un essai pour voir son test échouer ; suite complète deux fois ; bout en bout, site, paquet. Dépôt remis dans son état après chaque essai (`git status` propre). |

## Synthèse

Les corrections de la 23 tiennent. Les quatre corrections essentielles ont été **retirées une à une** le temps d'un essai et leur
test échoue chaque fois (tableau des vérifications, lignes 5 à 8) : `acknowledgeLost` après une remise à zéro, le contrôle de la
note tenue dans la transaction d'Android, la note tenue avant d'être lue, l'identité décidée dans la transaction de la
restauration. Les conditions de `SyncSession.onHello` sont symétriques : chaque appareil teste sur lui ce que l'autre teste sur
lui, avec les mêmes nombres. Le canal `FORGET`, `PairingSession`, le drapeau `stopped` du serveur, `sessionLocks` des deux côtés et
l'expiration à trois mois sont justes à la lecture. La suite complète passe deux fois.

Ce qui reste :

1. **Les deux cas laissés ouverts par la 23 perdent du contenu**, preuves à l'appui (anomalie 1). La 23 les jugeait « hors
   d'usage » (a) et « sans perte » (b). Or (a) suit un usage que la documentation d'Android conseille : avec « Stocker les données
   dans le dossier public », la base du téléphone est dans `Android/media/com.klaver.notes`, synchronisée par FolderSync ou
   Syncthing. Et (b) perd la version que le téléphone gardait seul dès que le PC modifie la note le premier. Le site promet le
   contraire. Avec un téléphone qui garderait `sentRevision` / `seenRevision`, les deux mêmes tests passent : c'est la migration
   Room 16 que l'utilisateur a décidée le 2026-11-13 (`31d9999f`). **Ces tests sont les tests rouges de départ de cette migration.**
2. **La simulation des copies remises en place ne simule pas le téléphone réel.** Les 120 000 scénarios de la 23 sont joués avec
   deux appareils qui gardent tous deux `sentRevision` et `seenRevision`. Avec un téléphone comme Notes Android, la même simulation
   échoue (anomalie 1, preuve 3).
3. **Un `devices.json` illisible au lancement du PC fait oublier le PC au téléphone** (anomalie 2). Le PC répond « non appairé »
   pendant que sa liste est illisible, puis le garde dans son fichier : le PC est retiré du téléphone, avec un message faux.
4. Des remarques : le message « … a oublié ce téléphone » ne s'affiche que sur l'écran « Appareils » (la doc dit « Notes ouverte ») ;
   `TransportReview22Test` occupe tous les processeurs pendant que les tests des autres modules tournent en parallèle ; la
   tenue de la note par `setState` n'est couverte par aucun test ; les widgets d'Android cochent un élément sans tenir la note ;
   divers.

Décompte : **0 bloquant**, **2 à corriger** (1 : pertes prouvées des deux cas ouverts et doc à reprendre ; 2 : appairage perdu
côté téléphone), **6 remarques** (3 à 8, la 8 regroupe des points mineurs).

## Ce qui a été lu

Ligne à ligne : `SyncSession` (dont `onHello`, `acknowledgeLost`, `nextChanges`, `apply`, `plan`, `onAck`), `SyncStore`,
`MemorySyncStore` (diff), `SyncFormat`, `SyncMessages` (diff) ; `DesktopSyncStore`, `SyncService` ; `AndroidSyncStore`, `SyncManager`
(dont `onceWith`, `sessionLocks`, `purgeTraces`), `NotesBeingEdited`, `NoteModel.prefetch` / `setState` / `hold`,
`BaseNoteDao.getForEditing`, `EditActivity` (appels) ; `PairedDevices` (dont `expiredForgotten`, `FilePairedDeviceStore`), `SyncClient`
(dont `forget` / `tell`), `SyncServer` (dont la branche `FORGET`, `stopped`), `PairingSession`, diff de `SyncConnection` ; `Schema`
(schéma 3), diff de `NotesAccess` / `Models` / `NotesDatabase`, `resetDevice` (clés étrangères actives : `Sql.kt`) ; `NotesRestore` ;
`DataDirectory`, `NotesStorage` (marque d'essai), diff de `Main.kt`, `ControlSocket`, `MainModel`, `Thumbnails`, `App.kt`,
`AttachmentsController` ; `copyDatabaseForBackup` / `removeDeviceState` ; `DevicesViewModel` (diff) ; `WidgetProvider.checkChanged`,
`BaseNoteDao.updateChecked` ; tests de la 23 (`SyncReview22Test`, `AndroidSyncStoreTest` sur l'éditeur, `SyncSessionSimulationTest`
pour les copies, `TransportReview22Test` pour la charge) ; documentation changée par la 23.

## Vérifications relancées

| # | Vérification | Résultat |
| --- | --- | --- |
| 1 | `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue`, premier passage (résultats de tests effacés avant) | **Vert**, 11 min 50 s : Android 810, `:shared` 227 + 227, `:desktop` 725, 0 échec, 0 ignoré |
| 2 | Même commande, deuxième passage (résultats effacés, code d'origine remis après les essais) | **Vert**, 12 min 1 s : mêmes nombres (810, 227 + 227, 725), 0 échec, 0 ignoré ; images Android et PC identiques ; `ktfmtCheck` et `checkArdoiseSources` verts |
| 3 | Tests de preuve de cette revue (annexe, non commités) | 3 tests de perte **rouges** sur le code actuel ; leurs 2 témoins (téléphone qui garde `sentRevision`) **verts** ; 1 test du transport **rouge** |
| 4 | Simulation des copies de la 23 avec un téléphone qui ne garde rien (annexe, preuve 3) | **Rouge** : 2 scénarios sur 6 000 en échec (graines 2913 et 1211 : « The devices don't hold the same notes ») ; la même simulation telle quelle (deux appareils qui gardent tout) est verte |
| 5 | Correction 1 retirée : `acknowledgeLost` aussi après une remise à zéro (`if (!again)` → `if (true)`) | `SyncReview22Test` : 3 tests sur 4 **rouges** (les trois copies remises en place) |
| 6 | Correction 2 retirée : plus de contrôle de la note tenue dans la transaction (`AndroidSyncStore.kt:318`) | `AndroidSyncStoreTest` : « a note opened in its editor while its merge is computed is not written » **rouge** |
| 7 | Correction 2 retirée : note tenue après sa lecture (les deux `hold(id)` de `NoteModel.kt:388` et `:400`) | « a note received while its editor opens… » **rouge** (ligne 475 : l'assertion du mécanisme). En retirant **seulement** celui de `setState` (`:400`) : toute la classe et les tests de l'éditeur **verts** (remarque 5) |
| 8 | Correction 3 retirée : identités plus contrôlées dans la transaction de la restauration (`BackupArchive.kt:402`) | `RestoreReview22Test` : 2 tests sur 2 **rouges** |
| 9 | `scripts/sync-e2e.sh --build --usb --window` (Pixel 7) | **102 vérifications réussies, 0 en échec**, code 0 (22 scénarios ; build installé sur le Pixel 7 par `--build` ; app PC lancée avec `--trial`, en fond fenêtre fermée sur un bus D-Bus privé) ; le téléphone garde ses notes et ses appairages |
| 10 | Site Docusaurus (`NO_UPDATE_NOTIFIER=1 npm run build`) | Construit, aucun lien ni ancre cassés (seul avertissement : option `onBrokenMarkdownLinks` dépréciée) |
| 11 | Paquet (`:desktop:packageDebian --rerun`) | Construit (14 s) : `notes-desktop_7.11.4_amd64.deb`, 67 Mo, mainteneur `Notes for Linux <noreply@notes.invalid>`, dépend de `ffmpeg`, `polkitd` ; action polkit, entrée de menu, entrée de démarrage dedans. Non installé |
| 12 | Charge pendant la suite (`uptime`, `ps` pendant `:shared:jvmTest`) | moyenne de charge **21,8** sur 12 cœurs, JVM des tests de `:shared` à **564 %** pendant que ceux de `:desktop` et d'Android tournent (remarque 4) |

## Anomalies

Gravités : **bloquant** (à corriger avant l'usage réel concerné), **à corriger**, **remarque**. Les preuves ne sont pas commitées
(règle de l'utilisateur) : leur source et leur commande sont en annexe.

### 1. Les deux cas laissés ouverts par la 23 perdent du contenu, et le site promet le contraire — à corriger

- **Où** : `android/…/data/sync/AndroidSyncStore.kt:96-105` (`peerState` sans `sentRevision` ni `seenRevision`), `:447` (`sent` ne
  fait rien) ; conditions qui manquent alors dans `shared/…/sync/engine/SyncSession.kt:616-635` (`hello.sent` est `null`, `hello.seen`
  retombe sur `received`) ; `documentation/docs/linux-app/pairing-and-sync.mdx:83` ; choix 1 de la 23.
- **Cas (a), copie ancienne de la base du téléphone.** Le PC n'a rien envoyé au téléphone depuis la copie, et le téléphone, remis
  en arrière, a écrit assez pour dépasser ses anciennes révisions avant la synchro suivante. Aucune condition de `onHello` ne le voit.
  Le téléphone n'envoie que ce qui suit le `received` du PC : ce qu'il a écrit sous les révisions d'avant ne part jamais. Les deux
  appareils se disent « à jour » avec des notes différentes. À la modification suivante de cette note sur le téléphone, le PC
  fusionne avec, pour base, l'ancienne version du téléphone. Il prend la nouvelle telle quelle : ce que le PC tenait est perdu.
- **Ce cas n'est pas « hors d'usage »**. `documentation/docs/settings.mdx:102-105` propose « Store data in public folder »
  (`Android/media/com.klaver.notes`, toujours dans les réglages : `SettingsFragment.kt:643`) « if you use synchronization tools like
  FolderSync or Syncthing ». La base (`NotallyDatabase`, `NotesDatabase.getExternalDatabaseFile`) y est alors un fichier que l'outil
  de l'utilisateur peut remettre dans un état plus ancien. Autre chemin : l'utilisateur la remet lui-même.
- **Cas (b), PC remis en arrière pendant qu'un message du PC était appliqué en partie sur le téléphone** (une note du message
  attendait son éditeur). La 23 dit « sans perte » : c'est vrai si le téléphone modifie la note d'abord. Si c'est le PC (remis en
  arrière) qui la modifie d'abord, le téléphone fusionne avec la base posée par le message appliqué en partie, égale à sa version.
  Il prend celle du PC, et la version de l'ancienne vie du PC, que le téléphone était seul à garder, est perdue des deux côtés.
  Ce cas est très rare : une coupure pendant qu'une note du message est ouverte, puis une copie ancienne du PC remise en place.
- **Scénario (a)** : sur le téléphone, données dans le dossier public, synchronisées par Syncthing avec une tablette. L'utilisateur
  ajoute « Confiture » à sa liste ; le PC la reçoit. Syncthing remet ensuite l'ancienne base (conflit, version gardée). Hors du Wi-Fi
  de la maison, l'utilisateur ajoute « Thé » à la liste et écrit quelques autres notes. Au retour : le PC garde « Confiture »,
  le téléphone « Thé », et les deux disent « à jour ». Il ajoute « Beurre » sur le téléphone : le PC passe à « Thé, Beurre »,
  « Confiture » a disparu partout.
- **Preuves** (annexe, preuves 1 à 3) :
  1. `SyncReview24Test.aPhoneCopyPutBackAndWrittenPastItsRevisionsLosesNothing` échoue : « both say up to date, but they
     differ: computer: Milk Bread Eggs Jam / phone: Milk Bread Eggs Tea » (`assertSettled` passe juste avant) ;
     `aPhoneCopyPutBackThenChangedAgainKeepsWhatTheComputerHeld` échoue : « what the computer held (Jam) is written over: Milk
     Bread Eggs Tea Butter » ; `aComputerPutBackWhileThePhoneHeldAMessageInPartLosesNothing` échoue : « what the phone alone still
     held (Coffee) is lost: Milk Tea ».
  2. Témoins : les mêmes scénarios (a) et (b) avec un téléphone qui garde `sentRevision` / `seenRevision`
     (`MemorySyncStore(…, keepsSent = true)`, ce que ferait la migration Room 16) **passent**
     (`controlPhoneCopyWithAPhoneThatKeepsSent`, `controlComputerCopyWithAPhoneThatKeepsSeen`).
  3. La simulation de la 23 (`SyncSessionSimulationTest.olderCopiesOfTheDataPutBackInAnyOrder`) est jouée par `Link()`, dont les
     deux magasins gardent tout (`keepsSent = true` par défaut) : elle ne simule pas Notes Android. Avec un téléphone qui ne garde
     rien (patch de l'annexe) : 2 scénarios sur 6 000 finissent avec des notes différentes (graines 2913, et 1211, celle que la 23 cite pour `seenRevision`).
- **Pourquoi c'est une perte** : c'est le critère même de la simulation de la 23 (`SyncSessionSimulationTest.simulate`,
  paramètre `copies`) : « What it wrote since the copy is gone, unless the other device got it; nothing else is lost ».
  « Jam » (a) et « Coffee » (b) ont été écrits après la copie **et reçus par l'autre appareil** : ils ne doivent pas disparaître.
- **Gravité** : à corriger. La perte est réelle et prouvée. Le site (`pairing-and-sync.mdx:83`) promet que les deux appareils
  « notice it and compare all their notes again, so that what you wrote since on either device is kept », ce qui est faux pour le
  téléphone. La fréquence est faible : il faut que la copie soit plus ancienne que la dernière synchro, sans rien reçu du PC depuis,
  puis assez d'écritures hors réseau.
- **Correctif** : la migration Room 16 décidée le 2026-11-13 (`31d9999f`). Les preuves 1 et 2 en sont les tests rouges et leurs
  témoins. Jusque-là, retirer la promesse du site pour le téléphone et le dire dans le choix 1 de la 23. Ajouter à la simulation de
  la 23 une variante où le téléphone ne garde rien (preuve 3), pour qu'elle couvre les appareils réels après la migration.

### 2. `devices.json` du PC illisible au lancement : le téléphone retire le PC, « oublié » à tort — à corriger (mineur)

- **Où** : `shared/…/transport/PairedDevices.kt:268-292` (`FilePairedDeviceStore` : liste vide tant que le fichier est illisible),
  `shared/…/transport/SyncServer.kt:184` (`devices.get(peer.id)` nul → `refuse(Refusal.UNPAIRED)`) ;
  `android/…/data/sync/SyncManager.kt:505-516` (`refused` : `UNPAIRED` → `devices.paired.remove(id)` et message « … a oublié ce
  téléphone »).
- **Constat** : la 23 (point 12) a rendu `devices.json` illisible sûr **sur le PC** : rien n'est réécrit, tout changement est refusé.
  Mais tant qu'il est illisible, `all()` est vide, et le serveur répond « non appairé » à chaque téléphone appairé qui se connecte.
  Le téléphone le prend pour un oubli : il retire le PC de sa liste et dit à l'utilisateur que le PC l'a oublié. Quand le fichier
  redevient lisible, le PC a toujours le téléphone, qui ne l'a plus.
- **Scénario** : au démarrage de la session, `~/.local/share/com.klaver.notes/sync/devices.json` ne peut pas être lu (droits
  changés par un outil de sauvegarde, erreur du disque). Notes s'ouvre sur le téléphone : « laptop a oublié ce téléphone :
  appairez-le de nouveau ». L'appairage se refait (rien n'est perdu des notes : réappairé dans les trois mois, la synchro reprend où
  elle en était), mais le message est faux et l'appairage est refusé tant que le fichier reste illisible.
- **Preuve** : `TransportReview24Test.aPhoneIsNotToldItWasForgottenWhileTheListOfTheComputerCanNotBeRead` (annexe, preuve 4)
  échoue : « the phone is told it was forgotten (UNPAIRED) while the computer keeps it ».
- **Correctif proposé** : tant que la liste ne peut pas être lue, le serveur refuse avec une raison qui ne fait rien oublier
  (`Refusal.OTHER` ou une nouvelle, « indisponible ») ; le téléphone réessaie plus tard.

### 3. Le message « … a oublié ce téléphone » ne s'affiche que sur l'écran « Appareils » — remarque

`android/…/viewmodel/main/fragment/DevicesViewModel.kt:167-171` est le seul à lire `SyncManager.forgotten` (un `SharedFlow` sans
rejeu, `SyncManager.kt:167-170`), et ce modèle vit avec le fragment (`DevicesFragment.kt:50`, `by viewModel()`). Quand le PC oublie
le téléphone pendant que Notes est ouverte sur la liste des notes, ou que le PC refuse le téléphone à la reconnexion, le PC est
retiré **sans rien dire**. L'utilisateur trouve plus tard l'écran « Appareils » vide. Le site dit le contraire
(`pairing-and-sync.mdx:77` : « also when the computer forgets it while Notes is open on the phone »). L'anomalie 7 de la 22 n'est
donc corrigée que pour l'écran « Appareils ». Proposition : garder le dernier oubli jusqu'à ce qu'un écran le montre (rejeu de 1,
ou un état dans `SyncManager`), ou un message à l'ouverture de l'écran.

### 4. `TransportReview22Test` occupe tous les processeurs pendant que les autres modules sont testés — remarque (suspicion)

`shared/src/jvmCommonTest/…/transport/TransportReview22Test.kt:35-46` lance `3 × availableProcessors()` fils actifs pendant environ
40 s, une fois pour `:shared:jvmTest` et une fois pour `:shared:testAndroidHostTest`. Avec `org.gradle.parallel=true`
(`gradle.properties`), la commande de la suite complète lance en même temps `:desktop:test` et `:android:testDebugUnitTest`. Pendant
le deuxième passage de cette revue : charge de 21,8 sur 12 cœurs, JVM de `:shared` à 564 %. Le test sert à prouver les courses, mais
il charge aussi les tests des autres modules, dont la 21 et la 22 ont montré qu'ils sont sensibles au temps. Aucun échec dans les deux
passages de cette revue (d'où « suspicion »). Proposition : le sortir de la suite par défaut (tâche à part, ou propriété Gradle), ou
le faire tourner sans les autres modules (`mustRunAfter`, ou `maxParallelForks` dédié).

### 5. La tenue de la note par `setState` n'a pas de test — remarque

`android/…/presentation/viewmodel/edit/NoteModel.kt:400` (`hold(id)` avant la lecture, dans `setState`). Retiré seul, toute la classe
`AndroidSyncStoreTest` et les tests de l'éditeur restent verts (vérification 7). C'est pourtant le chemin réel quand l'écran est recréé
(rotation, thème, mort du processus : `EditActivity.kt:269` ne fait `prefetch` que si `savedInstanceState == null`) et pour
`RemindersActivity.kt:78`. Une régression y rouvrirait l'anomalie 2 de la 22 sans qu'aucun test ne le dise. Proposition : rejouer le
test « a note received while its editor opens… » sans `prefetch` (`setState` seul).

### 6. Les widgets d'Android cochent un élément sans tenir la note — remarque (vue par la 23, non traitée)

`android/…/presentation/widget/WidgetProvider.kt:82-92` puis `android/…/data/dao/BaseNoteDao.kt:305-318` (`updateChecked` : `get`
puis `updateItems`, hors transaction, note non tenue). Une note reçue entre les deux lectures et l'écriture est écrasée par la
liste lue avant, comme dans l'anomalie 2 de la 22 : l'élément ajouté sur le PC disparaît des deux appareils. La fenêtre est de
quelques millisecondes, mais la tâche de fond de la synchro tourne justement quand l'app est fermée, donc quand on utilise un widget.
Non prouvé par un test (suspicion fondée sur la lecture). Proposition : `updateChecked` dans une `@Transaction`, qui lit et écrit
d'un coup (l'écriture de la synchro attend alors, ou passe avant).

### 7. Une sauvegarde automatique « en quittant une note » réécrit toute la copie de la base — remarque

`android/…/utils/backup/ExportExtensions.kt:986`, `:1004-1020` : depuis la 23, chaque copie de la base pour une sauvegarde vide
`SyncNoteBase` (non vide dès qu'un appareil est appairé) puis fait `VACUUM` de la copie. Avec « sauvegarder en quittant une note »
(`autoBackupOnSave`, `:432`), cela arrive à chaque note quittée : réécriture complète de la copie, en plus de la copie elle-même.
Sans effet sur les données (la copie seulement), mais du temps et de l'écriture sur un gros carnet. À mesurer ; sinon garder.

### 8. Divers — remarques

- `NoteModel.kt:402` : `setState` lit `Cache.list` **avant** `getForEditing`. `Cache.list` n'est jamais rempli (seule écriture :
  `ArrayList()`, `NoteModel.kt:806`), donc sans effet aujourd'hui ; rempli un jour, il rouvrirait l'anomalie 2 de la 22 (version lue
  hors de la transaction). À retirer.
- `SyncSession.kt:621-635` : chaque appareil compare la révision de l'autre **au moment de son `hello`** à son `receivedRevision`,
  mais teste sa propre révision **au moment où il lit le `hello` de l'autre** (`store.revision()`). Si un appareil revenu en
  arrière écrit entre son `hello` et la lecture de celui de l'autre, les deux peuvent conclure différemment. Cela ne concerne que les
  copies remises en place sans `sentRevision` (le téléphone, anomalie 1) : sur le PC, la condition `sent` le voit de toute façon.
  Théorique.
- `SyncService.kt:432-449` et `SyncManager.kt:612-632` : `expiredForgotten` lit la liste, puis `resetDevice` / `forgetDevice` efface
  hors de tout verrou des sessions. Un appareil réappairé entre les deux voit son état effacé alors qu'il est de nouveau appairé.
  L'issue est sûre (`onHello` : condition `forgotten`, tout est recomparé) ; fenêtre de quelques millisecondes après trois mois
  d'oubli. Théorique.
- Branche `FORGET` du serveur (`SyncServer.kt:189-197`) : quand la liste du PC ne peut pas être écrite (disque plein, droits du
  dossier `sync/`), `devices.remove` lève une `IOException` ; le téléphone reçoit un canal fermé, le prend pour « injoignable » et
  retire quand même le PC (`SyncClient.forget`). Le PC garde le téléphone dans sa liste sans le savoir oublié. Même comportement
  qu'un PC éteint ; à dire au journal du PC au moins.
- `copyDatabaseForBackup` est aussi utilisé par l'export de secours de `ErrorActivity` (`exportRawDatabase`) : une base en partie
  abîmée, qui se copiait avant, peut maintenant échouer au `DELETE` / `VACUUM` de la copie ; il reste l'export des fichiers bruts.
  Mineur.

## Les 12 points de la 23

| Point | Verdict |
| --- | --- |
| 1. Copie ancienne remise en place | **Corrigé pour le PC**, preuve rejouée : retirer la garde `if (!again)` rend 3 tests rouges. Conditions de `onHello` symétriques, vérifiées une à une. **Pas pour le téléphone** : anomalie 1 (cas a et b), et la simulation ne joue pas le téléphone réel. |
| 2. Note reçue pendant que l'éditeur s'ouvre | **Corrigé.** Les deux parties retirées font chacune échouer un test (vérifications 6 et 7) ; la tenue de `setState` n'a pas de test (remarque 5). Transaction de lecture (`@Transaction getForEditing`) et transaction de la synchro passent par la connexion d'écriture de Room : l'une attend l'autre. Reste le widget (remarque 6). |
| 3. Note reçue pendant une restauration du PC | **Corrigé** : identités décidées dans la transaction qui écrit, notes déjà connues devenues d'autres notes avec copies de leurs fichiers ; retirer le contrôle rend 2 tests rouges. |
| 4. Appairage « PAIRED / FAILED » | **Corrigé** à la lecture (`outcome()` à la fin du canal, réponse envoyée sous le verrou). |
| 5. Canal ouvert par un serveur arrêté | **Corrigé** à la lecture (`stopped` après `accept()`, avant le `when`, après `open += connection`, dans `pair`). |
| 6. « Oublier » quand un autre canal prend la place | **Corrigé** (canal `FORGET` que rien ne ferme, réponse attendue ; PC d'avant : `OTHER`, repli sur un canal rouvert une fois). Revers : remarque 8 (liste illisible). |
| 7. Oublié sur un canal ouvert | **En partie** : message dit seulement si l'écran « Appareils » est ouvert (remarque 3). |
| 8. Appareil oublié : trois mois ; sauvegardes | **Corrigé** : `expiredForgotten` juste, `resetDevice` du PC supprime la ligne `Device` et ses bases (clés étrangères actives, `Sql.kt:131`), `forgetDevice` d'Android aussi ; un appareil gardé par une version d'avant est daté de maintenant ; une liste illisible n'efface rien (`markForgotten` refusé → rien d'expiré). Sauvegardes sans `SyncDevice` / `SyncNoteBase` / `PendingAttachment` ; coût du `VACUUM` : remarque 7. |
| 9. Images des notes masquées | **Corrigé** (`mayKeep`, `hiddenImages` écouté par la fenêtre, qui porte le cache des cartes). |
| 10. Dossier d'essai explicite | **Corrigé** : marque `.notes-trial`, jamais sur le dossier par défaut ni sur un dossier qui a déjà une base ; `ControlSocket` et `--sample-data` ne regardent que la marque. |
| 11. Droits des seuls dossiers de l'app | **Corrigé.** |
| 12. Divers | **Corrigé** : `PairedDeviceStore.update`, `devices.json` jamais réécrit (mais anomalie 2), page de changements sans note, `drop(1)`, trace gardée 10 min pour « Annuler », une session à la fois. |
| Choix 2 de la 21 (clé déplacée dite dans les réglages) | **Corrigé.** |

## Les deux cas laissés ouverts par la 23 : gravité réelle

| Cas | Ce que dit la 23 | Ce que montrent les preuves | Gravité |
| --- | --- | --- | --- |
| (a) Copie ancienne de la base du **téléphone**, réécrite au-delà de ses anciennes révisions | Hors d'usage (« il faudrait remplacer le fichier à la main ») | Les deux appareils restent différents en se disant « à jour », puis ce que le PC tenait est perdu à la modification suivante (preuve 1). Usage prévu par la doc d'Android : données dans le dossier public, synchronisées par FolderSync ou Syncthing. Détecté si le PC a envoyé quoi que ce soit depuis la copie (condition `acknowledged`) | **À corriger** (anomalie 1), probabilité faible |
| (b) PC remis en arrière pendant un message appliqué en partie sur le téléphone | « Sans perte » | Perte si le PC modifie la note le premier (preuve 1, troisième test) | Remarque par sa rareté, corrigée par la même migration |

Les deux témoins passent avec un téléphone qui garde `sentRevision` / `seenRevision` : la migration Room 16 décidée le 2026-11-13
ferme les deux cas.

## Avis sur les 12 choix de la 23

| Choix | Avis |
| --- | --- |
| 1. Pas de migration Room 16 | **À changer** (fait : décision de l'utilisateur, `31d9999f`). Prendre les preuves 1 et 2 comme tests rouges et témoins, ajouter la variante « téléphone réel » à la simulation (preuve 3), reprendre `pairing-and-sync.mdx:83`. |
| 2. Format d'échange 2 | **Garder** : lisible par une version 1 (`READABLE_SINCE = 1`, champs ignorés), rien déduit face à une version 1 (`tells`). |
| 3. Trois mois | **Garder.** |
| 4. Date de l'oubli dans `devices.json` | **Garder.** |
| 5. `--trial` et `.notes-trial` | **Garder** ; un lien symbolique vers le vrai dossier est protégé par le contrôle de la base existante (`markTrialDirectory`). |
| 6. Droits d'un dossier existant gardés | **Garder.** |
| 7. Canal `FORGET` | **Garder** ; traiter la liste illisible (remarque 8, anomalie 2). |
| 8. Éditeur qui tient la note avant de la lire | **Garder** ; ajouter le test du chemin `setState` (remarque 5) ; traiter le widget (remarque 6). |
| 9. Trace gardée 10 minutes | **Garder.** |
| 10. `devices.json` illisible : liste vide, changements refusés | **À compléter** : le serveur ne doit pas répondre « non appairé » pendant ce temps (anomalie 2). |
| 11. Ligne « Clé des données » | **Garder.** |
| 12. Tests de preuve gardés comme non-régression | **Garder**, mais sortir `TransportReview22Test` de la suite parallèle (remarque 4). |

## Ce qui n'a pas été vérifié par cette revue

- Les courses du transport sous charge n'ont pas été rejouées en boucle (20 passages de la 23) ; seulement les deux suites complètes.
- Non lus ligne à ligne : l'intérieur des fusions (`TextMerge`, `ItemsMerge`, `SpanMerge`, `Diff`, `OrderMerge`), `SyncRunner`,
  `SyncConnection` hors diff, `MdnsResponder`, `KeyVault` hors diff, `AndroidDatabase`, `NotesImporter`, `BackupService`,
  l'interface ; `importZip` d'Android (inchangé par la 23).
- L'anomalie 1 n'a pas été jouée avec le vrai dossier public d'Android ni avec Syncthing : prouvée sur les magasins en mémoire du
  moteur commun, avec le comportement réel du téléphone (`keepsSent = false`, comme `AndroidSyncStore`).
- L'anomalie 2 n'a pas été jouée de bout en bout avec le téléphone : prouvée sur le transport réel (TLS, loopback) jusqu'au refus
  `UNPAIRED` ; la suite (`SyncManager.refused`) est lue.
- Les remarques 4 et 6 : suspicions, sans échec observé.
- Tests instrumentés d'Android, `backup-e2e.sh`, essai en Wi-Fi, tout ce qui demande le vrai bureau (portefeuille, polkit, barre
  système, notification, paquet installé), le Pixel 9a.

## Annexe : tests de preuve et essais à rejouer

Rien n'est commité. Pour rejouer : copier le fichier au chemin indiqué, lancer la commande, puis le supprimer (`git status` propre).
Avec `export JAVA_HOME=~/android-studio/jbr`.

### Preuves 1 et 2 : `SyncReview24Test` (anomalie 1, cas a et b, et leurs témoins)

Chemin : `shared/src/commonTest/kotlin/com/klaver/notes/shared/sync/engine/SyncReview24Test.kt`.
Commande : `./gradlew :shared:jvmTest --tests '*SyncReview24Test*'`. Résultat sur le code actuel : 5 tests, **3 rouges**
(`aPhoneCopyPutBack…LosesNothing`, `aPhoneCopyPutBackThenChanged…`, `aComputerPutBack…LosesNothing`, messages cités dans
l'anomalie 1), 2 verts (les témoins `control…`).

```kotlin
package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Preuves de la revue 24 (non commitées) : les deux cas laissés ouverts par la sous-étape 23 (pas
 * de migration Room 16), joués jusqu'au bout. À copier dans
 * shared/src/commonTest/kotlin/com/klaver/notes/shared/sync/engine/, puis
 * ./gradlew :shared:jvmTest --tests '*SyncReview24Test*'
 */
class SyncReview24Test {

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    /**
     * Cas (a) de la 23 : une copie ancienne de la base du téléphone (qui ne garde pas sentRevision)
     * est remise en place, puis le téléphone écrit assez pour dépasser ses anciennes révisions avant
     * la synchro suivante ; le PC n'a rien envoyé entre la copie et sa remise en place.
     */
    @Test
    fun aPhoneCopyPutBackAndWrittenPastItsRevisionsLosesNothing() = phoneCopy(keepsSent = false)

    /** Témoin : le même téléphone s'il gardait sentRevision / seenRevision (migration Room 16). */
    @Test
    fun controlPhoneCopyWithAPhoneThatKeepsSent() = phoneCopy(keepsSent = true)

    private fun phoneCopy(keepsSent: Boolean) {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), shopping)
        link.run()
        link.assertSettled()
        val copy = phone.copy()
        // Écrit sur le téléphone après la copie, reçu par le PC
        phone.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        link.sync()
        link.assertSettled()
        link.assertSameNotes()

        // La copie est remise en place ; l'utilisateur écrit (hors réseau) plus qu'avant
        link.putBack(phone, copy)
        copy.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        for (number in 20..26) copy.put(noteId(number), Note(title = "New $number"))
        assertTrue(copy.revision() > phone.revision(), "the revisions passed those of before")

        link.run()
        link.assertSettled()
        val onComputer = computer.note(noteId(1))?.body.orEmpty()
        val onPhone = copy.note(noteId(1))?.body.orEmpty()
        assertTrue(
            onComputer == onPhone,
            "both say up to date, but they differ:\n computer: $onComputer\n phone: $onPhone",
        )
    }

    /** La suite du même cas : le téléphone modifie de nouveau la note ; « Jam » survit-il ? */
    @Test
    fun aPhoneCopyPutBackThenChangedAgainKeepsWhatTheComputerHeld() {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent = false)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), shopping)
        link.run()
        val copy = phone.copy()
        phone.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        link.sync()
        link.assertSameNotes()

        link.putBack(phone, copy)
        copy.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        for (number in 20..26) copy.put(noteId(number), Note(title = "New $number"))
        link.run()
        // Le téléphone modifie de nouveau la note
        copy.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea\nButter", modifiedTimestamp = 90),
        )
        link.sync()
        link.assertSettled()
        link.assertSameNotes()
        val body = computer.note(noteId(1))?.body.orEmpty()
        assertTrue("Jam" in body, "what the computer held (Jam) is written over: $body")
    }

    /**
     * Cas (b) de la 23 : le PC est remis en arrière alors que le téléphone tenait un message de
     * notes appliqué en partie (une note du message attendait son éditeur). La 23 dit : « la note
     * reste sur le téléphone seul jusqu'à sa prochaine modification, sans perte ». Ici la
     * modification suivante est faite sur le PC.
     */
    @Test
    fun aComputerPutBackWhileThePhoneHeldAMessageInPartLosesNothing() = computerCopy(keepsSent = false)

    /** Témoin : le même téléphone s'il gardait seenRevision (migration Room 16). */
    @Test
    fun controlComputerCopyWithAPhoneThatKeepsSeen() = computerCopy(keepsSent = true)

    private fun computerCopy(keepsSent: Boolean) {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        computer.put(noteId(1), Note(title = "Open", body = "x"))
        computer.put(noteId(2), Note(title = "Groceries", body = "Milk"))
        link.run()
        link.assertSettled()
        val copy = computer.copy()

        // Le PC modifie les deux notes ; la 1 est ouverte dans l'éditeur du téléphone
        computer.put(noteId(1), Note(title = "Open", body = "x y"))
        computer.put(noteId(2), Note(title = "Groceries", body = "Milk\nCoffee"))
        phone.editing += noteId(1)
        link.sync()
        assertTrue(
            "Coffee" in phone.note(noteId(2))?.body.orEmpty(),
            "the note 2 of the message is written on the phone",
        )
        // Coupure ; le PC est remis tel qu'il était à la copie, puis on y modifie la note 2
        link.putBack(computer, copy)
        copy.put(noteId(2), Note(title = "Groceries", body = "Milk\nTea"))
        phone.editing -= noteId(1)
        link.run()
        link.sync()
        link.assertSettled()
        link.assertSameNotes()
        val body = phone.note(noteId(2))?.body.orEmpty()
        assertTrue("Coffee" in body, "what the phone alone still held (Coffee) is lost: $body")
    }
}
```

### Preuve 3 : la simulation des copies avec le téléphone réel

Le script modifie `SyncSessionSimulationTest.kt` (le téléphone du `Link` de `simulate()` ne garde rien, et le test compte les
scénarios en échec au lieu de s'arrêter au premier) ; le fichier est remis ensuite.

```bash
python3 -I simulation_phone_keeps_less.py "$PWD"
./gradlew :shared:jvmTest --tests '*SyncSessionSimulationTest.olderCopies*'
git checkout -- shared/src/commonTest/kotlin/com/klaver/notes/shared/sync/engine/SyncSessionSimulationTest.kt
```

Résultat : « 2 of 6000 scenarios fail: seed 2913 (no deletions): The devices don't hold the same notes: note…0001 ;
seed 1211 (deletions): The devices don't hold the same notes: note…2000 » (3,6 s). Sans le patch (deux appareils qui gardent
tout), la même simulation est verte dans les deux suites complètes.

```python
"""Revue 24 : la simulation des copies remises en place (SyncSessionSimulationTest), avec un
téléphone qui, comme Notes Android, ne garde ni sentRevision ni seenRevision.

Modifie le fichier du test (à remettre ensuite par git checkout) :
- le téléphone du Link de simulate() est MemorySyncStore(..., keepsSent = false) ;
- olderCopiesOfTheDataPutBackInAnyOrder compte les graines en échec au lieu de s'arrêter à la
  première, et échoue en donnant leur nombre et les premières.

Usage : python3 -I simulation_phone_keeps_less.py <dépôt>
puis   ./gradlew :shared:jvmTest --tests '*SyncSessionSimulationTest.olderCopies*'
"""
import sys

path = sys.argv[1] + "/shared/src/commonTest/kotlin/com/klaver/notes/shared/sync/engine/SyncSessionSimulationTest.kt"
text = open(path, encoding="utf-8").read()

old_link = """        val link =
            Link(
                options = options,"""
new_link = """        val link =
            Link(
                phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent = false),
                options = options,"""
assert text.count(old_link) == 1, "Link of simulate() not found"
text = text.replace(old_link, new_link)

old_test = """        repeat(4_000) { simulate(it, deletions = false, copies = true) }
        repeat(2_000) { simulate(it, deletions = true, copies = true) }"""
new_test = """        val failed = ArrayList<String>()
        repeat(4_000) {
            try {
                simulate(it, deletions = false, copies = true)
            } catch (e: Throwable) {
                failed += "seed $it (no deletions): " + e.message.orEmpty().lines().first()
            }
        }
        repeat(2_000) {
            try {
                simulate(it, deletions = true, copies = true)
            } catch (e: Throwable) {
                failed += "seed $it (deletions): " + e.message.orEmpty().lines().first()
            }
        }
        if (failed.isNotEmpty()) {
            throw AssertionError(
                "${failed.size} of 6000 scenarios fail:\\n" + failed.take(8).joinToString("\\n")
            )
        }"""
assert text.count(old_test) == 1, "olderCopiesOfTheDataPutBackInAnyOrder not found"
text = text.replace(old_test, new_test)
open(path, "w", encoding="utf-8").write(text)
print("patched", path)
```

### Preuve 4 : `TransportReview24Test` (anomalie 2)

Chemin : `shared/src/jvmCommonTest/kotlin/com/klaver/notes/shared/transport/TransportReview24Test.kt`.
Commande : `./gradlew :shared:jvmTest --tests '*TransportReview24Test*'`. Résultat : **rouge**, « the phone is told it was forgotten
(UNPAIRED) while the computer keeps it ». (Le fichier est rendu illisible par ses droits, `---------` : à lancer sous un
utilisateur qui n'est pas `root`.)

```kotlin
package com.klaver.notes.shared.transport

import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Preuve de la revue 24 (non commitée) : `devices.json` du PC illisible au lancement (sous-étape 23,
 * point 12 : « jamais réécrit, liste vide en attendant »). À copier dans
 * shared/src/jvmCommonTest/kotlin/com/klaver/notes/shared/transport/, puis
 * ./gradlew :shared:jvmTest --tests '*TransportReview24Test*'
 */
class TransportReview24Test {

    @Test
    fun aPhoneIsNotToldItWasForgottenWhileTheListOfTheComputerCanNotBeRead() {
        val folder = Files.createTempDirectory("review24").toFile()
        val file = File(folder, "devices.json")
        val computer = newDevice("Computer", DeviceKind.DESKTOP)
        val phone = newDevice("Phone", DeviceKind.PHONE)
        // Le PC a le téléphone dans sa liste
        FilePairedDeviceStore(file).save(
            PairedDevice.of(phone.identity.publicKey, "Phone", DeviceKind.PHONE)
        )
        // Le fichier ne peut pas être lu au lancement de l'app (droits, disque)
        Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("---------"))
        val unreadable = FilePairedDeviceStore(file)
        val server =
            SyncServer(
                computer,
                unreadable,
                RecordingListener(),
                0,
                InetAddress.getLoopbackAddress(),
                testTimings,
            )
        server.start()
        try {
            val phoneDevices =
                MemoryPairedDeviceStore(
                    listOf(
                        PairedDevice.of(computer.identity.publicKey, "Computer", DeviceKind.DESKTOP)
                            .copy(host = "127.0.0.1", port = server.port)
                    )
                )
            val client = SyncClient(phone, phoneDevices, testTimings)
            val refusal =
                try {
                    client.connect(phoneDevices.all().single()).close()
                    null
                } catch (e: RefusedException) {
                    e.refusal
                }
            // Le PC garde le téléphone dans son fichier…
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
            assertTrue(
                FilePairedDeviceStore(file).all().any { it.id == phone.id },
                "the computer keeps the phone",
            )
            // … mais lui dit qu'il l'a oublié : le téléphone retire alors le PC de sa liste
            // (SyncManager.refused, DevicesViewModel.forgottenBy)
            if (refusal == Refusal.UNPAIRED) {
                fail("the phone is told it was forgotten (UNPAIRED) while the computer keeps it")
            }
            assertEquals(null, refusal)
        } finally {
            server.stop()
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
            folder.deleteRecursively()
        }
    }
}
```

### Vérifications 5 à 8 : corrections de la 23 retirées le temps d'un essai

Script `mutations.sh <dépôt> M1|M2|M3|M4` : il change une ligne, lance le test, puis remet le fichier (`git checkout`). Sorties :
M1 `SyncReview22Test` 3 rouges sur 4 ; M2 `AndroidSyncStoreTest` 1 rouge ; M3 1 rouge (ligne 475) ; M4 `RestoreReview22Test`
2 rouges sur 2. Pour la remarque 5 (seulement le `hold(id)` de `setState`) :

```bash
sed -i 's/^            hold(id)$/            \/\/ hold(id)/' android/src/main/java/com/klaver/notes/presentation/viewmodel/edit/NoteModel.kt
./gradlew :android:testDebugUnitTest --tests '*AndroidSyncStoreTest*' --tests '*NoteModel*' --tests '*EditActivity*'
# BUILD SUCCESSFUL : rien ne le voit
git checkout -- android/src/main/java/com/klaver/notes/presentation/viewmodel/edit/NoteModel.kt
```

```bash
#!/usr/bin/env bash
# Revue 24 : retire, le temps d'un essai, une partie d'une correction de la 23 et lance le test qui
# doit alors échouer ; remet le fichier (git checkout) après chaque essai.
# Usage : mutations.sh <dépôt> <M1|M2|M3|M4> ; sortie des tests dans le dossier de ce script.
set -u
REPO=$1
WHICH=$2
OUT=$(cd "$(dirname "$0")" && pwd)
export JAVA_HOME=~/android-studio/jbr
cd "$REPO" || exit 2
case $WHICH in
M1)
    # SyncSession.onHello : acknowledgeLost aussi après une remise à zéro (correctif 1 de la 23 retiré)
    FILE=shared/src/commonMain/kotlin/com/klaver/notes/shared/sync/engine/SyncSession.kt
    sed -i 's/^        if (!again) {$/        if (true) {/' "$FILE"
    grep -n "if (true) {" "$FILE"
    ./gradlew :shared:jvmTest --tests '*SyncReview22Test*' --rerun -x installLocalGitHooks >"$OUT/M1.log" 2>&1
    ;;
M2)
    # AndroidSyncStore.applyIncoming : plus de contrôle de la note tenue dans la transaction
    FILE=android/src/main/java/com/klaver/notes/data/sync/AndroidSyncStore.kt
    sed -i '/if (sync != null \&\& sync.noteId in NotesBeingEdited) return@withTransaction false/d' "$FILE"
    git diff --stat
    ./gradlew :android:testDebugUnitTest --tests '*AndroidSyncStoreTest*' -x installLocalGitHooks >"$OUT/M2.log" 2>&1
    ;;
M3)
    # NoteModel : la note n'est plus tenue avant d'être lue (prefetch et setState)
    FILE=android/src/main/java/com/klaver/notes/presentation/viewmodel/edit/NoteModel.kt
    sed -i 's/^        hold(id)$/        \/\/ hold(id) (revue 24 : retiré)/; s/^            hold(id)$/            \/\/ hold(id) (revue 24 : retiré)/' "$FILE"
    git diff --stat
    ./gradlew :android:testDebugUnitTest --tests '*AndroidSyncStoreTest*' -x installLocalGitHooks >"$OUT/M3.log" 2>&1
    ;;
M4)
    # NotesRestore : identités décidées hors de la transaction (contrôle « known » retiré)
    FILE=desktop/src/main/kotlin/com/klaver/notes/desktop/backup/BackupArchive.kt
    sed -i 's/^                    if (known.isNotEmpty()) return@writeBlocking known$/                    if (false \&\& known.isNotEmpty()) return@writeBlocking known/' "$FILE"
    git diff --stat
    ./gradlew :desktop:test --tests '*RestoreReview22Test*' -x installLocalGitHooks >"$OUT/M4.log" 2>&1
    ;;
esac
echo "exit=$?"
git checkout -- "$FILE"
git status --short
```
