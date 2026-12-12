# Synchronisation

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Le moteur est dans `:shared` (`sync/engine` : `SyncSession`, `SyncStore`, `SyncRunner`), branché sur Room (`AndroidSyncStore`,
`SyncManager`, `SyncWorker`) et sur la base du PC (`DesktopSyncStore`, dans `SyncService`).

```bash
# Tests du moteur (dont les simulations : deux appareils, n'importe quel ordre, coupures) et des deux branchements
./gradlew :shared:jvmTest --tests '*engine*' :shared:testAndroidHostTest --tests '*engine*'   # allTests ne prend pas --tests
./gradlew :desktop:test --tests '*SyncSynchronisationTest*' --tests '*SyncHeadlessTest*'
./gradlew testDebugUnitTest --tests '*AndroidSyncStoreTest*' --tests '*SyncManagerTest*' --tests '*Migration16Test*' \
  --tests '*SyncTrackingOpenTest*' --tests '*SyncPhoneMarksTest*' --tests '*DocumentSyncTest*'
# Documents : format 3, fusion des pages, session, refus « mettez à jour », suppression croisée
./gradlew :shared:jvmTest --tests '*PagesMergeTest*' --tests '*SyncDocumentsTest*' --tests '*SyncFormatTest*' \
  --tests '*SyncDeletionCrossedTest*' --tests '*SyncSessionSimulationTest*'
# Réparation d'une base de notes laissées à une seule révision par une version d'avant (sous-étape 26)
./gradlew testDebugUnitTest --tests '*SyncOfMigratedNotesTest*'
./gradlew :shared:jvmTest --tests '*SyncSharedRevisionTest*'

# Essais de bout en bout Pixel 7 ↔ app PC (dossier de données d'essai /tmp/notes-sync-e2e, jamais le Pixel 9a)
scripts/sync-e2e.sh --build            # tout (25 scénarios, liste en tête du script : listes, déplacements, conflit,
                                       # simultané, pièces jointes, documents, corbeille, sauvegarde restaurée, rappels, coupure…)
scripts/sync-e2e.sh creation conflit   # seulement ces scénarios (l'appairage se fait avec « appairage »)
scripts/sync-e2e.sh appairage documents document-20-pages   # documents : pages, fichiers, « OCR à refaire », fusion ;
                                       # et le temps de synchro d'un document de 20 pages dans chaque sens
scripts/sync-e2e.sh --usb              # par le câble (adb reverse, port 47300) : ne dépend ni du Wi-Fi ni du port 47231
NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb …   # par le câble sans autre port que 47231 (app PC installée fermée)
scripts/sync-e2e.sh --usb --window     # suite complète : app PC en fond, fenêtre fermée, sur un bus D-Bus privé
                                       # (faux Plasma, faux serveur de notifications : scripts/e2e-desktop/), ~15 min
# Le téléphone garde ses notes et ses appairages d'avant ; les notes faites par le script sont supprimées à la fin.
# --keep laisse l'app PC lancée et le téléphone appairé. En Wi-Fi, les scénarios à gros fichier sont sautés sans
# --big-files (« document-20-pages » aussi, sauf nommé sur la ligne de commande) ; « conflit » et « documents »
# coupent le Wi-Fi du téléphone (il doit se reconnecter seul ensuite : « Connexion automatique » activée pour ce
# réseau sur le téléphone). Le script s'arrête au démarrage si le téléphone n'a aucun Wi-Fi (code 2, avec --usb
# aussi), et après un appairage en échec (les autres scénarios ne sont pas lancés). L'app PC d'essai écoute sur 47231 en
# Wi-Fi : l'app PC installée, si elle tourne, tient ce port et doit être quittée le temps des essais. Sur un Wi-Fi mesuré
# (partage de connexion), la tâche de fond du téléphone ne tourne pas : c'est voulu. Résultats et limites :
# archive/app-linux-synchro/18-tests-bout-en-bout.md (avec la liste de vérifications à la main, Pixel 7 et vrai bureau)

# Commandes d'essai de l'app PC lancée avec un dossier d'essai (--trial ; refusées sur tout autre dossier)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control 'note create {"title":"Essai","body":"texte"}'
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "note get <id>"   # aussi : update, delete
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment add IMAGE /chemin/image.png"
# Documents : un document se crée avec « note create » (type DOCUMENT, pages nommant des fichiers ajoutés par
# « attachment add »), puis : page add | remove | move | rework | text | stale, et « data search <mot> »
# (liste et syntaxe : notes-desktop --help). Sur le téléphone, récepteur de debug : document, page-add,
# page-remove, page-move, page-rework, page-read (ce qu'écrirait l'OCR), page-stale, search ; une note seule :
# note (id), bien plus rapide que dump (6 s sur le Pixel 7 de test, 26 documents ; sync-e2e.sh s'en sert)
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
  au point que ses révisions ont dépassé celles d'avant) et recomparent tout, sans base : rien n'est écrasé. Format d'échange 2
  (le format est à 3 depuis les documents, voir plus bas).
  Une seule session à la fois par appareil, des deux côtés (`sessionLocks`) : ne jamais en lancer deux pour le même appareil.
  Chaque appareil juge avec la révision qu'il a dite dans son `hello` (`SyncSession.toldRevision`, sous-étape 25).
- **Anciennes limites, fermées par la base 16 d'Android** (décision D33 de `archive/document-scanning`, 2026-11-21) : jusque-là le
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
- **Documents** (`archive/document-scanning`, sous-étape 06) : les documents sont échangés comme les notes, **format
  d'échange 3** (`SyncFormat.VERSION = 3`, `READABLE_SINCE = 3` ; `VERSION` passé à 4 en 21f pour la progression,
  information seulement, voir plus bas). Détail du modèle : [documents-scan](documents-scan.md).
  - **Refus « mettez à jour l'app » (D15)** : une app d'avant (format 2) lirait un document comme une note et le
    renverrait sans ses pages. `READABLE_SINCE` est donc monté : l'app d'avant ne lit aucun message de la nouvelle
    (`SyncDecoded.TooNew`, dès le `hello`) et dit « Mets Notes à jour sur cet appareil » ; la nouvelle lit le `hello`
    de l'ancienne (`SyncFormat.compatible` faux) et dit « Mets Notes à jour sur l'autre appareil » (`SyncFailure`,
    `SyncProblem.UPDATE_THIS_APP` / `UPDATE_OTHER_APP`). Rien n'est échangé ni perdu : les changements attendent sur
    chaque appareil. Ce que les écrans montrent (C4 de 21e, maquettes M11 et P7) : sous l'appareil, « Synchronisation
    arrêtée » en `warning` et un bandeau `warning` (`ArdoiseBanner` : celui de Commons en Compose dans l'écran en Views
    d'Android, `DevicesFragment.addUpdateRow` ; son portage sur le PC, `UpdateBanner` de `DevicesScreen`) : « Mettez à
    jour Notes sur ce téléphone / ce PC » (l'autre appareil a une version plus récente) ou « … sur <nom de l'autre
    appareil> » (plus ancienne), puis « Rien n'est perdu… » ; dans le menu du PC, l'état de l'appareil « À mettre à
    jour » en `warning` (`deviceShortStatus`, `ArdoiseDeviceRow(warning)`). La barre système garde les messages
    `sync_update_this_device` / `sync_update_other_device` (`deviceStatusParts`). Tests : `DevicesScreenTest` des deux
    apps (images `11_update_this_phone`, `12_update_the_computer`, `Devices_update_*`), `LiveUpdateScreenTest` (image
    `Menu_device_update_light`).
    Pour que **les deux** écrans le disent quel que soit le message arrivé le premier, une session qui échoue sur les
    versions envoie quand même son `hello`, et lui seul (`SyncSession.partingHello`, `SyncRunner`). Le message reste
    affiché tant qu'une session n'a pas démarré (`SyncProblem.isVersion` : il n'est plus effacé à chaque nouvel essai),
    et le téléphone réessaie de moins en moins souvent (`Outcome.INCOMPATIBLE`, jusqu'à 2 min). La version d'un `hello`
    se lit dans `format` et `since` quand il ne l'écrit pas : une app n'écrit aucune valeur par défaut, et celles de
    `SyncHello.version` et `readableSince` sont son propre format (une app au format 2 les laisse de côté). Avant la
    sous-étape 21, la nouvelle app y lisait ses propres valeurs (3 et 3), continuait la session avec l'app d'avant et son
    écran ne disait rien (vu sur le Pixel 7 face à une app PC construite au commit d'avant 06 ; tests
    `SyncFormatTest.theHelloOfAnAppOfBefore…`, `SyncDocumentsTest.aDeviceOfBeforeTheDocumentsIsRefusedWithTheHello…`). Les anciens formats se
    lisent toujours (`OLDEST_READ = 1` : messages, bases des fusions, notes du PC). Tests : `SyncFormatTest`,
    `SyncDocumentsTest` (`aDeviceOfBeforeTheDocuments…`, `aDeviceOfANewerFormat…`), `SyncManagerTest` (« a computer
    whose app is of before the documents… »), `SyncSynchronisationTest.aPhoneOfBeforeTheDocuments…`.
  - **Fichiers des pages (D14)** : photo d'origine, page traitée, PDF importé et fichier de texte sont des pièces
    jointes (`Note.attachmentKeys()`), échangées par empreinte comme les autres : morceaux de 256 Kio, reprise d'un
    fichier interrompu, `PendingAttachment`. Rien de neuf dans le protocole. Un fichier
    de texte reçu est indexé pour la recherche (`PageTexts.refresh`, des deux côtés). Sur Android, les fichiers
    qu'une version reçue ne nomme plus (page retirée ou retravaillée sur l'autre appareil) sont supprimés
    (`AndroidSyncStore.dropPageFiles`, comme `DocumentPages` pour un changement local) ; le PC les garde un jour
    (`AttachmentStore.deleteUnused`).
  - **Fusion des pages (D24)**, `mergePages` (`shared/…/merge/PagesMerge.kt`), appelée par `mergeNote` : les entrées
    sont nommées par leur `id`. Ajoutée d'un côté : ajoutée, à sa place. Retirée d'un côté : retirée, sauf si l'autre
    a retravaillé son image depuis (elle reste, comme un élément de liste supprimé d'un côté et réécrit de l'autre) ;
    un texte lu entre-temps ne retient pas une page retirée. Ordre : `mergeOrder`, comme les listes. Entrée tenue
    des deux côtés, fusionnée par parties : ce dont elle est faite (genre, original, nombre de pages : ne change
    jamais), son **image** (`processed` et `settings`, d'un bloc) et son **texte** (`text`). Image changée d'un seul
    côté : prise. **Image retravaillée des deux côtés : seule la plus récente est gardée** (C1 de 21e, choix de
    l'utilisateur) : celle de la version changée en dernier (`firstIsLater` ; retravailler une page date le document),
    au même moment celle choisie par les noms des deux fichiers ; refusionnée avec l'une ou l'autre version, la même
    image reste. Deux fichiers faits des mêmes réglages : une seule entrée. Sans base (appareils réappairés, copie
    ancienne) : les pages des deux côtés, et les deux images d'une page qui diffère (l'une reste l'entrée, l'autre
    devient une entrée à elle juste après, même original, identité dérivée : `variantId`). Le résultat est le même quel que soit l'appareil qui calcule. Tests : `PagesMergeTest` (dont 3 000
    tirages au hasard), `SyncDocumentsTest`, `SyncSessionSimulationTest`.
  - **« OCR à refaire » (D25, D36)** : la marque n'est pas transportée, elle se **calcule** du résultat
    (`NotePage.needsText` : le texte n'a pas été lu sur l'image montrée). Une image prise d'un côté et un texte lu de
    l'image d'avant de l'autre donnent une page à refaire dont l'ancien texte sert toujours à la recherche. Texte
    changé des deux côtés : celui lu sur l'image montrée, entier plutôt que partiel, sinon celui de la version changée
    en dernier. Le texte relu par le téléphone est un changement de la note (sans date de modification) : il revient
    au PC avec son fichier. Un OCR parti d'une image qui a changé entre-temps est jeté là où il s'écrit
    (`DocumentPages.writeText` : `PageTextWrite.CHANGED`). Un texte lu en fond ne sort pas un document de la corbeille ;
    un document que l'utilisateur change sur l'autre appareil (titre, texte, pages) en sort (`NoteMerger.rewritten` ;
    confirmé par C2 de 21e, tests `DocumentSyncTest` et `SyncSynchronisationTest.aDocumentInTheBinLeavesIt…`). Déjà
    à la corbeille des deux côtés (synchro passée avant la modification), c'est l'éditeur qui la sort en enregistrant
    (B3 de 21f, `outOfTheBinIfRewritten`, voir [documents-scan](documents-scan.md), « Corbeille »).
  - Limite sans effet réel : un document fait par un essai avant la sous-étape 06 et déjà dépassé par une session ne
    part qu'à son prochain changement (aucun écran ne créait de document).
- **Suppression croisée (sous-étape 06 de `archive/document-scanning`, trouvée par la simulation)** : une note supprimée
  pour de bon sur un appareil pendant que des versions envoyées par l'autre n'y étaient pas encore lues (elles
  attendaient son éditeur, ou étaient en route). Quand il les lit, l'appareil qui a supprimé fait revenir la note si
  elle a changé, et tient ces versions pour ce que l'autre détient. L'autre appareil ne doit donc pas supprimer sa note
  sur la foi de cette suppression, même si la note y est revenue à ce que les deux tenaient (changée, puis remise) : il
  le faisait, et la note finissait présente d'un côté et absente de l'autre, les deux écrans disant « à jour ». Il la
  garde maintenant, la renvoie, et garde sa base (`SyncSession.plan`) ; si l'autre dit encore « supprimée » après avoir
  tout lu, elle est supprimée. Seulement si une des versions envoyées et pas encore lues **diffère** de la note
  commune : des versions identiques (note renvoyée sans changement) ne font rien revenir en face, la note est supprimée
  aussitôt, comme avant (gardée, les deux appareils se répondraient sans fin, l'un « la voici », l'autre
  « supprimée »). Tests : `SyncDeletionCrossedTest` (rouges avant) ; graine 3062 de
  `SyncSessionSimulationTest.changesAndDeletionsInAnyOrder`. Rien à voir avec les documents : c'est leur ajout à la
  simulation qui a changé les tirages.
- **Limite relevée, messages qui se croisent tous (sous-étape 06 des documents, plus ancienne qu'elle)** : les
  simulations laissent un appareil répondre à tout avant que l'autre parle (`Link.run`). Quand **chaque** message en
  croise un autre, tour après tour (`Link.runCrossing`), environ 2 scénarios sur 1 000 ne s'arrêtent jamais : les deux
  appareils se renvoient la même note sans fin (`changes`, `ack`…), sans qu'elle grossisse ; tout le reste tient (mêmes
  notes, rien de perdu) dans les scénarios qui finissent. Même constat sur le code d'avant la sous-étape (`be0dd58e`).
  Sur un vrai réseau les messages cessent de se croiser dès que l'un tarde : jamais vu en essai. Mesure et témoin :
  `SyncSessionSimulationTest.changesInAnyOrderWhenEveryMessageCrosses` (ignoré). À regarder à part.
- **Progression de la synchro (C1 de 21f de `archive/document-scanning`, format 4)** : les deux apps montrent où en est une
  synchro sur **tout** ce que les deux appareils échangent, dans les deux sens, depuis la dernière fois qu'ils étaient à jour :
  notes (et suppressions définitives) et fichiers comptés un par un, puis les octets des fichiers (« 12 sur 48 · 3,2 Mo sur
  40 Mo ») et la barre linéaire du design commun (`SyncAmount`, `SyncSession.amount`, `SyncProgress.amount` ; la barre compte une
  note ou un fichier pour un pas, et 256 Kio d'un fichier pour un pas de plus). Chaque appareil compte ce qu'il envoie, ce
  qu'il reçoit, et ce que l'autre lui a dit qui reste : `SyncChanges.left` (notes après ce message, compté par
  `SyncStore.changesCount`, requête `COUNT` des deux côtés) et `SyncAttachmentRequest.size`, `more`, `moreBytes` (fichiers
  encore voulus après celui-ci). Les totaux grandissent tant que la session apprend ce qu'il y a (les fichiers d'une note se
  savent quand la note arrive), et repartent de zéro une fois les deux appareils à jour. Ces champs ne sont qu'une
  information : `SyncFormat.VERSION = 4`, `READABLE_SINCE` reste 3, une app au format 3 les ignore et synchronise comme
  avant ; face à elle, seul ce qui est arrivé est compté. Où : Android, ligne de l'appareil (« Appareils »,
  `DevicesFragment.showProgress`, `ArdoiseProgressIndicator` de Commons dans la ligne en Views) ; PC, ligne de l'écran
  « Appareils », menu de gauche (pourcentage et barre sous la ligne) et barre système (`deviceStatusParts`,
  `amountParts`, `syncingAmount`). `SyncProgress.filePercent` reste pour les tests du moteur, plus aucun écran ne le
  montre. Statut de `--control status` (PC) et `do status` (récepteur de debug) : `progress` (`done`, `total`,
  `bytesDone`, `bytesTotal`). Tests : `SyncAmountTest`, `SyncFormatTest.whatIsLeftToExchange…` (`:shared`),
  `SyncManagerTest` « … over all it exchanges », `DevicesScreenTest` (images `13_syncing`, `14_syncing_french_dark`),
  PC `SyncSynchronisationTest.aSynchronisationShowsHowFar…`, `DevicesScreenTest` (`Devices_syncing_*`),
  `LiveUpdateScreenTest` (`Menu_device_syncing_light`), `DesktopTrayTest`.
- **Items en cours** (`design/listes-en-cours-plan.md`) : `NoteItem.startedTimestamp` passe sans changer `SyncFormat.VERSION`
  (`encodeDefaults = false`, `ignoreUnknownKeys = true`), fusionné en trois voies comme `collapsed` (les deux côtés l'ont changé :
  le plus ancien non nul). Limite connue : une **ancienne version** de l'app qui réécrit la note l'envoie sans le champ, et la
  fusion efface alors l'état en cours (`ItemsMergeTest.startedOnOneSideWhileTheOtherSideDoesNotKnowTheField`). Rien ne casse.
- **Une révision par note** (sous-étape 26) : la synchro envoie les notes par révision, un message après l'autre, la suite
  étant lue « après la révision de la dernière note envoyée ». Deux notes ne doivent donc jamais partager une révision : les
  triggers d'Android et `NotesWriter` du PC en donnent une à chaque écriture, et `SyncTracking.heal` (ouverture d'une base
  dont les triggers manquaient, et avant chaque session par `AndroidSyncStore.prepare`) en redonne une à chaque note qui partage la sienne (`spread`). Avant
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
  « Appareils » dit où en est la synchro (`SyncAmount`, ci-dessous), le journal du PC les fichiers lents ou coupés et
  la raison d'un canal perdu, logcat `NotesSync` de même. Un canal sans aucun octet pendant 45 s est fermé puis rouvert, le
  fichier reprend où il s'était arrêté. Détails : `archive/app-linux-synchro/07b-depannage-synchro-lente.md`.
  - **Voir où une session s'arrête** : `NOTES_SYNC_TRACE=1` à l'app PC, `adb -s <série> shell setprop log.tag.NotesSyncTrace
    DEBUG` sur le téléphone (logcat `NotesSyncTrace`, remettre `''` ensuite) : type et taille de chaque message, jamais son
    contenu. Un réseau qui lâche se lit ainsi : le téléphone écrit `> attachment 165` puis `> bytes 262144`, le PC ne lit que
    `< attachment 165`, puis plus rien des deux côtés pendant 45 s (« The other device stopped answering », « Échange d'un
    fichier interrompu »). Un défaut du code se verrait aussi par le câble.
  - **Wi-Fi du laptop, mesure du 2026-12-05** (P12 de `archive/document-scanning`, « la synchro reste bloquée après
    l'appairage ») : c'est l'**envoi du laptop** qui lâche sous charge. `nc` brut laptop → téléphone : 50 Mo pas passés en
    120 s, 75 % de `ping` perdus pendant ; téléphone → laptop : 30 Mo en 1 s, 0 % perdus ; au repos 0 % mais 50 à 100 ms. La
    première synchro d'un appairage (environ 50 Mo de documents dans chaque sens) prend alors 8 min, coupée toutes les minutes ;
    la même par le câble 16 s (`NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb appairage`). Rien à corriger dans l'app.
  - Récepteur de debug : `sync` attend dans un broadcast ; au-delà d'environ 55 s (`timeout`), Android coupe et affiche
    « Notes isn't responding » (ANR du broadcast, pas un défaut de l'app). Garder `timeout` sous 50 000.
- Détails (protocole, choix, limites) : `archive/app-linux-synchro/07-synchro-bidirectionnelle.md` ; modèle commun et fusion :
  `archive/app-linux-synchro/04-shared-modeles-fusion.md`.
