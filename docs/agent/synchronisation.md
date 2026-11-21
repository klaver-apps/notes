# Synchronisation

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Le moteur est dans `:shared` (`sync/engine` : `SyncSession`, `SyncStore`, `SyncRunner`), branché sur Room (`AndroidSyncStore`,
`SyncManager`, `SyncWorker`) et sur la base du PC (`DesktopSyncStore`, dans `SyncService`).

```bash
# Tests du moteur (dont les simulations : deux appareils, n'importe quel ordre, coupures) et des deux branchements
./gradlew :shared:jvmTest --tests '*engine*' :shared:testAndroidHostTest --tests '*engine*'   # allTests ne prend pas --tests
./gradlew :desktop:test --tests '*SyncSynchronisationTest*' --tests '*SyncHeadlessTest*'
./gradlew testDebugUnitTest --tests '*AndroidSyncStoreTest*' --tests '*SyncManagerTest*' --tests '*Migration1?Test*' \
  --tests '*SyncPhoneMarksTest*'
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
- **Anciennes limites, fermées par la base 16 d'Android** (décision D33 de `feat/document-scanning`, 2026-11-21) : jusque-là le
  téléphone ne gardait ni `sentRevision` ni `seenRevision` (sous-étape 25 : pas de migration Room 16), et un changement pouvait se
  perdre quand (a) le fichier de la base **du téléphone** était remplacé par une copie plus ancienne puis réécrit au-delà de ses
  anciennes révisions avant la synchro suivante, ou (b) les données du PC étaient remises en arrière alors que le téléphone tenait
  un message appliqué en partie (une note du message était ouverte). Le téléphone garde maintenant les deux repères
  (`SyncDevice.sentRevision`, `seenRevision`, `AndroidSyncStore.sent`, `applyIncoming`), comme le PC : les deux appareils voient
  la copie ancienne et recomparent tout. Tests de non-régression : `SyncKnownLimitsTest` (`:shared`, les deux enchaînements, avec
  et sans repères) et `SyncPhoneMarksTest` (Android, sur la vraie base Room ; ses deux témoins montrent la perte d'un téléphone
  sans repères). Une ligne `SyncDevice` migrée de la base 15 n'a pas encore de repères (`NULL`) : rien n'en est déduit jusqu'à la
  première synchro, qui les pose. Ce que voit un appareil sans repères reste simulé : `SyncSessionSimulationTest`
  (`…WithAPhoneWithoutMarks`). Le site ne parle plus de limites (`pairing-and-sync.mdx`).
- **Documents** (`feat/document-scanning`) : tant que le format d'échange n'est pas monté pour eux (sous-étape 06),
  `SyncSession` n'envoie aucune note de type `DOCUMENT` (`SyncFormat.DOCUMENTS_EXCHANGED`, `SyncDocumentsNotExchangedTest`) : une
  app d'avant lirait le type comme une note et la renverrait sans ses pages. Détail : [documents-scan](documents-scan.md).
- **Items en cours** (`design/listes-en-cours-plan.md`) : `NoteItem.startedTimestamp` passe sans changer `SyncFormat.VERSION`
  (`encodeDefaults = false`, `ignoreUnknownKeys = true`), fusionné en trois voies comme `collapsed` (les deux côtés l'ont changé :
  le plus ancien non nul). Limite connue : une **ancienne version** de l'app qui réécrit la note l'envoie sans le champ, et la
  fusion efface alors l'état en cours (`ItemsMergeTest.startedOnOneSideWhileTheOtherSideDoesNotKnowTheField`). Rien ne casse.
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
  tenue (sous-étape 23) : ne jamais lire une note pour l'éditer et la déclarer après. Sur le PC, chaque onglet de l'éditeur
  suit ces règles, affiché ou non (`EditorTabs`, voir [desktop-editeur.md](desktop-editeur.md)). Tests :
  `EditorFollowsSyncTest`, `AndroidSyncStoreTest` (sous-étape 27), `SyncSynchronisationTest.aNote…` (PC). Ce qui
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
- **Réseau local du téléphone** (`isOnLocalNetwork`, `android/…/data/sync/LocalNetwork.kt`) : sans réseau local, le téléphone
  ne cherche pas le PC, en silence (« Introuvable sur ce réseau »). Le téléphone qui **fait** le partage de connexion du laptop
  utilise le réseau mobile mais compte comme sur un réseau local : une de ses interfaces (`wlan1`, point d'accès) est active,
  a une adresse IPv4 privée, n'est pas un lien vers un seul pair et n'appartient pas au réseau mobile. Sa tâche de fond ne
  tourne pas pour autant (réseau mesuré). Témoin : `LocalNetworkTest`.
- **Changement de schéma** : Android 16 (`Migration16`, `android/schemas/…/16.json`), PC 4 (`desktop/schemas/4.sql`).
- **Synchro lente ou figée** : regarder le réseau avant le code. Un partage de connexion peut relayer très mal
  entre ses clients (pertes, coupures de plusieurs minutes) : `ping` dans les deux sens, débit brut par `nc` (le téléphone écoute),
  `ss -tni` des deux côtés (`cwnd`, `retrans`, `notsent`). Pour écarter le réseau : `scripts/sync-e2e.sh --usb`. L'écran
  « Appareils » dit où en est le fichier en cours (`SyncProgress.filePercent`), le journal du PC les fichiers lents ou coupés et
  la raison d'un canal perdu, logcat `NotesSync` de même. Un canal sans aucun octet pendant 45 s est fermé puis rouvert, le
  fichier reprend où il s'était arrêté. Détails : `archive/app-linux-synchro/07b-depannage-synchro-lente.md`.
- Détails (protocole, choix, limites) : `archive/app-linux-synchro/07-synchro-bidirectionnelle.md` ; modèle commun et fusion :
  `archive/app-linux-synchro/04-shared-modeles-fusion.md`.
