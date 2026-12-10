# Rapport de relecture : note ouverte actualisée (27), simulations, défaut de « simultane »

> Sous-étape [28](28-relecture-note-ouverte.md) de [app-linux-synchro](../app-linux-synchro.md). Relecture par `fable` / `high` du
> code et des commits de la [27](27-note-ouverte-actualisee.md) (`fa468e2e` à `9b78afd9`), sans le contexte de son auteur.
> La première version de ce rapport (`911f23ed`) est commitée **avant** les corrections ; D7, D8 et la fin (« Simulations sur
> le Pixel 7 », « Corrections ») ont été ajoutés ensuite.

## En-tête

| | |
| --- | --- |
| Commit relu | `1abee6f6` (`main`) ; code de l'app identique à `9b78afd9` (fin de la 27) |
| Date | 2026-11-14 |
| Méthode | Lecture ligne à ligne des commits de la 27 et du code qu'ils touchent, puis du moteur (`SyncSession`), des deux stores et de la fusion là où la 27 s'appuie dessus. Pour chaque doute : un test ou une simulation qui échoue sur le code actuel. Simulations réelles sur le Pixel 7 (`$PIXEL7_SERIAL`) avec une app PC d'essai, par le câble (port 47300). Le code est jugé, pas le rapport de la 27. |

## Synthèse

Le code de la 27 fait ce qu'il annonce, et sa partie la plus risquée tient : **un enregistrement de l'éditeur ne peut plus écraser
une version écrite par la synchro** (fusion dans la transaction, des deux côtés), et l'éditeur ouvert fusionne ce qui est écrit
sous lui avec une base juste. La sûreté ne dépend pas de la tenue de la note : la tenue ne sert qu'à ne pas changer le texte sous
le curseur. Aucune perte de contenu n'a été trouvée dans le code propre à la 27.

