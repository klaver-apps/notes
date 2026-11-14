# 04 Modèles communs et fusion

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 02, 03. Statut : tableau de la spec.

## Objectif

`:shared` contient, en Kotlin pur, ce que les deux apps doivent comprendre de la même façon : les modèles de notes (texte, listes avec
sous-tâches, mise en forme, étiquettes, couleurs, dossiers, pièces jointes, rappels, notes masquées), leur sérialisation, le format
d'échange de la synchro (versionné) et la logique de fusion et des conflits. Le même code sert sur Android et sur le PC, et une batterie de
tests couvre les cas de fusion.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop ajoutée par la 02), `AGENTS.md`
2. La spec : « Objectif », « Décisions prises », « Synchro attendue », « Critères d'acceptation globaux »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) et de la
   [02](02-squelettes-shared-desktop.md)
4. `android/src/main/java/com/klaver/notes/data/model/` (modèles, `Converters.kt`, `SpanRepresentation.kt`, `ListItem.kt`)

## Contexte utile

- Exigence de l'utilisateur : une modification simultanée des deux côtés **ne perd aucun contenu**.
- Les modèles Android utilisent `@Parcelize` et Room : l'app Android ne doit pas changer de comportement (sa base reste la sienne).
- Points délicats connus : décalages de la mise en forme (spans) quand le texte change ; listes avec sous-tâches réordonnées des deux côtés
  (voir les derniers commits `fix:`/`feat:` sur les sous-tâches dans `git log`) ; étiquettes renommées ; masquage ; horloges des appareils
  décalées.
- Interfaces : la **05** (en parallèle) transporte des messages entre appareils appairés ; la 04 définit ce que ces messages contiennent. La
  **06** stocke ces modèles côté PC ; la **07** appelle la fusion et applique les résultats des deux côtés.

## Tâches

1. Mettre les modèles communs dans `:shared`, et leur correspondance avec les modèles et la base Android de la 03.
2. Définir le format d'échange (versionné, évolutif) : changements de notes, étiquettes, suppressions, références aux pièces jointes par
   empreinte.
3. Écrire la logique de fusion et la politique de conflit.
4. Tests nombreux : modification d'un seul côté, des deux côtés sur des champs différents et sur le même champ, modification contre
   suppression, double suppression, étiquette renommée des deux côtés, liste réordonnée et cochée des deux côtés, sous-tâches déplacées,
   masquage d'un côté, pièce jointe ajoutée des deux côtés, horloges décalées, message d'une version plus récente du format.
5. Documenter le format et l'interface de fusion pour la 05, la 06 et la 07 (« Notes du sous-agent », ou un fichier de doc dans
   `shared/`).

## Choix techniques

À la charge du sous-agent : partage des modèles (classes communes, correspondances, `expect`/`actual`), format et versionnage, algorithme
de fusion, ce qui est gardé comme base commune par appareil, politique de conflit (fusion de texte ou copie de conflit), fusion des listes.
Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans
« Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Le transport (05), la base PC (06), l'orchestration de la synchro (07), toute interface.

## Conditions de succès

