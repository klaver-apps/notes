# 23 Corrections de la deuxième revue

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (décision de l'utilisateur :
> tout corriger). Modèle : `fable` / `high` (choix de l'utilisateur). Dépend de : 22. Statut : tableau de la spec. Une revue sans
> contexte par **opus** suivra.

## Objectif

Corriger les 7 anomalies et les 5 remarques du [rapport de la deuxième revue](22-rapport-revue.md). Les **8 tests de preuve** déjà
commités avec `@Ignore("Revue 22, anomalie N")` sont les tests rouges de départ : retirer leur `@Ignore`, constater l'échec, corriger,
constater le succès (règle en tête de `CLAUDE.md`). Ajouter un test rouge pour ce qui n'en a pas encore.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration » et « Règles communes à tous les sous-agents »
3. **En entier** : [22-rapport-revue.md](22-rapport-revue.md), [22-revue-2.md](22-revue-2.md), puis [21-corrections-revue.md](21-corrections-revue.md),
   [04](04-shared-modeles-fusion.md), [05](05-transport-appairage.md), [07](07-synchro-bidirectionnelle.md) (notes du sous-agent)

## À corriger

Pertes de contenu (priorité) :

1. **Ancienne copie de la base remise en place puis modification écrasée** (`SyncSession.kt`, `acknowledgeLost` après la remise à zéro ;
   `acknowledgedRevision` gonflée qui purge des traces trop tôt).
2. **Note reçue pendant que son éditeur s'ouvre sur le téléphone, écrasée** (`EditActivity.kt`, `NoteModel.kt`, `AndroidSyncStore.kt`) :
   la note doit être tenue dès la lecture, ou l'écriture doit refaire le contrôle (aucune fenêtre entre lecture et tenue). Critère de la
   spec : une modification simultanée ne perd aucun contenu.
3. **Note reçue pendant la restauration d'une sauvegarde sur le PC, écrasée** (`BackupArchive.kt`) : décision d'identité et écriture
   cohérentes avec la synchro (transaction, ou contrôle de révision à l'écriture).

Courses (cause des tests fragiles) :

4. **Appairage accepté des deux côtés, « échec » sur l'un** (`PairingSession.kt`).
5. **Canal ouvert par un serveur déjà arrêté** (`SyncServer.kt`) ; `TransportTest.aChannelCutIsToldToBothEnds` doit devenir stable.
6. **« Oublier » ne prévient pas le PC quand un autre canal vient de prendre la place** (`SyncClient.kt`, `SyncConnection.kt`) ;
   `DevicesViewModelTest.forgettingADevice…` doit devenir stable.
7. **Oublié par le PC sur un canal ouvert : le téléphone retire le PC sans message** (`SyncConnection.kt`, `DevicesViewModel.kt`) ;
   `DevicesViewModelTest.deviceThatHasForgottenThisPhoneIsRemovedAndTold` doit devenir stable.

Remarques :

8. **Ce qui est gardé pour un appareil oublié n'est jamais effacé** (et part dans les sauvegardes Android) : ajouter une limite sûre
   (délai d'expiration, ou effacement à l'oubli définitif) sans rouvrir le défaut corrigé par la 21 (note supprimée qui revient au
   réappairage) ; exclure des sauvegardes ce qui n'y a pas sa place. Choix à noter.
9. **Images des notes masquées encore en mémoire** (`EditorAttachments.kt` sans `keep = false` ; miniature mise en cache avant le
   masquage).
10. **Vrai dossier ou dossier d'essai décidé par l'emplacement seul** (`NotesStorage.kt`) : rendre la distinction explicite et sûre
    (par exemple marque dans le dossier d'essai créée par les scripts et les tests), pour que de vraies notes dans un `--data-dir` ne
    soient pas ouvertes à `data dump`.
11. **`prepareDataDirectory` remet en `rwx------` un dossier existant qu'il n'a pas créé** (`DataDirectory.kt`) : ne toucher qu'aux
    dossiers de l'app.
12. **Divers** du rapport : `devices.save` après un `remove` concurrent, `devices.json` illisible donnant une liste vide (ne jamais
    perdre les appairages en silence), `notes.last()` sur une liste vide, `drop(1)` des reverrouillages, « Annuler » d'une suppression
    sous une nouvelle identité, deux canaux ouverts au même instant.

Choix de la 21 à compléter selon l'avis de la revue : dire dans les réglages du PC que la clé a été déplacée dans le portefeuille
(`master.key` supprimé).

## Preuve de stabilité

Pour les tests liés aux courses (4 à 7 et les tests fragiles cités), montrer qu'ils passent **en boucle sous charge** (au moins 20 passages
de la classe entière pendant une compilation Gradle en parallèle), là où ils échouaient avant.

## Téléphones

Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, mais garder « Essai17d », ses notes et l'appairage « laptop ». **Pixel 9a
(`$PIXEL9A_SERIAL`) : aucune commande.** Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Réseau parfois instable : mesurer avant
d'accuser l'app ; sinon le câble. Pas d'app avec icône sur le bus de la session.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Chaque point corrigé avec son test rouge avant / vert après ; plus aucun `@Ignore("Revue 22…")`.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert deux fois de suite ; preuve de stabilité ci-dessus.
- `scripts/sync-e2e.sh --usb --window` complet vert ; build installé sur le Pixel 7.

## Actions de l'utilisateur

Aucune pendant la sous-étape.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change.
- Commits intermédiaires `wip: …` réguliers ; un commit par point ou groupe de points ; `./gradlew ktfmtFormat` ; messages en français,
  lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (point par point, « échoue avant / passe après ») ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

### Avancement

- [x] 1. **Ancienne copie de la base remise en place** (moteur `SyncSession`, base du PC schéma 3).
  - Correctif de la revue : `acknowledgeLost` n'est plus appelé après une remise à zéro, et n'accuse jamais au-delà de
    `store.revision()`. `SyncReview22Test.whatIsWrittenAfterAnOlderCopyOfTheDatabaseIsPutBackIsKept` : rouge avant (« Milk Bread
    Eggs Jam »), vert après.
  - **Trois autres chemins du même défaut**, trouvés en écrivant les tests, tous rouges avant et verts après :
    1. la copie remise en place a tellement été modifiée que ses révisions ont dépassé celles que l'autre appareil avait reçues :
       plus rien dans les deux `hello` ne le disait, ce qui avait été écrit sous ces révisions n'était jamais envoyé puis était
       écrasé (`…IsKeptOnceItsRevisionsPassedThoseOfBefore`, `…WithAPhoneThatKeepsLess`, et sur de vraies bases du PC
       `SyncSynchronisationTest.anOlderCopyOfTheDataFolderPutBackAndWrittenSinceLosesNothing`). Corrigé : chaque appareil garde
       jusqu'où il a **envoyé** (`SyncPeerState.sentRevision`, écrit avant l'envoi) ; l'autre ne peut rien tenir au-delà ;
    2. l'appareil revenu en arrière avait reçu puis accusé des changements qu'il n'a plus : l'autre le prenait pour à jour et
       écrasait (simulation, graine 353). Corrigé : `SyncHello.acknowledged`, comparé à ce que l'appareil a reçu ;
    3. un message de notes appliqué en partie (une note attend son éditeur) : l'appareil tient des versions au-delà de son
       `receivedRevision` (simulation, graine 1211). Corrigé : `SyncPeerState.seenRevision` (`IncomingPlan.seenUpTo`).
  - Les deux appareils regardent les mêmes nombres, chacun de son côté, et arrivent à la même conclusion (tout recomparer, sans
    base : rien de perdu). Format d'échange **2** (`SyncHello.sent`, `seen`, `acknowledged` : information qu'une version 1
    ignore ; rien n'est déduit face à une version 1).
  - Nouvelle simulation `SyncSessionSimulationTest.olderCopiesOfTheDataPutBackInAnyOrder` (6 000 scénarios dans la suite,
    120 000 lancés une fois sans échec) : un des deux appareils est remis tel qu'il était plus tôt (`MemorySyncStore.copy`),
    n'importe quand ; à la fin mêmes notes, rien de perdu hors ce que l'appareil revenu en arrière avait écrit seul.
  - **Une session à la fois par appareil**, des deux côtés (`SyncService.sessionLocks`, `SyncManager.sessionLocks`) : sans cela
    deux sessions du même appareil qui se chevauchent verraient bouger ces nombres et concluraient à tort à une copie remise
    en place. C'est aussi le point 12 « deux canaux ouverts au même instant ».
  - Base du PC : schéma **3** (`Device.sentRevision`, `Device.seenRevision`, `desktop/schemas/3.sql`). Android : ces deux
    repères ne sont pas gardés (voir « Choix à vérifier », 1).
- [x] 2. **Note reçue pendant que son éditeur s'ouvre sur le téléphone.**
  - `NoteModel.prefetch` et `setState` tiennent la note (`hold`) **avant** de la lire, et la lisent dans une transaction
    (`BaseNoteDao.getForEditing`) ; `AndroidSyncStore.applyIncoming` regarde de nouveau, dans sa transaction, si une note du
    plan est tenue, et refuse alors (la session recalcule, la note attend l'éditeur). Aucune fenêtre : soit la transaction de
    la synchro passe avant la lecture de l'éditeur (il lit la version reçue), soit après (elle voit la note tenue).
  - Même contrôle à l'écriture dans `MemorySyncStore` et `DesktopSyncStore` (deuxième fenêtre, dans le moteur).
  - Tests : `AndroidSyncStoreTest` « a note received while its editor opens is not written over », réécrit avec le **vrai
    éditeur** (`EditActivityViewModel` : `prefetch`, synchro, `setState`, saisie, `saveNote`, fermeture) : rouge avant
    (« Zéro Un Deux », « Trois » perdu), vert après ; « a note opened in its editor while its merge is computed is not
    written » : rouge avant (écrite sous l'éditeur), vert après ; `SyncReview22Test.aNoteOpenedInItsEditorWhile…` : rouge
    avant, vert après.
- [x] 3. **Note reçue pendant la restauration d'une sauvegarde sur le PC** (`NotesRestore.restore`) : l'identité est décidée
  dans la transaction qui écrit. Une note arrivée entre-temps sous une identité que la sauvegarde devait garder (ou supprimée
  entre-temps) n'est jamais écrasée : la note de la sauvegarde devient une autre note (nouvelle identité, copie à elle de
  chacun de ses fichiers), ou est écartée si c'est un doublon. Les étiquettes connues sont lues dans la même transaction.
  `RestoreReview22Test` : 2 tests (sans et avec fichier) rouges avant (« the note received was written over by the backup »),
  verts après.
- [x] 4. **Appairage accepté des deux côtés, « échec » sur l'un** (`PairingSession`) : à la fin du canal, la session conclut
  d'après les réponses connues (deux « oui » : appairé) au lieu de « échec ». `TransportReview22Test.aPairingAcceptedOnBoth…` :
  rouge avant (« round 40: PAIRED / FAILED, round 298 » sur 300), vert après.
- [x] 5. **Canal ouvert par un serveur déjà arrêté** (`SyncServer`) : drapeau `stopped` posé par `stop()` avant toute fermeture,
  regardé après `accept()`, après le premier message, dans `connected()` et dans `pair()`. `…noChannelIsOpenedOnceTheServerIsStopped` :
  rouge avant (un canal ouvert après `stop()` environ une fois sur deux), vert après.
- [x] 6. **« Oublier » ne prévenait pas le PC quand un autre canal du téléphone prenait la place** : le téléphone prévient
  maintenant sur un canal fait pour cela (`ChannelPurpose.FORGET` : le PC retire le téléphone, répond, rien d'autre ne passe),
  qu'aucun autre canal ne ferme, et `forget` attend la réponse. Un PC d'avant répond `OTHER` : il est prévenu comme avant, sur
  un canal, rouvert une fois si le PC l'a fermé avant le message (`unpairAndClose` dit maintenant s'il a pu le dire).
  `…aPhoneThatForgetsTheComputerTellsItWhileOtherChannelsOfThePhoneComeAndGo` (le vrai `forget` pendant que d'autres canaux du
  téléphone vont et viennent, 100 fois sous charge) : rouge avant (le PC garde le téléphone 40 fois sur 100), vert après.
- [x] 7. **Oublié par le PC sur un canal ouvert : le téléphone le dit** : `SyncClient.addForgottenListener` (appelé quand
  l'appairage vient d'être retiré parce que l'autre appareil l'a dit sur un canal ouvert, jamais pour un appareil que le
  téléphone est lui-même en train d'oublier) ; `DevicesViewModel` affiche le message, `SyncManager.forgotten` l'émet quand la
  synchro de l'app tient le canal. `DevicesViewModelTest.deviceThatForgetsThisPhoneOnAnOpenChannelIsToldToo` : rouge avant
  (« never told »), vert après ; `SyncManagerTest` « a computer that forgot the phone… » attend maintenant le message.
- [x] 12 (en partie, avec les points 1, 6 et 7) :
  - **`devices.save` après un `remove` concurrent** : `PairedDeviceStore.update` (ne change que l'appareil encore appairé), dans
    `SyncServer.connected` et `SyncClient.connect` ; test `TransportTest.whatIsKeptOfADeviceForgottenMeanwhile…`.
  - **`devices.json` illisible** : un fichier présent mais illisible n'est plus jamais réécrit (liste vide en attendant, tout
    changement refusé par une `IOException`, relu à la demande suivante) ; `PairedDevicesTest.aFileThatCanNotBeReadNowIsNeverWrittenOver`.
    Un fichier au contenu incompréhensible reste copié en `.unreadable` puis repart de zéro (comme avant).
  - **Deux canaux ouverts au même instant** (tâche de fond et app ouverte) : une session à la fois par appareil
    (`SyncManager.sessionLocks` ; la tâche attend la session de l'app en cours d'ouverture, ou tient le verrou pour la sienne).
    `SyncManagerTest` « the job and the open app never synchronise with the same device at the same time » : rouge avant
    (« round 0 » : la tâche perdait son canal), vert après (3 passages).
  - Test fragile trouvé au passage : `SyncServiceTest.pairedDevicesAreStillThereAfterARestart` acceptait l'appairage avant que
    le PC ne l'ait affiché (rouge sous charge) : il attend maintenant la demande.
- [x] 8. **Ce qui est gardé pour un appareil oublié** :
  - **Délai d'expiration de trois mois** (`FORGOTTEN_DEVICE_KEPT_MILLIS`, 90 jours) : la liste des appareils
    (`devices.json`, code commun `PairedDeviceStore`) garde quand un appareil a été oublié (`forgotten`, retiré s'il est
    appairé de nouveau) ; passé le délai, ce que la base gardait pour lui est effacé (`resetDevice` sur le PC, `forgetDevice`
    sur Android, dans `purgeTraces` : au lancement, à chaque changement des appareils, à chaque synchro terminée) et ne retient
    plus la purge des traces. Un appareil gardé par une version d'avant est compté comme oublié à partir de maintenant. Réappairé
    dans les trois mois : rien ne change (défaut de la 21 toujours corrigé). Après : tout est recomparé, sans perte (une
    note supprimée définitivement entre-temps revient de l'autre appareil). Tests : `PairedDevicesTest` (2),
    `SyncSynchronisationTest.whatIsKeptForAForgottenPhoneIsErasedAfterThreeMonths` (rouge quand rien n'est effacé, vert après ;
    réappairé ensuite, rien n'est perdu), `SyncManagerTest` « what is kept for a computer forgotten is erased after three
    months ». Texte du dialogue « Oublier » complété (en, fr : « dans les trois mois »).
  - **Sauvegardes d'Android** : la copie de la base mise dans une sauvegarde ou un export (`copyDatabaseForBackup`) n'a plus
    `SyncDevice`, `SyncNoteBase` ni `PendingAttachment` (vidées, puis `VACUUM` pour que rien ne reste dans les pages libres) ;
    les identités des notes et des étiquettes restent. `BackupWithoutDeviceStateTest` : rouge avant (« SyncDevice expected 0
    but was 1 »), vert après (le texte d'une base n'est plus dans le fichier ; restaurée, la note garde son identité).
    Les sauvegardes du PC n'ont jamais contenu ces lignes.
- [x] 9. **Images des notes masquées en mémoire** :
  - éditeur : les caches d'images de l'éditeur (`AttachmentsController.thumbnails`, `bigImages`) ne gardent rien tant que la
    note est masquée (`Thumbnails(mayKeep = { !state.note.hidden })` : lues à chaque fois, et ce qui était gardé est oublié
    dès qu'elle est masquée) ; `ThumbnailsTest.theImagesOfAHiddenNoteAreNeverKept` ;
  - miniature en cache avant le masquage : toute écriture d'une note masquée (écran, éditeur, synchro) donne les noms de ses
    images (`NotesDatabase.hiddenImages`, rempli par `NotesWriter.putNote`), que le cache des cartes oublie
    (`Thumbnails.forget`, branché dans la fenêtre). `HiddenNotesScreenTest.theImagesOfANoteHiddenAfterItWasShownAreForgotten` :
    rouge avant (image encore en cache après 10 s), vert après.
- [x] 12 (suite) : **`drop(1)` des reverrouillages** (`MainModel`) : le compteur est lu à la création du modèle, tout
  reverrouillage survenu depuis est vu, même avant le début de la collecte. Pas de test : la fenêtre est théorique (la collecte
  démarre à la création du modèle, avant toute navigation du même fil), aucun ordre réel ne la montre.
- [x] 10. **Dossier d'essai explicite** : un dossier n'est un dossier d'essai que s'il porte la marque `.notes-trial`
  (`NotesStorage.isTrialDirectory`), posée par la nouvelle option **`--trial`** (seulement sur un dossier neuf, jamais le
  dossier par défaut de l'utilisateur ni un dossier qui contient déjà une base sans la marque : code de sortie 2), par les
  scripts (`sync-e2e.sh`, `backup-e2e.sh`), par `captureWindow` et par les tests. Tout autre dossier, où qu'il soit, est
  celui d'un utilisateur : `data dump`, `pairing open | accept`, les commandes d'essai et `--sample-data` y sont refusés.
  `ControlSocketTest.aFolderGivenByDataDirIsTheDataOfAUserUnlessItIsMarkedForTrials` : rouge avec l'ancienne règle (le dump
  sort « Codes de la maison »), vert après ; `NotesStorageTest.aFolderOfATrialIsMarked…`. L'emplacement ne décide plus que de
  l'endroit de la clé par défaut (portefeuille pour le dossier par défaut seulement : un essai n'y touche jamais).
- [x] 11. **`prepareDataDirectory` ne change que les droits des dossiers de l'app** : le dossier de données est fermé
  (`rwx------`) s'il vient d'être créé ou si c'est le dossier par défaut ; un dossier existant donné par `--data-dir` garde
  ses droits. Les sous-dossiers `attachments`, `sync`, `logs` sont créés en `rwx------` ; ceux qui existaient ne sont
  refermés que dans un dossier de l'app (créé par elle, par défaut, ou qui contient déjà sa base).
  `NotesStorageTest.aFolderTheAppDidNotMakeKeepsItsRights` : rouge avec l'ancienne règle (`rwx------` au lieu de
  `rwxrwxr-x`), vert après.
- [x] Choix 2 de la 21, **clé déplacée dans le portefeuille** : Réglages › Avancé affiche une ligne « Clé des données »
  (gardée dans un fichier, gardée par le portefeuille, ou « Déplacée de son fichier vers le portefeuille du bureau (KDE
  Wallet) : sans ce portefeuille, les données de cet ordinateur ne peuvent plus être lues. »). Le fait est gardé dans
  `key.json` (`movedFromFile`) : dit à chaque lancement, pas seulement au journal de celui du déplacement.
  `SettingsScreenTest.theAdvancedSettingsSayWhereTheKeyOfTheDataIs`, `KeyVaultTest`. 4 chaînes `desktop_data_key*` (en, fr).
- [x] 12 (fin) :
  - **`notes.last()` sur une liste vide** : `AndroidSyncStore.changesSince` ne dit plus « d'autres notes ont changé » sans en
    donner une (une page entière de lignes de suivi sans note est passée) ; le moteur vérifie ce contrat par un message clair.
    `AndroidSyncStoreTest` « changes of notes that are gone never stop the notes after them » : rouge avant, vert après.
  - **« Annuler » d'une suppression sous une nouvelle identité** (Android) : la trace d'une note supprimée définitivement est
    gardée au moins 10 minutes (`SyncManager.Timings.undoKeptMillis`), même quand tous les appareils ont la suppression ;
    « Annuler » rend alors la note sous son identité. `SyncManagerTest` « a note given back by Undo after its deletion was
    synchronised is the same note » : rouge avant (autre identité), vert après.

### Preuve de stabilité (courses 4 à 7 et tests fragiles)

- **Avant** (code de `ce798b6b`, tests de preuve sans leur `@Ignore`, charge du test lui-même : trois fils actifs par
  processeur) : `aPairingAcceptedOnBothDevicesIsPairedOnBoth` 2 « PAIRED / FAILED » sur 300 ;
  `noChannelIsOpenedOnceTheServerIsStopped` un canal ouvert après `stop()` plus d'une fois sur deux ;
  `aPhoneThatForgetsTheComputerTellsIt…` (le vrai `forget`) 40 oublis non dits sur 100 ;
  `DevicesViewModelTest.deviceThatForgetsThisPhoneOnAnOpenChannelIsToldToo` rouge (« never told ») ; `SyncManagerTest`
  « the job and the open app… » rouge dès le premier tour.
- **Après** : **20 passages sur 20 verts** des classes entières, en boucle (`--rerun`), pendant qu'un autre worktree
  (`../Notes-23loop`, retiré ensuite) recompilait `:desktop`, `:shared` et `:android` en boucle (`--rerun-tasks`, 25
  compilations pendant la série ; charge moyenne de 20 à 35 sur 12 cœurs, 68 à 97 s par passage) :
  `TransportTest`, `TransportReview22Test`, `PairedDevicesTest` (36 tests, 0 échec sur 20 passages) et
  `DevicesViewModelTest`, `SyncManagerTest` (26 tests, 0 échec sur 20 passages). Les deux tests que la 21 et la 22 donnaient
  fragiles (`TransportTest.aChannelCutIsToldToBothEnds`, `DevicesViewModelTest.forgettingADevice…` et
  `deviceThatHasForgottenThisPhoneIsRemovedAndTold`) : 0 échec.
- Script : `loop.sh` et `load.sh` du scratchpad de la session (non commités).

### Trouvé par les suites complètes de fin (tests fragiles, corrigés)

- `HiddenNotesScreenshotTest.hiddenNotesDark` rouge une fois : l'image de la carte d'une note masquée est lue à chaque fois hors
  du fil de l'interface (jamais gardée, sous-étape 21), la capture est partie sans elle. Le test attend l'image (`b6639e9c`).
- `SyncSynchronisationTest.aBackupRestoredOnASynchronisedComputer…` rouge une fois : `SyncService.awaitSettled` (commande
  `sync wait`, tests) pouvait répondre « à jour » avant que la session n'ait vu le changement tout juste écrit. Les sessions
  regardent la base avant d'attendre (`c9300efc`) ; 3 passages de la classe puis les deux suites complètes : vert.
- `SyncServiceTest.pairedDevicesAreStillThereAfterARestart` (voir le point 12).

### Vérifications finales (code de `c9300efc`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check
  :desktop:verifyRoborazziJvm --continue`, résultats de tests effacés avant chaque passage : **vert deux fois de suite** (720 s
  puis 709 s) : Android **810** tests, `:shared` **227 + 227**, `:desktop` **725**, 0 échec, 0 ignoré ; `ktfmtCheck` et
  `checkArdoiseSources` verts ; images : une seule réenregistrée, voulue (`DevicesScreenTest/05_forget` d'Android, texte du
  dialogue « Oublier »). Avant ces deux passages : un passage rouge sur cette seule image, puis deux passages rouges chacun sur un
  test fragile (ci-dessus), corrigés.
- Plus aucun `@Ignore` de la revue 22 (`git grep` : aucun dans `:shared` ni `:desktop`, aucun « Revue 22 » ignoré sur Android).
- Preuve de stabilité : 20 passages sur 20 (ci-dessus).
- `ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` : **102 vérifications réussies, 0 en échec**, code 0
  (app PC lancée avec `--trial`, appairage, « Oublier » par le canal `FORGET`, format 2). `scripts/backup-e2e.sh` (sans
  `--reset-phone`) : tout passe (la sauvegarde du téléphone, sans l'état des appareils, est restaurée par le PC : mêmes notes,
  mêmes identités).
- Build de `c9300efc` installé sur le Pixel 7 (par `--build`) ; il garde ses 7 notes, la liste « Essai17d » et l'appairage
  « laptop ». Aucune commande sur le Pixel 9a (non branché), aucune capture d'écran, aucune app sur le bus de la session.
- Site Docusaurus construit sans lien cassé (`NO_UPDATE_NOTIFIER=1 npm run build`). `:desktop:packageDebian` non relancé (hors
  des conditions de succès ; le paquet ne change pas de contenu, seule l'option `--trial` s'ajoute au lanceur).
- Worktree temporaire `../Notes-23loop` (charge des boucles) retiré ; `../Notes-essai` laissé.

### Ce que la suite doit savoir

- **Essais** : lancer l'app PC avec `--trial` sur un dossier neuf (`CLAUDE.md`). Les anciens dossiers d'essai (`/tmp/notes-essai`,
  `/tmp/notes-essai-2`…) n'ont pas la marque : les supprimer ou y créer `.notes-trial`.
- **Base du PC en schéma 3** : un dossier ouvert par ce build ne se rouvre pas avec un build d'avant (« base plus récente »).
  Le worktree `../Notes-essai` (1aadaabd) ne peut donc plus ouvrir un dossier passé par `main`.
- **Format d'échange 2** : compatible avec le 1 ; les deux apps sont à mettre à jour ensemble pour que la détection d'une copie
  ancienne joue.
- Non traité, vu au passage : les widgets d'Android cochent un élément en relisant puis réécrivant la liste sans la déclarer
  tenue (fenêtre de quelques millisecondes avec la synchro, non mesurée) ; le renommage d'une étiquette reçu pendant qu'une note
  est ouverte reste la limite connue de la 07.

## Questions pour l'utilisateur

Aucune question bloquante. À décider avec les « Choix à vérifier » : les points 1 (migration Room 16 ou non), 3 (trois mois) et
5 (option `--trial`).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Point 1 : le téléphone ne garde pas `sentRevision` ni `seenRevision`** (pas de migration Room 16, la base d'Android reste
   en version 15). Le PC les garde (schéma 3). Ce qui est détecté : toute copie ancienne de la base **du PC** remise en place,
   même modifiée au point de dépasser ses anciennes révisions (le cas réel : sauvegarde du système, instantané), et, des deux
   côtés, un appareil revenu en arrière qui avait accusé ce qu'il n'a plus. Ce qui ne l'est pas : (a) une copie ancienne de la
   base **du téléphone**, modifiée au point de dépasser ses anciennes révisions avant la synchro suivante (l'app ne remet jamais
   sa base en arrière : une restauration ajoute des notes, un téléphone remis à neuf a une autre identité ; il faudrait remplacer
   le fichier à la main) ; (b) le PC remis en arrière alors que le téléphone tenait, à la dernière coupure, un message de notes
   appliqué en partie (une note du message attendait son éditeur) : la note reste sur le téléphone seul jusqu'à sa prochaine
   modification, sans perte. Pour fermer (a) et (b) : une migration Room 16 (deux colonnes à `SyncDevice`, `AndroidDatabase` du
   PC et les deux sauvegardes de référence à refaire). Non fait : coût et risque d'une migration pour deux cas hors d'usage.
2. **Point 1 : format d'échange 2** (`SyncHello.sent`, `seen`, `acknowledged`), lisible par une version 1 ; face à une version 1,
   rien n'est déduit de ces champs (comportement d'avant). Aucune version 1 n'est en usage réel.
3. **Point 8 : trois mois** (90 jours) avant d'effacer ce qui est gardé pour un appareil oublié ; texte du dialogue « Oublier »
   complété en anglais et en français (les autres langues gardent l'ancien texte, sans le délai). Où le changer :
   `FORGOTTEN_DEVICE_KEPT_MILLIS` (`PairedDevices.kt`). Pas de bouton « oublier pour de bon » : le délai suffit, et un bouton de
   plus à expliquer.
4. **Point 8 : `devices.json` garde la date de l'oubli** (champ `forgotten`, ignoré par une version d'avant) plutôt qu'une
   colonne dans les bases : même code des deux côtés, pas de migration.
5. **Point 10 : option `--trial` et marque `.notes-trial`.** Les essais (scripts, agents, `CLAUDE.md`) lancent l'app avec
   `--trial` sur un dossier neuf. Un dossier d'essai fait avant (par exemple `/tmp/notes-essai`) n'a pas la marque : le supprimer
   ou y créer le fichier. La clé reste décidée par l'emplacement (portefeuille pour le dossier par défaut seulement), pour qu'un
   essai lancé sans `--trial` ne touche jamais au portefeuille ; un utilisateur qui garde ses notes dans un `--data-dir` a donc
   sa clé dans un fichier, sauf `--key-store wallet` (dit dans la documentation).
6. **Point 11 :** un dossier existant donné par `--data-dir` garde ses droits, même à lui seul ; seuls ses sous-dossiers
   `attachments`, `sync`, `logs` sont fermés (créés par l'app, ou dans un dossier qui contient déjà sa base).
7. **Point 6 : canal `FORGET`** : nouveau but de canal du transport, sans changer sa version (un PC d'avant répond « refus
   autre », le téléphone le prévient alors comme avant). `SyncClient.forget` attend la réponse du PC avant de retirer
   l'appairage (un aller-retour de plus, quelques millisecondes).
8. **Point 2 : l'éditeur d'Android tient la note avant de la lire** plutôt que de fusionner à l'enregistrement comme le PC
   (proposition 1 de la revue) : fusionner aurait demandé de réécrire l'état de l'éditeur (vues, curseur, historique). La
   lecture passe par une transaction de plus (`getForEditing`), qui attend l'écriture en cours.
9. **Point 12 : la trace d'une note supprimée définitivement est gardée 10 minutes** sur le téléphone, même quand le PC a la
   suppression (`SyncManager.Timings.undoKeptMillis`), pour que « Annuler » rende la même note.
10. **Point 12 : `devices.json` illisible** (erreur de lecture) : la liste est vide tant qu'il l'est, et tout appairage ou oubli
    est refusé (message d'échec) au lieu d'écraser le fichier. Un fichier au contenu incompréhensible repart toujours de zéro,
    copié en `.unreadable`.
11. **Choix 2 de la 21 :** ligne « Clé des données » dans Réglages › Avancé (4 textes, en et fr), affichée dès qu'un `key.json`
    existe.
12. **Tests de preuve** : `SyncReview22Test`, `TransportReview22Test`, `RestoreReview22Test` gardent leur nom et deviennent des
    tests de non-régression. `TransportReview22Test` occupe tous les processeurs environ 40 s (300 appairages, 300 arrêts,
    100 oublis sous charge) : c'est lui qui prouve les courses.

### Statut

`done` : les 7 anomalies, les 5 remarques et le choix 2 de la 21 sont corrigés, chacun avec son test (rouge avant, vert après ;
le `drop(1)` sans test, fenêtre théorique). Commits de `0ddfe067` à celui de la fin de sous-étape, non poussés.