La relecture trouve pourtant **six défauts** (et deux autres ensuite, D7 et D8, pendant les simulations et la suite
complète), tous prouvés par un test qui échoue sur le code actuel. Les deux plus graves sont
dans le moteur commun et **antérieurs à la 27**, mais la 27 les rend plus faciles à atteindre (l'éditeur rend sa note après chaque
enregistrement, au lieu d'une fois à la fermeture) :

1. **D1, perte silencieuse (cause du défaut de `simultane`)** : une note rendue par son éditeur *pendant* que la session regarde
   les messages qui l'attendent est fusionnée dans le désordre. Un appareil perd sa propre modification, l'autre la garde, les
   deux se disent à jour. C'est exactement l'état relevé par la 27 (« le PC avait début / milieu / fin, le téléphone début /
   milieu »).
2. **D2, lignes en double** : quand des versions se croisent (les deux appareils écrivent la même note pendant que des messages
   sont en route, avec ou sans éditeur), la fusion peut ajouter une seconde fois des lignes que les deux versions avaient déjà.
   Rien n'est perdu, mais du texte est doublé sur les deux appareils. Les simulations du moteur ne le voyaient pas : elles
   vérifient qu'une ligne est présente, pas qu'elle l'est une seule fois.
3. **D3 (PC)** : après une version reçue dans une liste, le curseur du PC se retrouve dans un autre élément.
4. **D4 (Android)** : l'élément vide qu'on est en train d'écrire dans une liste disparaît quand une version arrive.
5. **D5 (Android et PC)** : l'éditeur ouvert du téléphone réenregistre seul une liste où le PC vient d'ajouter un élément encore
   vide : l'élément disparaît sous le curseur du PC et la note est redatée.
6. **D6 (PC, improbable)** : une version de la base annoncée à l'éditeur après un enregistrement qui l'a déjà fusionnée double
   une ligne.

Le défaut de `simultane` ne vient **ni des commandes d'essai ni d'Android** : il est dans le moteur (D1). Il ne se reproduit pas
à la demande sur le téléphone (0 échec sur 150 passages ici, voir « Simulations »), parce que la fenêtre est de l'ordre de la
milliseconde ; il se reproduit à tous les coups dans un test qui place la remise de la note entre deux regards de la session.

## Ce qui a été lu

Les sept commits de la 27 (`git show`), puis ligne à ligne : `NoteEditorState`, `EditorStore`, `ListEditorState.load`,
`NotesDatabase.observe`, `EditingNotes`, `DesktopSyncStore.applyIncoming` (PC) ; `NoteModel` en entier, `EditActivity`
(`showStoredChange`, `showMerged`, `saveNote`, `resetIdleTimer`, cycle de vie), `EditNoteActivity`, `EditListActivity`,
`ListManager.load`, `UiExtensions` (`replaceDifference`, `replaceFormatting`), `BaseNoteDao`, `NotesBeingEdited`,
`AndroidSyncStore`, `SyncDao`, `SyncTracking` (triggers, origine), `SyncManager`, `SyncDebugReceiver` (Android) ; `SyncSession`
en entier, `SyncRunner`, `NoteMerge`, la partie de `TextMerge` qui traite ce que les deux versions ont changé (`:shared`) ; les
tests de la 27 (`EditorFollowsSyncTest`, `AndroidSyncStoreTest`, `SyncSynchronisationTest`, `SyncBothHeldTest`) et le scénario
`simultane` de `scripts/sync-e2e.sh`.

## Défauts

Les tests de preuve sont commités avec ce rapport, **ignorés** (`@Ignore("Relecture 28, défaut N")`) : retirer l'`@Ignore` pour
les voir échouer. Ils deviennent des tests de non-régression avec les corrections.

### D1. Une note rendue pendant que la session regarde ce qui l'attend : fusion dans le désordre, perte silencieuse

- **Où** : `shared/…/sync/engine/SyncSession.kt`, `processReceived` et `apply` : chaque message de notes en attente est regardé
  l'un après l'autre, et `store.isEditing(id)` est relu pour chacun.
- **Constat** : l'éditeur vit sur un autre fil que la session (fil principal d'Android, fil de l'interface du PC). S'il rend la
  note entre le regard porté sur le premier message en attente et celui porté sur le suivant, le premier reste en attente (note
  encore tenue) et le suivant est appliqué (note rendue) : **une version plus récente est fusionnée avant une plus ancienne**.
  Quand l'ancienne est fusionnée ensuite, la base gardée est déjà la version récente : l'ancienne passe pour un changement de
  l'autre appareil et est écrite telle quelle, « comme reçue » (jamais renvoyée).
- **Scénario** (celui de `simultane`) : la note est tenue des deux côtés, chacun a écrit sa ligne. Le PC rend la sienne : il
  fusionne, accuse, envoie la note fusionnée. Sur le téléphone, deux messages attendent alors : la version du PC d'avant la fusion,
  puis la note fusionnée. L'éditeur du téléphone rend la note pendant que la session traite l'arrivée du second : la note
  fusionnée est écrite d'abord, puis la version d'avant par-dessus. **Le téléphone a « début / milieu », le PC « début / milieu /
  fin », les deux sont « à jour ».** Une modification suivante du téléphone efface alors la ligne sur le PC aussi.
- **Preuve** : `SyncReleaseOrderTest` (`shared/src/commonTest/…/sync/engine/`), trois tests rouges : dans les deux sens
  (« expected: phone: début/milieu/fin… but was: phone: début/milieu »), et 220 ordres en échec sur 4 000 quand la note est
  rendue à n'importe quel regard. `./gradlew :shared:jvmTest --tests '*SyncReleaseOrderTest*'`.
- **Pourquoi `SyncBothHeldTest` (27) ne le voit pas** : il rend la note entre deux appels de la session, jamais au milieu d'un
  appel ; il faut deux fils, ou un store qui rend la note entre deux `isEditing`.
- **Ancienneté** : antérieur à la 27 (07, 23). Avant la 27, la note n'était rendue qu'à la fermeture de l'éditeur ; depuis, elle
  l'est après chaque enregistrement : la fenêtre s'ouvre à chaque fois que les deux appareils écrivent la même note.
- **Correctif prévu** : la session garde l'ordre par note : une version reçue pour une note attend tant qu'une version plus
  ancienne de la même note attend (dans un message d'avant, ou plus haut dans le même message).

### D2. Des versions qui se croisent : des lignes en double

- **Où** : `SyncSession.onAck` (choix de la base quand un accusé arrive alors que des versions plus anciennes de l'autre appareil
  attendent encore, `crossedAcknowledged`) et `TextMerge.appendBothChanged` (deux ajouts au même endroit qui se recouvrent en
  partie sont mis l'un après l'autre).
- **Constat** : quand la base d'une fusion est un ancêtre commun trop ancien (elle n'a pas ce que les deux versions ont déjà en
  commun), les deux versions ont « ajouté » les mêmes lignes chacune de son côté. Si les deux ajouts sont identiques, la fusion
  n'en garde qu'un ; s'ils se recouvrent seulement (l'un a deux lignes de plus au-dessus, l'autre une de plus au-dessous), elle
  garde les deux : **les lignes communes sont doublées**. Le moteur donne une telle base dans au moins deux cas : (a) une
  version de cet appareil est accusée par l'autre (qui l'a fusionnée) pendant que des versions plus anciennes de l'autre
  attendent ici un éditeur ; (b) sans aucun éditeur, quand plusieurs versions de chaque appareil se croisent sur le canal.