- Tests de `:shared` verts (JVM et Android), avec tous les scénarios de la tâche 4.
- Android toujours vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`.
- Format et interface documentés.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Ce qui a été fait (2026-11-11)

`:shared` contient, en Kotlin pur (`commonMain`, une seule dépendance : `kotlinx-serialization-json`, déjà utilisée par Android) :

| Paquet (`shared/src/commonMain/kotlin/com/klaver/notes/shared/`) | Contenu |
| --- | --- |
| `model/` | `Note` et ses parties (`NoteItem`, `NoteSpan`, `NoteFile`, `NoteAudio`, `NoteReminder`, `NoteRepetition`, `NoteLabel`), les énumérations (`NoteType`, `NoteFolder`, `NoteViewMode`, `RepetitionUnit`), la palette `NoteColor` (valeurs claires et sombres), les aides de liste (`groups`, `normalized`, `storedLayout`) et `Note.withLabelsRenamed` |
| `sync/` | Les messages (`SyncMessage` : `SyncHello`, `SyncLabels`, `SyncChanges`, `SyncAck`, `SyncAttachmentRequest`, `SyncAttachmentData`) et `SyncFormat` (JSON versionné, `encode` / `decode`, `encodeNote` / `decodeNote`, `compatible`) |
| `merge/` | `mergeNote` (une note), `mergeLabels` (toutes les étiquettes), et dessous : `mergeText`, `mergeSpans`, `mergeItems`, `mergeOrder`, `diff` / `diff3` |

Côté Android, un seul fichier : `android/src/main/java/com/klaver/notes/data/sync/SharedModels.kt` (`BaseNote.toNote()`,
`Note.toBaseNote(existing, sorting)`, `Label.toSyncLabel(syncId)`, `AttachmentKind.subfolder`). **Rien d'autre ne change dans l'app
Android** : ni `BaseNote`, ni la base, ni un écran ; ce code n'est encore appelé par personne (la 07 s'en servira).

### Choix retenus, options écartées, risques

1. **Partage des modèles : des classes communes dans `:shared` et une correspondance côté Android.** `BaseNote` reste l'entité Room
   (`@Parcelize`, `Converters`) ; `toNote()` et `toBaseNote()` font l'aller-retour (test : une note revient identique). *Écarté* :
   remplacer `BaseNote` par la classe commune (toute l'app Android à réécrire, Room et Parcelize dans le code commun, risque sur les
   données) ; `expect`/`actual` (les deux cibles sont des JVM, rien à spécialiser).
2. **Ce qui s'échange.** Tout ce qui est la note pour l'utilisateur : type, dossier (corbeille et archive comprises), couleur, titre,
   épinglage, dates, étiquettes, texte et mise en forme, éléments de liste (cochés, sous-tâches, repli), pièces jointes, rappels, mode
   lecture/édition (`viewMode`), masquage (`hidden`). **Ne s'échange pas**, parce que propre à un appareil : `BaseNote.id`,
   `isPinnedToStatus` (note épinglée dans la barre d'état du téléphone, hors périmètre PC), `Reminder.isNotificationVisible`,
   `ListItem.id`. `toBaseNote(existing)` les reprend de la note locale.
3. **Listes : forme commune dans l'ordre de l'utilisateur.** `Note.items` est plat, dans l'ordre de la liste (tâche, ses sous-tâches,
   tâche suivante), sans `order`. Sur Android, le tableau enregistré dépend du réglage « éléments cochés en bas » (les tâches cochées
   sont à la fin, leur `order` dit où elles sont) : `toNote()` remet l'ordre de la liste, `toBaseNote(…, sorting)` refait le tableau
   comme l'éditeur l'enregistre (réglage `NotesPreferences.listItemSorting`). Deux appareils aux réglages différents échangent donc la
   même liste. *Écarté* : donner une identité aux éléments dans le JSON d'Android (change le modèle, l'éditeur recalcule les `id` à
   l'ouverture) ; la fusion reconnaît les éléments par leur texte et leur place (point 7).
4. **Format d'échange : JSON, un objet par message**, `"type"`, `"format"` (version qui l'a écrit), `"since"` (plus vieille version
   capable de le lire), puis les propriétés. Les valeurs par défaut ne sont pas écrites, les propriétés inconnues sont ignorées.
   Évolution (`SyncFormat`) : un ajout qu'une vieille app peut ignorer monte `VERSION` ; un ajout qu'elle perdrait ou comprendrait mal
   (nouvelle propriété d'une note, nouvelle valeur d'énumération) monte aussi `READABLE_SINCE` : la vieille app reçoit
   `SyncDecoded.TooNew`, n'applique rien et demande une mise à jour, rien n'est perdu. Un type de message inconnu mais lisible donne
   `SyncDecoded.Unknown` (à ignorer). `SyncHello` porte les deux numéros : `SyncFormat.compatible` le dit avant tout échange.
   *Écarté* : un format binaire (protobuf, CBOR : dépendance de plus, illisible dans les journaux, gain inutile sur un réseau local) ;
   garder les propriétés inconnues pour les renvoyer (il faudrait aussi les stocker dans la base Android).
5. **Fusion à trois voies, avec une base gardée par appareil appairé.** Pour chaque note et chaque appareil appairé, on garde la
   dernière version que les deux appareils ont eue (`NoteMerge.base`, JSON de `SyncFormat.encodeNote`). À la réception d'une version :
   si la note locale est égale à la base, on prend la version reçue ; si la version reçue est égale à la base, on garde la locale ;
   sinon on fusionne propriété par propriété, chaque changement mesuré contre la base. **Les horloges ne servent jamais à savoir ce
   qui a changé** : seulement à départager deux valeurs toutes deux valables (ordre des lignes d'un conflit, couleur changée des deux
   côtés), et le choix est le même sur les deux appareils. *Écarté* : « le dernier modifié gagne » (perd du contenu, dépend des
   horloges, et `modifiedTimestamp` ne bouge pas lors d'un déplacement) ; une empreinte de la base seulement (détecte le conflit mais
   ne permet pas de fusionner) ; un CRDT (modèle et stockage à refaire des deux côtés). *Coût* : une copie du texte de chaque note par
   appareil appairé (pas des pièces jointes).
6. **Texte** (`mergeText`) : comparaison ligne par ligne, puis mot par mot dans les lignes changées. Deux changements dans la même
   ligne sont gardés tous les deux s'ils ne touchent pas les mêmes mots (« Buy milk » → « Buy milk and eggs » et « Buy oat milk »
   donnent « Buy oat milk and eggs »). S'ils touchent les mêmes mots : **les deux lignes restent, l'une sous l'autre** (politique par
   défaut `KEEP_BOTH`). Une ligne supprimée d'un côté et réécrite de l'autre reste. La **mise en forme** suit le texte
   (`mergeSpans` : chaque caractère garde le style de la version dont il vient, et pour un caractère commun, le style que l'une des
   versions a changé).
7. **Listes** (`mergeItems`) : les éléments des deux versions sont rapprochés de ceux de la base par leur texte (même déplacés), puis
   par un texte qui commence ou finit pareil, puis par leur place. Ensuite, par élément : texte fusionné comme un texte, case cochée,
   repli, tâche ou sous-tâche et tâche de rattachement, chacun à trois voies ; élément supprimé d'un côté : supprimé, sauf si l'autre
   l'a réécrit ; même élément ajouté des deux côtés : une fois ; une sous-tâche suit sa tâche (une tâche supprimée d'un côté reste si
   l'autre lui a ajouté une sous-tâche) ; une tâche cochée à qui l'autre côté ajoute une sous-tâche non cochée est décochée (comme le
   fait l'éditeur) ; l'ordre des tâches, et des sous-tâches dans chaque tâche, est fusionné (`mergeOrder`). Deux réécritures
   incompatibles du même élément : les deux éléments restent, l'un sous l'autre.
8. **Suppression définitive contre modification : la modification gagne.** La note revient sur l'appareil qui l'avait supprimée
   (la 03 le permet : `upsertNoteBySyncId` retire la trace). Supprimée des deux côtés, ou supprimée d'un côté et inchangée de
   l'autre : supprimée. **Corbeille contre réécriture** : la note sort de la corbeille ; entre deux dossiers, le plus loin de la
   corbeille gagne. Sans base (premier échange), une suppression ne supprime jamais un contenu.
9. **Étiquettes** (`mergeLabels`) : toutes les étiquettes sont envoyées à chaque session (elles sont peu nombreuses) et fusionnées
   d'un bloc, par identité (`LabelSync.syncId`) : renommée d'un côté → renommée de l'autre et dans ses notes ; renommée des deux
   côtés → un des deux textes, le même partout (le premier par ordre alphabétique : les étiquettes n'ont pas de date) ; supprimée d'un
   côté → supprimée, même renommée de l'autre ; deux étiquettes du même texte (créées chacune de son côté, cas signalé par la 03, ou
   l'une renommée comme l'autre) → une seule, une seule identité. Les notes désignent leurs étiquettes par leur texte : le résultat
   donne les renommages à appliquer aux notes locales, aux notes reçues et aux bases.
10. **Conflits qui ne tiennent pas dans la note** : une note devenue liste d'un côté et réécrite de l'autre. La note garde la version
    modifiée en dernier, l'autre devient une **copie** (`NoteMerge.copies`), avec une identité dérivée de la note (les deux appareils
    créent la même copie, pas deux) et ses propres fichiers de pièces jointes. La politique `TextConflictPolicy.CONFLICT_COPY`
    applique la même chose aux conflits de texte, d'élément et de titre (au lieu de garder les deux dans la note).
11. **Même résultat des deux côtés.** `mergeNote(base, a, b)` et `mergeNote(base, b, a)` donnent la même note (testé), et le résultat
    d'une fusion absorbe les versions dont il vient : refusionné contre une vieille base (accusé de réception perdu), il ne duplique
    rien (testé par simulation). Les deux appareils peuvent donc fusionner chacun de son côté sans ping-pong.

Risques connus :

- Les éléments de liste n'ont pas d'identité : la reconnaissance par le texte peut se tromper sur des éléments très proches. Le pire
  cas est un élément en double (les deux versions gardées), jamais un texte perdu.
- Un conflit de texte laisse deux lignes (ou deux éléments, ou un titre « A / B ») que l'utilisateur doit nettoyer ; `NoteMerge.conflicts`
  le signale à la 07 si elle veut le montrer.
- La base par appareil double le texte stocké par appareil appairé ; si elle est perdue, la fusion se rabat sur « garder tout des deux
  côtés » (lignes des deux versions), sans perte.
- Fusion bornée en temps et en mémoire : au-delà de 1 500 différences entre deux textes (`MAX_EDIT_DISTANCE`), la comparaison est moins
  fine (une note de 6 000 lignes réécrite des deux côtés : les deux versions l'une sous l'autre), toujours sans perte.
- Les rappels fusionnés peuvent changer de numéro (deux rappels ajoutés de chaque côté avec le même `id`) : la 07 / la 17 replanifient
  les alarmes de la note après une fusion (les alarmes Android sont posées par `id` de rappel).
- `SyncFormat.json` lit une valeur d'énumération inconnue comme la valeur par défaut : sans danger tant que la règle du point 4 est
  suivie (une nouvelle valeur monte `READABLE_SINCE`).

### Interface pour la 05, la 06 et la 07

**05 (transport).** Un message est un `String` JSON (`SyncFormat.encode(message)`, à envoyer en UTF-8) ; à la réception,
`SyncFormat.decode(text)` rend `Message`, `TooNew`, `TooOld`, `Unknown` ou `Malformed` et ne lève jamais d'exception. Le contenu d'une
pièce jointe n'est pas dans un message : des octets bruts suivent un `SyncAttachmentData` (le transport doit donc porter des trames de
texte et des trames d'octets). Un `SyncChanges` peut être gros (une note fait jusqu'à quelques centaines de milliers de caractères) :
prévoir des trames de plusieurs Mo, la 07 découpe en lots (`more`). `SyncHello.device` est l'identité stable de l'appareil appairé, la
même que l'`origin` de la 03. La version du format (`SyncFormat.VERSION`) est indépendante de celle du protocole de transport.

**06 (base PC).** Stocker, par note : le `Note` (tel quel en JSON par `SyncFormat.encodeNote`, ou en colonnes), son identité
(`syncId`, même forme que la 03 : 16 à 64 caractères `[0-9a-zA-Z-]`), une révision et une origine avec le sens de la 03 (compteur par
base, changements reçus marqués et non renvoyés à leur origine), les traces de suppression, l'empreinte SHA-256 des fichiers. Les
éléments d'une liste sont dans l'ordre de la liste (`Note.items`). En plus, pour la fusion, **par appareil appairé** : la base de chaque
note (`syncId` → JSON de la note) et la base des étiquettes (`List<SyncLabel>`), plus le repère de révision de la 03. Côté Android, ces
mêmes tables sont à ajouter par la 07 (migration 15). Les noms de fichiers des pièces jointes sont les mêmes sur les deux appareils
(`NoteFile.localName`, `NoteAudio.name` : des noms aléatoires).

**07 (moteur).** Déroulé d'une session, de chaque côté (les deux côtés font la même chose) :

1. **`SyncHello`** dans les deux sens. `SyncFormat.compatible(version, readableSince)` faux → arrêt, message à l'utilisateur.
   `database` différent de la dernière fois, ou `received` plus grand que la révision locale (03) → oublier les bases et les repères
   de cet appareil et tout recomparer (fusion sans base : rien n'est perdu).
2. **Étiquettes d'abord** : `SyncLabels` (toutes les étiquettes, `Label.toSyncLabel(LabelSync.syncId)`, et `deleted` = identités des
   `DeletedLabel`). À la réception : `mergeLabels(base, local, remote)`, puis, dans une transaction et dans
   `applyRemoteChanges(origin)` (l'autre appareil calcule le même résultat, rien à lui renvoyer) : réécrire les étiquettes des notes
   avec `localRenames` (tous les renommages d'un coup, deux étiquettes peuvent échanger leurs textes), rendre la table `Label` égale à
   `labels` (texte, ordre), poser les identités (`SyncDao.setLabelIdentity`), appliquer `baseRenames` aux bases des notes de cet
   appareil, garder `labels` comme base des étiquettes. `remoteRenames` s'applique aux notes reçues dans la session.
3. **Notes** : envoyer `SyncChanges` avec ce qui a changé depuis le repère (`getNoteChangesSince(since, exceptOrigin = appareil)`,
   `getDeletedNotesSince`), chaque note en `BaseNote.toNote()` avec les `SyncAttachmentRef` de ses fichiers (`AttachmentHashes.of`).
   Garder en mémoire les versions envoyées jusqu'à leur accusé.
4. **À la réception d'une note** (`SyncNoteChange`) ou d'une suppression (`remote = null`) :
   `mergeNote(id, base, local, localDeleted, remote.withLabelsRenamed(remoteRenames))`, avec `local = getNoteBySyncId(id)?.toNote()`
   et `localDeleted = getDeletedNote(id) != null`. Puis :
   - `local == WRITE` et `sendBack == false` : écrire `note.toBaseNote(existing, sorting)` par `upsertNoteBySyncId` **dans**
     `applyRemoteChanges(origin)` (pas d'écho) ;
   - `local == WRITE` et `sendBack == true` : l'écrire **hors** de `applyRemoteChanges` (c'est un changement de cet appareil, il
     repart vers l'autre) ;
   - `local == DELETE` : `deleteNoteBySyncId` dans `applyRemoteChanges`, puis fichiers, rappels et widgets de la note ;
   - `local == NONE` et `sendBack == true` : rien à écrire, mais l'autre appareil doit recevoir la version locale (ou la
     suppression) : elle part avec les changements locaux si elle n'a pas encore été accusée, sinon il faut la renvoyer ;
   - `copies` : copier les fichiers (`FileCopy`), puis écrire chaque copie comme une note de cet appareil (hors `applyRemoteChanges`) ;
   - **garder `base`** pour cette note et cet appareil (`null` : l'oublier).
   Les fichiers manquants (empreinte inconnue de `AttachmentHashes.find`) se demandent par `SyncAttachmentRequest`.
5. **`SyncAck(upTo, merged)`** en réponse. À sa réception : **la base de chaque note envoyée devient la version envoyée** (que
   l'autre l'ait prise telle quelle ou fusionnée : sa version en descend), une suppression envoyée fait oublier la base, et le repère
   avance à `upTo`. `merged` dit seulement quelles notes vont revenir fusionnées.
6. Règles à tenir : la base d'une note supprimée ici se garde jusqu'à l'accusé de la suppression ; les messages d'une session se
   traitent dans l'ordre ; une session interrompue se rejoue sans danger (tout est idempotent, voir point 11).

Le test `SyncSimulationTest` joue exactement ces règles (deux appareils, modifications, suppressions, échanges dans n'importe quel
ordre, accusés perdus, horloges décalées) : c'est le modèle de référence pour la 07.

### Fichiers

- Nouveaux : `shared/src/commonMain/kotlin/com/klaver/notes/shared/model/{Note,NoteColor,NoteItems}.kt`,
  `…/sync/{SyncMessages,SyncFormat}.kt`, `…/merge/{Diff,TextMerge,SpanMerge,OrderMerge,ItemsMerge,NoteMerge,LabelMerge}.kt` ; tests
  `shared/src/commonTest/kotlin/com/klaver/notes/shared/{model/NoteItemsTest,sync/SyncFormatTest}.kt` et
  `…/merge/{DiffTest,TextMergeTest,SpanMergeTest,OrderMergeTest,ItemsMergeTest,NoteMergeTest,LabelMergeTest,SyncSimulationTest}.kt` ;
  `android/src/main/java/com/klaver/notes/data/sync/SharedModels.kt`,
  `android/src/test/kotlin/com/klaver/notes/data/sync/SharedModelsTest.kt`.
- Modifiés : `shared/build.gradle.kts` (plugin et bibliothèque kotlinx.serialization, exposée en `api`), `AGENTS.md` (une ligne).

### Tests

Commande (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
:desktop:verifyRoborazziJvm --continue` → **BUILD SUCCESSFUL** (11 min 21 s) : Android **714 tests, 0 échec** (704 avant, 10
nouveaux), `:shared` **124 tests verts sur la JVM et 124 sur Android** (`jvmTest`, `testAndroidHostTest` ; 1 avant), `:desktop`
12 tests verts, `ktfmtCheck` vert sur les trois modules, Roborazzi Android et desktop verts sans toucher à une référence.