- **Scénario** : les deux appareils écrivent la même note au même moment (deux personnes, ou un enregistrement automatique
  pendant qu'on tape sur l'autre). Exemple relevé : le téléphone a enregistré « t4 / t5 / t1 » puis ajouté « t7 / t8 »
  au-dessus ; le PC a fusionné la première version et ajouté « c6 ». Résultat des deux côtés : « t7 / t8 / t4 / t5 / t1 /
  **t4 / t5 / t1** / c6 … ».
- **Preuve** : `SyncOnceSimulationTest` (`:shared`, nouvelle simulation : chaque ligne écrite doit être là **une** fois), trois
  tests rouges : 978 scénarios sur 6 000 avec des éditeurs, 220 sur 6 000 **sans éditeur**, 210 sur 6 000 avec des coupures ;
  toujours des doubles, jamais une perte. Vu aussi avec le vrai éditeur d'Android (`EditorFollowsSyncTest`, « lines written on
  both devices with the editor open are all there once », graine 4).
  `./gradlew :shared:jvmTest --tests '*SyncOnceSimulationTest*'`.
- **Pourquoi les simulations d'avant ne le voient pas** : `SyncSessionSimulationTest` vérifie qu'une étiquette de test est
  présente (`containsMatchIn`), pas qu'elle l'est une seule fois.
- **Ancienneté** : antérieur à la 27 (04, 07). Il faut que les messages se croisent : rare sur un canal qui répond en quelques
  millisecondes, courant dans une simulation qui les mélange.
- **Correctif** : fait en partie, voir « Corrections ». (1) Fusion de texte : deux ajouts au même endroit sont réunis (ce
  qu'ils ont en commun, dans l'ordre, n'est gardé qu'une fois) au lieu d'être mis bout à bout : fait. (2) Moteur : un ancêtre
  commun juste pour chaque note quand des versions se croisent : **non fait** (limite connue, sous-étape à ouvrir).

### D3. PC : après une version reçue, le curseur d'une liste est dans un autre élément

- **Où** : `desktop/…/editor/list/ListEditorState.kt`, `load` : le focus est remis à la même **position**, pas au même élément.
- **Constat** : l'autre appareil ajoute deux éléments en tête ; l'élément qu'on écrivait descend de deux places, le curseur
  reste à l'ancienne place : la frappe suivante va dans un autre élément. Avant la 27, `load` ne tournait presque jamais
  pendant l'édition (note tenue de l'ouverture à la fermeture).
- **Preuve** : `NoteEditorListTest.theCursorStaysInItsItemWhenAnotherDeviceAddsItemsAbove` : rouge (« expected: Banque ! but
  was: Lait »). `./gradlew :desktop:test --tests '*NoteEditorListTest*'`.
- **Correctif prévu** : retrouver l'élément (même texte, même niveau, même rang parmi ses semblables), comme Android le fait.

### D4. Android : l'élément vide en cours d'écriture disparaît quand une version arrive

- **Où** : `android/…/listitem/ListManager.kt`, `load` ; `EditActivity.showStoredChange` (la note fusionnée n'a pas les éléments
  vides, que l'éditeur n'enregistre jamais).
- **Constat** : on touche « Ajouter un élément » (élément vide, curseur dedans) ; rien n'est à enregistrer, la note est rendue ;
  une version du PC arrive : la liste est rechargée sans l'élément vide, le curseur est perdu.
- **Preuve** : `EditorFollowsSyncTest` « the empty item being written stays when the computer changes the list » : rouge
  (« expected: [Beurre, Lait, Pain, ] but was: [Beurre, Lait, Pain] »).
- **Correctif prévu** : `load` remet l'élément vide qui avait le curseur, après l'élément qui le précédait.

### D5. L'éditeur ouvert du téléphone retire l'élément vide que le PC vient d'ajouter, et redate la note

- **Où** : le PC enregistre l'élément vide en cours d'écriture (`ListEditorState.noteItems`), Android ne les enregistre jamais
  (`NoteModel.getBaseNote`, `withoutEmptyItems`) et tient pour « modifiée » une liste dont la base en a un.
- **Constat** : la liste est ouverte des deux côtés. Sur le PC, on ajoute un élément et on réfléchit : après une seconde le PC
  l'enregistre, vide. Le téléphone le reçoit, le montre, se croit modifié (sa note sans les vides ≠ la base), et l'enregistre
  cinq secondes plus tard **sans geste de l'utilisateur** : l'élément vide est retiré sur le PC, sous le curseur, et la note
  prend la date du téléphone.
- **Preuve** : `EditorFollowsSyncTest` « an empty item the computer is writing is not removed by the open editor of the phone » :
  rouge (« expected: [Lait, Pain, ] but was: [Lait, Pain] »).
- **Ancienneté** : l'écart entre les deux éditeurs date de la 11 ; il ne se voyait qu'à la fermeture de l'éditeur du
  téléphone. La 27 le montre en direct.
- **Correctif prévu** : le PC fait comme Android, il n'enregistre pas un élément vide (sauf une tâche vide qui a des
  sous-tâches) ; son élément vide en cours d'écriture reste à l'écran après une fusion, comme en D4.

### D6. PC : une version de la base annoncée après l'enregistrement qui l'a fusionnée double une ligne

- **Où** : `desktop/…/editor/NoteEditorState.kt`, `onStored` : toute version différente de la base est fusionnée, même plus
  ancienne que la base.
- **Constat** : l'éditeur apprend les versions de la base par un flux, sur son fil, quelques millisecondes après leur écriture.
  Si un enregistrement de l'éditeur passe entre l'écriture d'une version par la synchro et son annonce, il la fusionne ; quand
  elle est annoncée ensuite, elle est fusionnée une seconde fois, à l'envers : « A / 01A / B / C » au lieu de « 01A / B / C ».
- **Portée** : il faut un enregistrement (Ctrl+S) dans les millisecondes qui suivent une écriture de la synchro : improbable.
  Android n'a pas ce défaut (il relit la base sous le verrou des enregistrements au lieu de recevoir la version).
- **Preuve** : `NoteEditorStateTest.anOlderVersionOfTheDatabaseToldAfterASaveThatMergedItChangesNothing` : rouge.
- **Correctif prévu** : l'éditeur garde la révision de la version dont il vient et ignore une version plus ancienne.

### D7. Android : une ligne commencée là où le PC en ajoute une est collée à la sienne (trouvé par les simulations, après le premier commit de ce rapport)

- **Où** : `TextMerge.appendBothChanged` (un saut de ligne ajouté par une version et la ligne ajoutée par l'autre au même endroit
  sont comparés mot à mot : les deux sauts de ligne passent pour le même) et `EditNoteActivity.showMerged` (ce qui est ajouté
  au curseur passe avant le curseur).
- **Constat** : sur le téléphone, on appuie sur Entrée à la fin du texte à l'instant où une ligne du PC, ajoutée au même
  endroit, est écrite en base (la note n'est tenue qu'à partir de cette touche, trop tard pour cette version). La fusion ne
  garde qu'un saut de ligne, le curseur se retrouve à la fin de la ligne du PC, et la frappe suivante s'y colle : « c10x1t10y1 »
  au lieu de deux lignes. Rien n'est perdu, mais deux lignes sont mêlées.