Tests de `:shared` (`shared/src/commonTest`, communs aux deux cibles), avec les scénarios de la tâche 4 :

| Scénario de la tâche 4 | Test |
| --- | --- |
| Modification d'un seul côté | `NoteMergeTest.changedOnOneDeviceOnly`, `newNoteFromTheOtherDevice` |
| Des deux côtés, champs différents | `differentPropertiesChangedOnEachDevice`, `differentLinesOfTheTextChangedOnEachDevice`, `formattingFollowsTheTextThatMoves` |
| Des deux côtés, même champ | `sameLineOfTheTextRewrittenOnBothDevicesKeepsBothLines`, `…WithConflictCopies`, `titleRewrittenOnBothDevices`, `samePropertySetToDifferentValuesTakesTheLastChanged`, `sameItemRewrittenOnBothDevices`, `noteMadeAListOnOneDevice` |
| Modification contre suppression | `deletedOnOneDeviceChangedOnTheOtherStays`, `deletedOnOneDeviceUnchangedOnTheOther`, `deletedHereWhileTheOtherDeviceStillSendsTheOldVersion`, `binnedOnOneDeviceRewrittenOnTheOtherLeavesTheBin` |
| Double suppression | `deletedOnBothDevices` |
| Étiquette renommée des deux côtés | `LabelMergeTest.renamedOnBothDevicesTakesOneTextEverywhere` (et 13 autres : créée des deux côtés, supprimée, textes échangés…) |
| Liste réordonnée et cochée des deux côtés | `NoteMergeTest.listReorderedAndCheckedOnBothDevices`, `ItemsMergeTest.reorderedAndCheckedOnBothSides` |
| Sous-tâches déplacées | `NoteMergeTest.subtasksMovedOnOneDeviceTasksChangedOnTheOther`, `ItemsMergeTest.subtaskMoved…` (7 tests de sous-tâches) |
| Masquage d'un côté | `hiddenOnOneDeviceRewrittenOnTheOther` |
| Pièce jointe ajoutée des deux côtés | `attachmentsAddedOnBothDevices` |
| Horloges décalées | `clocksOfTheDevicesDisagree`, et toutes les simulations (horloge du PC en avance ou en retard) |
| Message d'une version plus récente du format | `SyncFormatTest.messageOfANewerVersionThatStaysReadable`, `messageOfANewerVersionThatThisOneWouldGetWrongIsRefused` |

Chaque scénario de `NoteMergeTest` vérifie aussi que les deux appareils calculent la même note, que refusionner ne change rien, et qu'un
appareil resté sur l'ancienne base arrive au même résultat. En plus : `SyncSimulationTest` (56 000 scénarios aléatoires à graines
fixes : deux appareils, jusqu'à 30 modifications, échanges et suppressions dans n'importe quel ordre, accusés perdus, les deux
politiques de conflit ; à la fin les deux appareils ont la même note et aucun mot tapé n'a disparu), `TextMergeTest` (dont 700 fusions
aléatoires, une note de 20 000 lignes et une ligne de 40 000 mots), `SpanMergeTest`, `OrderMergeTest`, `ItemsMergeTest`, `DiffTest`
(plus longue sous-suite commune comparée à un calcul exhaustif), `SyncFormatTest`, `NoteItemsTest`.

Côté Android, `SharedModelsTest` (10 tests) : une note fait l'aller-retour `BaseNote` → `Note` → `BaseNote` sans changer ; 150 notes
aléatoires reçues, écrites dans la base Room comme le fera la synchro (`applyRemoteChanges` + `upsertNoteBySyncId`) puis relues, sont
identiques, et réécrites sur elles-mêmes ne comptent pas comme un changement ; listes enregistrées avec et sans « éléments cochés en
bas » comparées à ce que fait l'éditeur (`init`, `splitByChecked`) ; énumérations et palette égales des deux côtés ; fusion d'une note
du téléphone avec une version du PC.