- **Preuve** : vu sur le Pixel 7 (simulation des éditeurs, passage 10) ; `TextMergeTest.aLineBreakAddedWhereTheOtherVersion
  AddedALineKeepsBoth` et `EditorFollowsSyncTest` « a new line started where the computer adds a line stays, with the
  cursor » : rouges (« expected: moi / PC but was: PCmoi »).

### D8. Tests Android : un test d'éditeur relancé en premier fait échouer 76 tests (trouvé par la suite complète)

- **Où** : `NotesDatabase.getTestDatabase` : la base de test, unique, n'est jamais refaite.
- **Constat** : un éditeur prend la base de test pour instance de l'app ; un test suivant qui vide l'instance
  (`clearInstance`, tests du chiffrement) la ferme ; tous les tests d'après échouent (« Database is closed »). Dans l'ordre
  habituel, les tests du chiffrement passent avant ceux des éditeurs. Mais Gradle relance en premier une classe qui a échoué
  au passage d'avant : après un test d'éditeur rouge (la règle « d'abord un test qui échoue » en fait à chaque correction),
  la suite suivante échoue en cascade.
- **Preuve** : première suite complète de cette sous-étape : 76 échecs sur 828, tous après `EditorFollowsSyncTest` ; rejoué
  avec quatre classes (`HiddenNotesDaoTest`, `EncryptionToggleCrashTest`, `EncryptionTransitionCrashTest`,
  `EditorFollowsSyncTest`) : 8 échecs avant, 0 après.

## Points douteux vérifiés, sans défaut

| Point | Verdict | Preuve |
| --- | --- | --- |
| Un enregistrement d'Android écrase-t-il une version écrite depuis sa lecture ? | Non : `NoteModel.write` relit la note dans sa transaction et fusionne avec la version dont l'éditeur vient (`from`) | Lecture ; `AndroidSyncStoreTest` « a save of the editor never writes over… » (27) ; simulation `EditorFollowsSyncTest` « lines written on both devices… » (24 scénarios : aucune perte) |
| Deux enregistrements qui se chevauchent se fusionnent-ils entre eux ? | Non : `lastWritten` donne au second la note du premier pour base (`0b0d3247`) | Lecture ; `NoteModelConcurrentSaveFuzzTest`, `NoteModelLifecycleFuzzTest` verts |
| L'éditeur d'Android fusionne-t-il avec une base fausse (`originalNote`) ? | Non : la base n'avance que quand l'éditeur a montré la version (`rebased`, comparaison d'instance), et deux `showStoredChange` concurrents ne s'appliquent pas deux fois | Lecture |
| La note tenue pendant l'ouverture (preuve de la 23) | Tenue avant la lecture, rendue à la fin du chargement seulement | Lecture ; `AndroidSyncStoreTest` (23) vert |
| Une note seulement ouverte est-elle réenregistrée (écho, date changée) ? | Non, pour une note et pour une liste (cochés, sous-tâches) ; hors D5 | `EditorFollowsSyncTest` « a note / a list that only shows what the computer changed is not saved by the phone » (ajoutés, verts) : date et origine inchangées |
| Écho sans fin entre deux éditeurs ouverts | Non : une version reçue n'est enregistrée que si la fusion diffère de la base ; sans frappe, les échanges s'arrêtent | Lecture ; mêmes tests |
| `simultane` avec la vraie base d'Android, dans n'importe quel ordre, avec coupures | Aucune perte quand la note est rendue entre deux appels de la session | `AndroidSyncStoreTest` « a note held and changed on both devices then given back in any order loses nothing » (ajouté, 400 ordres, vert) |
| Origine des écritures (`SyncState.remoteOrigin`) : une écriture locale peut-elle être marquée « reçue » ? | Non : posée et retirée dans la transaction de la synchro, les autres écritures attendent | Lecture (`applyRemoteChanges`, triggers) |
| Pièces jointes et rappels changés dans l'éditeur | Appliqués à ce que la base tient, dans une transaction | Lecture ; `AndroidSyncStoreTest` « a reminder added in the editor keeps one received… » (27) |
| Enregistrement qui continue après la fermeture | `NonCancellable`, la note n'est rendue qu'après le dernier enregistrement (`pendingSaves`, `onCleared`) | Lecture ; `EditListUnindentSubtaskTest` |
| Appairages périmés sur le téléphone (deux « laptop » à la même adresse, laissés par les essais) | Sans effet : refusés à la poignée de main TLS, le canal ouvert n'est pas coupé | Journal du PC d'essai : « Connexion entrante abandonnée : certificate_unknown », 20 passages sur 20 |
| Annulation après une version reçue | Historique repris à zéro (choix 2 de la 27), des deux côtés | Lecture |

Remarques sans correction :

- **Note supprimée définitivement sur l'autre appareil pendant qu'on tape sur le PC** : si la frappe tombe dans la seconde qui
  suit la suppression, l'éditeur du PC se ferme et ces caractères sont perdus (`EditorStore.save` rend `null`). Android, lui,
  fait revenir la note. Comportement d'avant la 27 sur le PC, cas très étroit : laissé.
- **`showStoredChange`, copies d'un conflit de type** : `insertCopies` suspend entre le calcul de la fusion et son affichage ;
  une frappe pendant ces millisecondes serait remplacée. Seulement quand une note devient liste d'un côté et est réécrite de
  l'autre, et l'éditeur se rouvre alors : laissé.
- **Enregistrement automatique désactivé sur Android** (réglage) : la note reste tenue du premier changement à la fermeture,
  comme avant la 27 ; rien n'est perdu.
- **Beaucoup d'étiquettes** : chaque changement d'étiquette renvoie toute la liste, et le téléphone la refusionne ; avec 2 000
  étiquettes (essai de charge), il ne suit plus et le canal est fermé puis rouvert en boucle. Sans rapport avec la 27, hors
  d'un usage réel ; à savoir.

## Le défaut de `simultane`

- **Cause** : D1, dans le moteur. Ni les commandes d'essai (`append` relit puis réécrit, mais la note est tenue : rien ne
  s'intercale), ni `AndroidSyncStore`, ni `SyncManager`.
- **Ce qui a été écarté, avec preuve** : le store d'Android (400 ordres avec coupures sur la vraie base : vert) ; les
  appairages périmés (TLS) ; la charge du PC (30 passages sur 30 avec 14 boucles actives) ; l'ordre et l'écart des deux remises
  (30 sur 30, écart de 0 à 1,5 s dans les deux ordres).
- **Les échecs « rien après 10 s » de la 27** (3 sur 17) ne se reproduisent pas ici (0 sur 150). Le téléphone portait alors
  environ 300 notes laissées par des passages `--keep` : `dump` y prend 4 à 7 s, et l'attente de 10 s du script ne laisse
  qu'un ou deux essais ; avec une suite Gradle en parallèle sur le PC, c'est l'explication la plus probable de ces échecs
  d'attente, sans rapport avec D1. Les notes laissées ont été supprimées (313) : `dump` prend maintenant moins d'une seconde.

## Simulations sur le Pixel 7

Pixel 7 (`$PIXEL7_SERIAL`) et app PC d'essai (`--trial`, dossier neuf à chaque série), par le câble (`adb reverse`, port
47300), jamais le port 47231 ni le vrai dossier. Scripts du dossier de travail de la session (non commités ; leur principe est
décrit ici). À chaque passage, une note neuve, puis comparaison du contenu des deux côtés : même texte, **chaque ligne écrite
présente une seule fois**.

### Avant les corrections (build de la 27)

| Série | Ce qui est fait | Passages | Échecs |
| --- | --- | --- | --- |
| `simultane`, comme le script | note tenue des deux côtés (`edit-begin` / `edit begin`), modifiée des deux côtés, rendue au même instant | 30 | 0 |
| `scripts/sync-e2e.sh --usb --keep appairage conflit simultane …` | le vrai script, `conflit` puis `simultane` en boucle | 8 | 0 |
| `simultane`, appairage périmé sur le téléphone | un autre PC d'essai appairé avant, à la même adresse | 20 | 0 |
| `simultane` sous charge, ordre au hasard | 14 boucles actives sur le PC ; l'un rend la note, l'autre 0 à 1,5 s après, dans les deux ordres | 30 | 0 |
| flux | le PC écrit 30 versions pendant que le téléphone tient la note, puis la rend au milieu | 22 | 0 |
| flux, 300 étiquettes | idem, la session du téléphone ralentie par 300 étiquettes à relire | 40 | 0 |
| **Total** | | **150** | **0** |

Le défaut D1 ne se voit donc pas à la demande sur le téléphone : il faut que la note soit rendue entre deux regards de la
session, à la milliseconde près, avec au moins deux messages en attente (le PC n'en garde que quatre en vol). La 27 l'a vu une
fois en une trentaine de passages ; la preuve est le test `SyncReleaseOrderTest`, qui place la remise à cet endroit et échoue
à tous les coups avant la correction. Un essai à 2 000 étiquettes pour élargir la fenêtre a seulement montré que le téléphone
ne suit plus à cette charge (voir les remarques).

### Avec les vrais éditeurs, avant D7

Première série de la simulation des éditeurs (build corrigé de D1 à D6) : 16 passages, **1 échec** (passage 10 : « c10x1t10y1 »,
deux lignes collées, rien de perdu) : c'est D7, corrigé ensuite.

### Après les corrections (build de `a1919164`, installé sur le Pixel 7)

| Série | Ce qui est fait | Passages | Pertes | Doubles |
| --- | --- | --- | --- | --- |
| **Éditeurs** | note ouverte dans le **vrai éditeur du téléphone** (frappe par `adb shell input`) et dans celui du **PC** (fenêtre sur un bus D-Bus privé) ; 4 à 8 pas au hasard : une ligne tapée sur le téléphone, une ligne écrite par le PC (note tenue, lue, écrite, rendue, comme son éditeur), une attente de 6 s (enregistrement automatique), et une fois sur trois **les deux au même moment**. Cinq fins, 10 passages chacune : attente puis fermeture ; **éditeur fermé aussitôt après une frappe** ; **app quittée après une frappe puis tuée** (`am kill`) et rouverte ; **liaison coupée** pendant deux pas (renvoi du câble retiré) ; **éditeur fermé pendant que le PC écrit** | 50 (459 lignes écrites) | 0 | 0 |
| **`simultane`** | note tenue des deux côtés, modifiée des deux côtés, rendue par l'un puis par l'autre 0 à 1,5 s après, dans un ordre au hasard | 50 | 0 | 0 |
| **Listes** | liste ouverte dans les deux vrais éditeurs ; éléments ajoutés et cochés des deux côtés, une fois sur deux au même moment (chaque côté écrit comme son éditeur : liste tenue, lue, écrite, rendue) | 20 (126 éléments) | 0 | 0 |
| **Flux** | le PC écrit quatre versions d'un coup pendant que le téléphone tient la note, qui la rend à un moment au hasard des 400 premières millisecondes | 20 | 0 | 0 |
| **Total** | | **140** | **0** | **0** |

Pendant ces séries, l'éditeur ouvert a montré une version écrite en base 211 fois sur le téléphone (85 + 126) et 407 fois sur
le PC (279 + 128) : lignes de journal sans contenu des deux apps (« Open note: a version written in the database is shown »,
« Note ouverte : version changée en base montrée dans l'éditeur »). Limites de ces simulations : le PC n'a pas de frappe réelle
(aucune injection de touches dans une fenêtre du bureau : ses écritures passent par `--control`, note tenue) ; dans une liste,
le téléphone écrit par le récepteur de debug, note tenue, pas par le clavier.

Rejouer : les séries tiennent en quatre boucles de quelques dizaines de lignes de shell autour de
`adb -s $PIXEL7_SERIAL shell am broadcast … SyncDebugReceiver` (`create`, `open`, `edit-begin`, `append`, `edit-end`, `dump`),
`adb shell input tap 540 1400`, `input keyevent 66`, `input text`, et des commandes `--control` de l'app PC (`note get`,
`note update`, `edit begin`, `edit end`, `window open-note`). `scripts/sync-e2e.sh --usb --window simultane ouverte editeur`
en rejoue l'essentiel.

## Corrections

Chaque test échouait avant sa correction et passe après (colonne « Preuve »).

| Défaut | Correction | Où | Preuve (rouge avant, verte après) |
| --- | --- | --- | --- |
| **D1** | La session fusionne les versions reçues pour une note dans l'ordre de leur envoi : une version attend tant qu'une plus ancienne de la même note attend, dans un message d'avant ou plus haut dans le sien | `SyncSession.processReceived`, `apply` | `SyncReleaseOrderTest` (3 tests ; 220 ordres sur 4 000 en échec avant) ; `simultane` 50 sur 50 |
| **D2** (en partie : **limite connue**) | La fusion de texte réunit les lignes que les deux versions ont ajoutées au même endroit : celles qu'elles ont en commun ne sont gardées qu'une fois. Le reste (les mêmes lignes de part et d'autre d'une ligne de la base, ordre différent d'une fusion à l'autre) demande que la session garde un ancêtre commun par note : **non fait**, à traiter dans une sous-étape à part | `TextMerge.appendUnion` | `TextMergeTest.linesBothAddedAtTheSamePlaceWithOthersAroundThemAreThereOnce` ; `EditorFollowsSyncTest` « lines written on both devices with the editor open are all there once » (24 scénarios avec le vrai éditeur) ; mesure : `SyncOnceSimulationTest`, **ignoré**, 978 / 220 / 210 scénarios sur 6 000 avant, 763 / 57 / 71 après (jamais une perte) |
| **D3** | Le curseur reste dans son élément, retrouvé par son texte, son niveau et son rang | `ListEditorState.load` (PC) | `NoteEditorListTest.theCursorStaysInItsItemWhenAnotherDeviceAddsItemsAbove` |
| **D4** | L'élément vide qui avait le curseur est remis après l'élément qu'il suivait, sans entrer dans l'historique | `ListManager.load`, `putBackEmptyItem` (Android) | `EditorFollowsSyncTest` « the empty item being written stays when the computer changes the list » |
| **D5** | Le PC fait comme Android : un élément sans texte n'est pas un élément de la note (ni enregistré, ni envoyé ; sauf une tâche vide qui a des sous-tâches), et celui qu'on écrit reste à l'écran après une fusion | `ListEditorState.noteItems`, `load` (PC) | `NoteEditorListTest.anItemStillEmptyIsNotSavedAndStaysWhenAnotherDeviceChangesTheList` (le test Android de la première version du rapport, qui jouait un PC d'avant, est retiré : un PC non mis à jour garde le défaut) |
| **D6** | L'éditeur garde la révision de la version dont il vient et ignore une version plus ancienne | `NoteEditorState.baseRevision`, `EditorStore.saveStored` (PC) | `NoteEditorStateTest.anOlderVersionOfTheDatabaseToldAfterASaveThatMergedItChangesNothing` |
| **D7** | Des lignes vides ajoutées par une version là où l'autre ajoute des lignes sont gardées, devant ; dans l'éditeur d'Android, ce qui est ajouté au curseur va après le curseur | `TextMerge.appendBothChanged` ; `EditActivity.keepingCursorBefore`, `EditNoteActivity.showMerged` | `TextMergeTest.aLineBreakAddedWhereTheOtherVersionAddedALineKeepsBoth` ; `EditorFollowsSyncTest` « a new line started where the computer adds a line stays, with the cursor » ; éditeurs 50 sur 50 |
| **D8** | La base de test est refaite quand un test l'a fermée | `NotesDatabase.getTestDatabase` | les quatre classes citées : 8 échecs avant, 0 après ; suite complète verte deux fois |

Tests ajoutés qui passaient déjà (non-régression) : `AndroidSyncStoreTest` « a note held and changed on both devices then given
back in any order loses nothing » (400 ordres, coupures, vraie base) ; `EditorFollowsSyncTest` « a note / a list that only shows
what the computer changed is not saved by the phone ».

## Ce qui n'a pas été vérifié

- La frappe réelle dans la fenêtre du PC (voir « Simulations ») ; le Wi-Fi (tout par le câble) ; le Pixel 9a et le vrai PC.
- La fusion des listes (`ItemsMerge`) n'a pas de simulation « une seule fois » comme celle du texte : les 126 éléments des
  simulations réelles n'ont montré ni perte ni double, mais les croisements y sont moins mélangés que dans une simulation en
  mémoire.
- D2 reste ouvert pour le cas des versions croisées (limite connue) : fréquence réelle non mesurée ; sur un canal qui répond en
  quelques millisecondes, il faut deux enregistrements dans la même fenêtre des deux côtés, plusieurs fois de suite.