Pixel 7 (`$PIXEL7_SERIAL`, seul téléphone branché) : l'APK debug s'installe par-dessus la version de la 03 et l'app démarre
(`MainActivity` au premier plan, aucune `FATAL EXCEPTION` dans `logcat`). Rien d'autre à y vérifier : le code de cette sous-étape n'est
pas encore appelé par l'app. Aucune capture d'écran.

### Problèmes rencontrés

- Premier jet de la fusion de texte : un résultat refusionné contre une vieille base (accusé perdu) dupliquait des lignes (la
  comparaison mot à mot alignait les retours à la ligne tantôt par le début, tantôt par la fin). Corrigé : les lignes que les deux
  versions ont pareil comptent pour un seul changement, une ligne réécrite reste « la même ligne » et se fusionne seule, mot à mot.
  La simulation (56 000 scénarios aléatoires) le vérifie.
- Rien d'installé sur le laptop, aucun téléphone utilisé (cette sous-étape n'a pas d'interface ni de code appelé par l'app).

### Statut

`done`, commit « feat: modèles communs, format d'échange et fusion des notes dans shared » (celui qui contient ce fichier), non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail et options écartées dans « Notes du sous-agent ») :

1. **Conflit de texte : les deux versions restent dans la note** (deux lignes l'une sous l'autre, deux éléments de liste, titre
   « A / B »), plutôt qu'une note « copie de conflit ». Raison : pas de notes en double, rien de perdu, visible là où on lit. L'autre
   politique existe (`TextConflictPolicy.CONFLICT_COPY`) : c'est un paramètre de `mergeNote` (`MergeOptions`), que la 07 choisit.
2. **Suppression définitive d'un côté, modification de l'autre : la note revient.** De même, une note mise à la corbeille d'un côté et
   réécrite de l'autre sort de la corbeille. Où le changer : `mergeNote` et `NoteMerger.folder` (`shared/…/merge/NoteMerge.kt`).
3. **Une base par note et par appareil appairé** est gardée pour fusionner (une copie du texte de chaque note). Sans elle, pas de fusion
   fine possible.
4. **Les horloges ne décident jamais de ce qui est gardé**, seulement de l'ordre de deux lignes en conflit ou de la valeur d'une
   propriété changée des deux côtés (couleur, épinglage sans base…).
5. **Étiquettes** : supprimée d'un côté et renommée de l'autre → supprimée ; renommée des deux côtés → le premier des deux noms par
   ordre alphabétique (il n'y a pas de date sur les étiquettes) ; deux étiquettes de même nom → une seule. Où le changer :
   `shared/…/merge/LabelMerge.kt`.
6. **Ne s'échangent pas** : l'épinglage dans la barre d'état du téléphone, l'état « notification affichée » d'un rappel.
   **S'échangent** : le mode lecture/édition de la note, le repli des sous-tâches, le masquage (une note masquée d'un côté l'est de
   l'autre, son contenu passe par le canal chiffré de la 05).
7. **Les éléments de liste n'ont pas d'identité** : la fusion les reconnaît par leur texte et leur place. Le JSON des listes d'Android
   ne change pas. Si des doublons d'éléments gênaient à l'usage, la suite serait d'ajouter une identité aux éléments (changement du
   modèle Android).

Mineurs :

8. Format d'échange en JSON (`kotlinx.serialization`), version 1 ; `kotlinx-serialization-json` est exposée par `:shared` (`api`).
9. Noms des classes communes préfixés `Note…` (`NoteItem`, `NoteSpan`, `NoteFile`…) pour ne pas se confondre avec celles d'Android.
10. Palette `NoteColor` recopiée dans `:shared` (pour le PC) ; un test Android vérifie qu'elle est égale à `Color`.
11. Éléments ou lignes ajoutés au même endroit des deux côtés : ceux de la version modifiée en dernier d'abord.
12. Une tâche cochée qui reçoit de l'autre appareil une sous-tâche non cochée est décochée (ce que fait déjà l'éditeur à l'ouverture).
13. La copie d'une note en conflit n'a pas de rappels (ils restent sur la note) et son titre n'est pas marqué (un texte « conflit »
    devrait être traduit, et identique sur les deux appareils) : à la 07 de signaler les copies si elle le veut.
14. Identité des copies de conflit et noms de leurs fichiers : un hachage non cryptographique du contenu (FNV), suffisant pour que les
    deux appareils créent la même copie.
15. `AGENTS.md` : une ligne ajoutée pour décrire `:shared` (la documentation complète reste à la 19).
