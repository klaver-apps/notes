# 06 Base de données desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 04. Statut : tableau de la spec.

## Objectif

L'app PC stocke les notes de façon durable et chiffrée (les notes masquées y sont), garde sa clé de façon sûre, range les pièces jointes
sur disque, et offre une couche d'accès aux données (lectures observables, écritures) utilisée par l'interface (09 et suivantes) et par la
synchro (07). Le suivi des changements y a la même signification que sur Android (03), pour que la synchro soit symétrique.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises », « Règles communes » (règle 2 : dossier de données isolé)
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) et de la [04](04-shared-modeles-fusion.md)
4. `android/src/main/java/com/klaver/notes/data/dao/` pour les requêtes dont l'interface aura besoin

## Contexte utile

- Room fonctionne sur JVM desktop avec `BundledSQLiteDriver` (Room KMP) ; SQLCipher n'y est pas fourni d'office : à évaluer.
- Sur le laptop : KDE Wallet (`kwallet-query` présent ; Plasma 6 expose aussi l'API Secret Service), pas de `secret-tool`.
- Besoins de l'interface (09 à 17) : notes par dossier, par étiquette, sans étiquette, épinglées, recherche, tris ; création, modification,
  déplacement, suppression ; étiquettes ; pièces jointes ; notes masquées accessibles seulement une fois déverrouillées (13).
- Besoins de la synchro (07) : ceux listés par la 03 pour Android, côté PC.

## Tâches

1. Base PC chiffrée, clé stockée de façon sûre, schéma versionné avec migrations.
2. Stockage des pièces jointes sur disque.
3. Couche d'accès aux données pour l'interface et pour la synchro, travail hors du fil de l'interface.
4. Jeu de données de test réutilisable par les sous-étapes d'interface (notes, listes, étiquettes, pièces jointes, notes masquées).
5. Tests.

## Choix techniques

À la charge du sous-agent : moteur et bibliothèque de base, chiffrement, stockage de la clé (et repli si le portefeuille est indisponible),
partage ou non de code avec la base Android, organisation des pièces jointes, forme de l'API. Les exposer dans « Notes du sous-agent »
(choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin
d'étape ».

## Hors périmètre

Interface (09 et suivantes), déverrouillage par mot de passe de session (13), synchro (07), sauvegardes (15).

## Conditions de succès

- Tests de `:desktop` et `:shared` verts ; `ktfmtCheck` vert.
- Le fichier de base n'est pas lisible sans la clé (test).
- API documentée pour la 07 et pour les sous-étapes d'interface.

## Actions de l'utilisateur

Aucune (si l'accès au portefeuille KDE demande une confirmation de l'utilisateur, le noter dans « Questions pour l'utilisateur » et
utiliser un repli pendant les tests).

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

### Ce qui a été fait (2026-11-12)

L'app PC a ses données : une **base SQLite chiffrée en entier** (`notes.db`), des **pièces jointes chiffrées** sur disque, une **clé
gardée par le portefeuille du bureau** (KDE Wallet) ou, à défaut, par un fichier, et une **couche d'accès** (lectures observables,
écritures en transaction, suivi des changements identique à celui d'Android) pour l'interface (09 et suivantes) et la synchro (07).
L'app ouvre ses données au démarrage, avec ou sans fenêtre ; rien n'est encore affiché (09).

Tout est dans `desktop/src/main/kotlin/com/klaver/notes/desktop/data/` :

| Fichier | Contenu |
| --- | --- |
| `NotesStorage.kt` | Le dossier de données ouvert d'un bloc : verrou (une app par dossier), clé, base, pièces jointes, clé de la synchro |
| `NotesDatabase.kt` | La base : `read` / `write` (suspend), `readBlocking` / `writeBlocking`, `observe…` (Flow), raccourcis pour l'interface |
| `NotesAccess.kt` | `NotesReader` (tout ce qui se lit) et `NotesWriter` (tout ce qui s'écrit, avec le suivi des changements) |
| `Models.kt` | `StoredNote`, `StoredLabel`, `DeletedNote`, `DeletedLabel`, `StoredAttachment`, `DeviceSync`, `NoteQuery`, `NoteSort`, `newSyncId` |
| `Schema.kt`, `Sql.kt` | Tables, versions et migrations ; connexion JDBC chiffrée |
| `AttachmentStore.kt`, `AttachmentCipher.kt` | Fichiers des pièces jointes et leur chiffrement |
| `MasterKey.kt`, `KeyVault.kt`, `SecretStores.kt`, `SessionBus.kt` | La clé, où elle est gardée (portefeuille ou fichier), le dialogue avec KDE Wallet par D-Bus |
| `SampleData.kt` | Le jeu de notes d'essai |
| `DataDump.kt` | État et contenu de la base en JSON (commandes `--control "data …"`) |

Ailleurs : `Main.kt` (ouverture et fermeture des données, code de sortie 5), `LaunchOptions.kt` (`--key-store`, `--sample-data`),
`sync/ControlSocket.kt` (`data status`, `data dump`), `sync/SyncService.kt` (magasin d'identité en paramètre),
`shared/…/transport/DeviceIdentity.kt` (`Pkcs12IdentityStore` avec mot de passe), `gradle/libs.versions.toml` et
`desktop/build.gradle.kts` (pilote SQLite, `kotlinx-coroutines-test`), `desktop/schemas/1.sql` (schéma de la version 1).

### Choix retenus, options écartées, risques

1. **Moteur : SQLite, fichier chiffré en entier au format SQLCipher 4** (AES-256, chaque page authentifiée, schéma et index compris),
   par le pilote JDBC `io.github.willena:sqlite-jdbc` 3.53.4.0 (le pilote `org.xerial:sqlite-jdbc` compilé avec SQLite3 Multiple
   Ciphers ; Apache 2.0, bibliothèque native embarquée pour Linux x86-64 et arm64). La clé est donnée brute (256 bits) : rien n'est
   dérivé d'un mot de passe, l'ouverture prend 2 ms. Journal en mode WAL (chiffré aussi), `synchronous = FULL`, tables temporaires en
   mémoire. C'est le même format que la base chiffrée d'Android : avec la clé, l'outil `sqlcipher` sait ouvrir le fichier.
   *Écartés* : **Room sur JVM** avec `BundledSQLiteDriver` (pas de chiffrement, et aucun SQLCipher officiel pour le bureau : il aurait
   fallu écrire un pilote Room au-dessus de JDBC, pour un schéma de neuf tables) ; **chiffrer valeur par valeur** dans un SQLite en clair
   (le schéma, le nombre de notes, les tailles et les révisions restent lisibles, et il n'y a plus de requêtes possibles) ; **un fichier
   chiffré par note** (pas de transaction entre une note, sa révision et sa base de fusion). *Risque* : une bibliothèque tierce de plus,
   tenue par une personne (elle suit SQLite de près : 3.53.4 en juillet 2026) ; le jar pèse 16 Mo parce qu'il embarque les bibliothèques
   de tous les systèmes (à alléger par la 16). Elle extrait sa bibliothèque native dans le dossier temporaire à chaque lancement (propriété
   `org.sqlite.lib.path` pour l'éviter, à voir par la 16 si `/tmp` est monté `noexec`).
2. **Pas de code partagé avec la base Android** (la spec le prévoyait). La note du PC **est** le modèle commun `Note` de `:shared`,
   enregistré tel quel en JSON (`SyncFormat.encodeNote`, sous sa forme canonique `Note.canonical()`), avec `folder` et `hidden`
   recopiés en colonnes pour filtrer. Pas de `BaseNote`, pas de conversion, pas d'`order` dans les listes (`Note.items` est dans l'ordre
   de la liste). **L'identité d'une note sur tous les appareils (`syncId`) est sa clé sur le PC** : il n'y a pas d'autre identifiant,
   donc pas de table `NoteSync` (révision et origine sont des colonnes de `Note` et de `Label`).
3. **Suivi des changements : même sens que sur Android (03), tenu par le code et non par des triggers.** Compteur par base
   (`revision()`), révision et origine sur chaque note et étiquette, traces de suppression (`DeletedNote`, `DeletedLabel`), identité de
   la base (`databaseId()`), « pas d'écho » par l'origine du bloc d'écriture (`write(origin = appareil)` = `applyRemoteChanges`), une
   note réécrite à l'identique n'est pas un changement, une note supprimée puis réécrite (« Annuler », ou reçue à nouveau) retrouve son
   identité et perd sa trace, une étiquette renommée garde la sienne. *Pourquoi pas des triggers* : sur le PC, tout passe par
   `NotesWriter` (la connexion est privée à `NotesDatabase`, personne d'autre n'écrit de SQL) et la note est un seul JSON à comparer ;
   le suivi se lit dans le code et se teste directement. *Risque* : une future écriture SQL hors de `NotesWriter` ne serait pas
   suivie ; la règle est écrite dans `AGENTS.md`.
4. **Clé : un secret de 32 octets (`MasterKey`), trois clés dérivées** (HKDF-SHA256 : base, pièces jointes, mot de passe du fichier
   de la clé de synchro). **Où il est gardé** : `key.json` du dossier de données le dit (rien de secret dedans).
   - **KDE Wallet** (portefeuille par défaut, dossier `Notes`, entrée `master-key-<aléatoire>`) pour le dossier de données de
     l'utilisateur, quand le portefeuille est là. L'app parle au démon par D-Bus (`org.kde.KWallet`), avec un petit client D-Bus écrit
     pour l'app (`SessionBus.kt`, 400 lignes : authentification, appel de méthode, réponse).
   - **Fichier `master.key`** (`rw-------`, comme une clé SSH) sinon : pas de portefeuille, portefeuille qui refuse, ou **dossier de
     données d'un essai** (`--data-dir`, `NOTES_DATA_DIR`) : le portefeuille de l'utilisateur ne se remplit pas de clés d'essais.
   - Option `--key-store auto|wallet|file` (ou `NOTES_KEY_STORE`) pour forcer. Une fois choisi, l'endroit ne change plus tout seul.
   - La clé est écrite, **relue**, et seulement ensuite utilisée. Clé introuvable alors que la base existe (portefeuille fermé, entrée
     supprimée, `master.key` effacé) : l'app s'arrête avec le code 5, **ne crée pas d'autre clé et ne supprime rien**.
   *Écartés* : **`kwallet-query`** (celui de KDE Frameworks 6.13 installé ici **n'écrit rien** quand l'entrée n'existe pas encore et
   rend quand même 0 : lu dans son code source, corrigé seulement après 6.13) ; **`busctl` / `qdbus` / `gdbus`** (le secret passerait
   sur la ligne de commande, lisible par les autres utilisateurs dans `/proc`) ; **l'API Secret Service** (types D-Bus bien plus
   lourds, et sur ce laptop c'est `gnome-keyring` qui la sert, pas KDE Wallet) ; **une bibliothèque D-Bus** (`dbus-java` : trois jars).
   *Risques* : le client D-Bus maison ne connaît que les types simples (chaînes, entiers, booléens), suffisants pour KDE Wallet ;
   **l'échange avec le vrai KDE Wallet n'a pas été essayé** (voir « Questions pour l'utilisateur ») : il est testé contre un faux
   portefeuille, les signatures sont celles du fichier `org.kde.KWallet.xml` de KWallet 6.13, et le client est testé contre le vrai bus
   de session (questions au bus lui-même seulement). Si le vrai portefeuille ne se comportait pas comme prévu, l'app se rabat sur le
   fichier à la création de la clé et le dit dans le journal. Hors KDE (GNOME…), c'est le fichier.
5. **Pièces jointes chiffrées elles aussi** (`attachments/{images,files,audios}/<nom>`), sinon les images d'une note masquée seraient
   lisibles sur le disque. Format maison simple (`AttachmentCipher`) : en-tête, sel, puis le contenu par morceaux de 64 Kio en
   AES-256-GCM, le numéro du morceau et « dernier morceau » dans le nonce (construction « STREAM », celle du format `age`) : morceaux ni
   déplaçables ni retirables, fichier non tronquable sans que la lecture échoue. Lecture depuis n'importe quel morceau (`skip`, pour
   lire un enregistrement au milieu), écriture reprise après une coupure. Les noms de fichiers sont ceux des notes
   (`NoteFile.localName`, `NoteAudio.name`), les mêmes que sur le téléphone ; ils viennent donc du réseau : tout nom qui sortirait du
   dossier est refusé (`AttachmentStore.isSafeName`). L'empreinte SHA-256 et la taille sont calculées pendant l'écriture et gardées
   dans la base (`Attachment`). *Conséquence pour la 12* : un fichier ne s'ouvre pas tel quel par un lecteur externe ; il faut lire le
   flux déchiffré (`open`, `readBytes`) ou l'exporter (`export`). *Écarté* : fichiers en clair comme sur Android (là-bas le stockage
   privé de l'app les protège, pas sur un PC).
6. **Appareils appairés et clé de synchro (question de l'orchestrateur) : ils restent à part, dans `sync/`.**
   - `sync/devices.json` (clés publiques et noms) **reste un fichier** : ce n'est pas secret ; c'est l'identité de cette installation,
     pas des notes (une sauvegarde de la base restaurée sur un autre PC, sous-étape 15, ne doit pas emporter les appairages) ; c'est
     symétrique d'Android (`files/sync/devices.json`, hors de la base et des sauvegardes) ; et le code de transport de la 05
     (`PairedDeviceStore`, commun aux deux apps) et ses tests ne changent pas. Ce qui dépend d'un appareil **dans** la base (bases de
     fusion, repères) se nettoie par `forgetDevice(id)` (à appeler depuis `PairedDeviceStore.addListener`) et `retainDevices(ids)` au
     démarrage.
   - `sync/identity.p12` (clé **privée** du PC) reste au même endroit mais **est maintenant fermé par un mot de passe dérivé de la clé
     des données** (`NotesStorage.identityStore()`), donc protégé par le portefeuille quand la clé y est. Un fichier écrit avant
     (mot de passe fixe de la 05) est relu puis réécrit avec le nouveau : **l'identité ne change pas, les appairages tiennent**
     (testé). `SyncService` prend le magasin d'identité en paramètre ; sans lui (tests de la 05) il fait comme avant.
7. **Une app par dossier de données** : verrou de fichier `notes.lock` pris à l'ouverture (en plus du canal de commandes de la 05,
   qui n'existe pas avec `--no-sync`). Même code de sortie 4.
8. **Schéma versionné** (`PRAGMA user_version`, `Schema.MIGRATIONS`) : chaque migration dans sa transaction, copie du fichier avant la
   première migration d'une base existante (`notes.db.v<version>.bak`, chiffrée pareil), base d'une version plus récente refusée sans
   y toucher. Le schéma de chaque version est enregistré dans `desktop/schemas/<version>.sql` et comparé par `SchemaTest` (comme les
   schémas Room d'Android).

Autres risques connus :

- La clé gardée dans un fichier ne protège que par les droits du fichier (comme `identity.p12` avant) : c'est le repli, pas le cas
  normal. Le journal dit au démarrage où est la clé.
- Si l'utilisateur perd la clé (portefeuille supprimé), les données du PC sont perdues pour l'app ; celles du téléphone reviennent par
  la synchro après un nouvel appairage (la clé de synchro du PC est perdue avec).
- Tout passe par une seule connexion, un bloc à la fois : une lecture attend la fin d'une écriture (quelques millisecondes). Une
  liste est relue en entier à chaque changement (25 ms pour 2 000 notes).
- Les notes masquées sont déchiffrées comme les autres dès que la base est ouverte ; les cacher tant que l'utilisateur ne les a pas
  déverrouillées est le travail de la 13 (la couche de données ne les rend que si on les demande, voir plus bas).

### Interface pour l'interface (09 et suivantes)

`Main.kt` ouvre un `NotesStorage` avant la fenêtre (`storage` dans `main`) : **le passer à `NotesApp`** (ce n'est pas encore fait,
la fenêtre n'affiche rien des notes). `storage.database` est un `NotesDatabase`, `storage.attachments` un `AttachmentStore`.

- **Lire** : des `Flow` qui redonnent le résultat après chaque changement, calculés hors du fil de l'interface, et seulement quand
  le résultat a changé : `database.observeNotes(NoteQuery(…))`, `observeNote(id)`, `observeLabels()`,
  `observeFoldersOfHiddenNotes()`, et `observe { … }` pour toute autre lecture (`observe { notesWithReminders() }`).
  Dans un composable : `val notes by remember(query) { database.observeNotes(query) }.collectAsState(emptyList())`.
- **`NoteQuery`** : `folders` (défaut `NOTES`), `labels` (`LabelFilter.Any`, `None` = sans étiquette, `Label("…")`), `hidden`,
  `keyword` (recherche sans tenir compte de la casse, dans le titre, le texte, les éléments, et les étiquettes quand la liste n'est
  pas restreinte à une étiquette), `sort` (`NoteSort(by, direction)` : titre, création, modification, couleur ; épinglées d'abord).
  Mêmes règles que les listes d'Android. Vue d'une étiquette : `NoteQuery.ofLabel("…")` (notes puis archives).
- **Écrire** (fonctions `suspend`, depuis n'importe quelle coroutine) : `createNote(note)`, `saveNote(id, note)` (rend `false` si rien
  n'a changé), `updateNotes(ids) { it.copy(folder = NoteFolder.ARCHIVED) }` (déplacer, épingler, colorer, étiqueter, masquer : tout
  ce qui change plusieurs notes d'un coup, en une transaction), `deleteNotes(ids)` (suppression **définitive** ; rend les notes, à
  redonner à `restoreNotes` pour « Annuler »), `addLabel`, `renameLabel`, `deleteLabel` (les notes suivent). Pour le reste :
  `database.write { … }` donne un `NotesWriter` (`reorderLabels`, plusieurs écritures en une transaction…) et `database.read { … }`
  un `NotesReader`.
- **Une note** est un `StoredNote(id, note, revision, origin)` ; `note` est le `Note` de `:shared` (immuable : `copy`). Mettre à la
  corbeille, c'est changer `folder` ; `modifiedTimestamp` est à la charge de l'appelant (Android le garde lors d'un déplacement).
- **Notes masquées** : jamais dans une liste, une recherche ou les rappels sans `hidden = true`. La 13 ne passe `hidden = true`
  qu'une fois l'utilisateur déverrouillé. (`note(id)`, `allNotes()` et les fonctions de la synchro les rendent : ne pas s'en servir
  pour afficher.)
- **Pièces jointes** (fonctions bloquantes : `withContext(Dispatchers.IO)`) : `attachments.add(kind, AttachmentStore.newAttachmentName("jpg"), fichier)`
  puis ajouter le `NoteFile` à la note ; `readBytes` (image à afficher), `open` (flux, `skip` pour l'audio), `export(kind, nom, cible)`
  (« Enregistrer sous », ouvrir avec une autre app : un fichier temporaire en clair, à supprimer ensuite), `delete`. Les fichiers
  d'une note supprimée définitivement ne sont pas supprimés aussitôt (« Annuler ») : `deleteUnused()` les retire au démarrage suivant,
  après un jour.
- **Fil de l'interface** : `readBlocking` / `writeBlocking` lèvent une `IllegalStateException` s'ils sont appelés sur le fil AWT.
  Les fonctions `suspend` et les `Flow` peuvent l'être de partout.
- **Jeu d'essai** : `SampleData.fill(storage)` dans un test ; `--sample-data` au lancement (base vide seulement, jamais le dossier de
  l'utilisateur) : `./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --sample-data"`. 20 notes (12 dans Notes dont 2
  épinglées, 2 archivées, 2 à la corbeille, 4 masquées dont une archivée et une à la corbeille), 6 étiquettes (dont une sans note et
  une avec « / »), 4 images, 2 fichiers, 1 enregistrement, des rappels, une note longue, une sans titre, une liste vide, des écritures
  non latines. Identités (`SampleData.noteId(n)`), dates (comptées depuis `SampleData.NOW`) et fichiers toujours les mêmes : une
  image de référence faite avec ne bouge pas.
- **Dans un test** : `NotesStorage.open(dossierTemporaire, KeyStorePreference.FILE)` (voir `TestDataDir` dans les tests de `data/`),
  ou `NotesDatabase.open(fichier, clé de 32 octets)` pour la base seule.
- **Réglages (14)** : rien n'est prévu dans la base pour eux ; une table de plus = une migration (`Schema.MIGRATIONS`, puis
  `./gradlew :desktop:test --tests '*SchemaTest*' -Pnotes.schema.record` pour enregistrer `desktop/schemas/2.sql`).
- **Sauvegardes (15)** : `database.checkpoint()` avant de copier `notes.db` ; le fichier copié est chiffré avec la clé de ce PC.
  Pour une sauvegarde lisible par Android, lire les notes (`allNotes()`, `labels()`) et les fichiers (`attachments.open`).

### Interface pour la synchro (07)

Les fonctions ont le sens de celles de `SyncDao` (03) ; elles sont bloquantes et se prennent dans `database.readBlocking { }` /
`database.writeBlocking(origin) { }` (un bloc = un état cohérent ; un bloc d'écriture = une transaction, annulée s'il lève).

| Android (`SyncDao`, `NotesDatabase`) | PC (`NotesReader` / `NotesWriter`) |
| --- | --- |
| `getRevision()`, `observeRevision()`, `getDatabaseId()` | `revision()`, `database.observeRevision()`, `databaseId()` |
| `applyRemoteChanges(origin) { … }` | `database.writeBlocking(origin) { … }` |
| `getNoteChangesSince(since, exceptOrigin, limit)` → `NoteSync` puis la note | `noteChangesSince(…)` → `StoredNote` (note comprise) |
| `getDeletedNotesSince`, `getDeletedNote` | `deletedNotesSince`, `deletedNote` |
| `getNoteBySyncId(id)?.toNote()` | `note(id)?.note` |
| `upsertNoteBySyncId(id, note.toBaseNote(…))` | `putNote(id, note)` (rend `false` si rien ne change) |
| `deleteNoteBySyncId(id)` | `deleteNote(id)` (rend la note : supprimer ensuite ses fichiers avec `attachments.delete`) |
| `getAllLabelSync()` + `Label` → `SyncLabel` | `labels().map { it.toSyncLabel() }` |
| `getDeletedLabelsSince(0)` | `deletedLabelsSince(0)` |
| étiquettes après `mergeLabels` | `renameLabelsInNotes(localRenames)`, `replaceLabels(merge.labels)`, `renameLabelsInBases(device, baseRenames)`, `setLabelsBase(device, merge.labels)` |
| `setLabelIdentity(value, id)` | `setLabelIdentity(value, id)` (inutile après `replaceLabels`) |
| `purgeDeletedNotes(upTo)`… | `purgeDeletedNotes`, `purgeDeletedNotesOlderThan`, `purgeDeletedLabels`, `purgeDeletedLabelsOlderThan` |
| `AttachmentHashes.of / find` | `attachments.info(kind, nom)` (`toRef()` → `SyncAttachmentRef`), `attachments.find(sha256)` |
| tables à ajouter par la 07 (migration 15) | `noteBase(device, id)` / `setNoteBase(device, id, note ou null)`, `labelsBase(device)` / `setLabelsBase`, `device(id)` / `putDevice(DeviceSync)` |

- **Par appareil appairé** (`DeviceSync`) : `databaseId` (la base de l'appareil dont on tient le repère), `receivedRevision` (jusqu'où
  on a appliqué ses changements : le `received` de `SyncHello`), `acknowledgedRevision` (jusqu'où il a accusé les nôtres : sert à
  purger les traces), `lastSyncTimestamp` (à montrer dans l'écran « Appareils »). S'il manque un champ, c'est une colonne de plus à
  `Device` (migration 2).
- **Base refaite ou révisions revenues en arrière** chez l'autre appareil : `resetDevice(id)` oublie ses bases et ses repères (tout
  est recomparé, rien n'est perdu). **Appareil oublié** : `forgetDevice(id)`, depuis `PairedDeviceStore.addListener` ; au démarrage,
  `retainDevices(appareils appairés)` (les appareils appairés sont dans `SyncService`, voir le choix 6).
- **Résultat d'une fusion à renvoyer** (`sendBack`) : l'écrire dans un bloc **sans origine** (`writeBlocking { putNote(…) }`), comme
  sur Android « hors de `applyRemoteChanges` ». Un bloc ouvert dans un bloc d'une autre origine est refusé.
- **Copies de conflit** (`NoteMerge.copies`) : `attachments.copy(kind, from, to)` pour chaque `FileCopy`, puis `putNote(copy.id, copy.note)`
  sans origine.
- **Fichiers reçus** : `attachments.receive(sha256)` rend un `Incoming` ; `offset` est ce qui est déjà gardé d'une réception
  interrompue (à mettre dans `SyncAttachmentRequest.offset`), `write(octets)` pour chaque trame, `finish(kind, nom)` vérifie
  l'empreinte et met le fichier en place (lève si l'empreinte n'est pas celle annoncée). `close()` sans `finish` garde le début pour
  la prochaine fois. **Fichiers envoyés** : `attachments.open(kind, nom)` (`skip(offset)` pour reprendre).
- **Envoi en direct** : `database.observeRevision()` émet à chaque changement, d'où qu'il vienne.
- **Essais sans interface** : `--control "data status"` (compteurs, révision, identité de la base) et `--control "data dump"` (toutes
  les notes, étiquettes, traces, empreintes, repères, en JSON) sur l'app lancée ; la base chiffrée ne se lit pas avec `sqlite3`.
- `isSyncId()` et `newSyncId()` existent des deux côtés (Android : `data/sync/SyncDao.kt` ; PC : `data/Models.kt`), avec la même
  règle ; à mettre dans `:shared` si le moteur commun en a besoin.
- Vu en passant, pour la 07 ou la 10 : sur Android, un **lien d'une note vers une autre** (`note://…` dans `NoteSpan.linkData`)
  porte l'`id` local de la note (`Long`), qui n'a pas de sens sur un autre appareil ; la 04 n'en parle pas.

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` → **BUILD SUCCESSFUL (12 min 56 s)** : Android **737 tests, 0 échec** (comme
  avant : l'app Android ne change pas), `:shared` **161 tests sur la JVM et 161 sur Android** (160 avant), `:desktop` **155 tests,
  0 échec** (41 avant), `ktfmtCheck` vert sur les trois modules, images de référence Android et desktop vérifiées sans en toucher
  une. Les tests de transport de la 05 (`TransportTest`, `SyncServiceTest`, `SyncHeadlessTest`, `DevicesViewModelTest`) sont verts
  dans la suite complète. (`:desktop` relancé seul après un dernier correctif de journal : 155 verts.)
- **Condition « le fichier de base n'est pas lisible sans la clé »** : `DatabaseEncryptionTest`, et `DataHeadlessTest` sur l'app
  réellement lancée.

Tests ajoutés (`desktop/src/test/kotlin/com/klaver/notes/desktop/data/`, 89 tests ; plus 1 dans `LaunchOptionsTest` et 1 dans
`DeviceIdentityTest` de `:shared`) :

| Classe | Ce qui est vérifié |
| --- | --- |
| `DatabaseEncryptionTest` (5) | **Le fichier n'est pas lisible sans la clé** : aucun titre, texte, élément ou étiquette en clair dans le fichier ni dans son journal (base ouverte et fermée), pas même l'en-tête de SQLite ni un nom de table ; SQLite sans clé : « not a database » ; une autre clé est refusée **et le fichier reste identique octet pour octet** ; un fichier qui n'est pas une base est refusé et gardé |
| `NotesDatabaseTest` (29) | Suivi des changements comme la 03 : identité et révision à la création, révision à chaque changement (déplacement, épinglage, couleur, masquage, étiquettes, texte, liste), note réécrite à l'identique non comptée, suppression définitive (trace, « Annuler »), corbeille = déplacement, changements depuis un point, **pas d'écho**, note reçue après sa suppression, transaction annulée en entier, blocs imbriqués, huit fils en même temps ; listes (dossiers, masquées, étiquette exacte, sans étiquette, recherche « école » / « ÉCOLE », tris) ; étiquettes (ordre, renommage qui garde l'identité, suppression, `replaceLabels` avec deux textes échangés, identité commune) ; purge des traces ; bases et repères par appareil ; réouverture ; note illisible laissée de côté, gardée, et jamais citée dans le journal |
| `NotesObservationTest` (4) | Les `Flow` suivent les changements et ne redonnent rien quand le résultat est le même ; « Annuler » ; fin des flux à la fermeture ; fonctions bloquantes refusées sur le fil de l'interface |
| `SchemaTest` (5) | Schéma égal à `desktop/schemas/1.sql` ; migration qui garde les données et une copie du fichier ; base plus récente refusée ; migration ratée annulée |
| `AttachmentStoreTest` (12) | Contenus de toutes tailles (0 octet, 64 Kio ± 1…), empreintes connues, rien en clair sur le disque, lecture depuis n'importe où, **fichier abîmé, coupé, aux morceaux échangés ou d'une autre clé refusé**, noms qui sortiraient du dossier refusés, réception en plusieurs fois, empreinte annoncée fausse, nettoyage des fichiers inutilisés |
| `KeyVaultTest` (11), `MasterKeyTest` (3) | Dossier d'essai → fichier `rw-------` ; dossier de l'utilisateur → portefeuille ; portefeuille absent ou qui ne garde pas la clé → fichier ; portefeuille fermé ≠ clé perdue ; clé perdue avec des données → erreur, rien n'est créé ni remplacé ; HKDF vérifié sur les valeurs de la RFC 5869 |
| `SessionBusTest` (9) | Message D-Bus comparé octet par octet à sa description ; faux portefeuille (écrire, relire, oublier, portefeuille fermé, désactivé, long à s'ouvrir, démon de Plasma 5) ; **et le vrai bus de session**, pour des questions au bus lui-même (jamais le portefeuille) |
| `NotesStorageTest` (5) | Premier lancement puis relance, une app par dossier, données intactes sans la clé, **identité de synchro conservée** quand son fichier passe sous la clé des données |
| `SampleDataTest` (3) | Le jeu d'essai est complet, ses fichiers sont valides (images relues, WAV, PDF), et toujours le même |
| `DataHeadlessTest` (3) | **L'app elle-même, sans fenêtre, dans un autre processus** : base créée et remplie, `data status` et `data dump`, seconde app refusée (code 4), rien des notes en clair dans le dossier (journal compris), relance, **clé effacée → code 5 et base intacte**, clé dans un (faux) portefeuille, portefeuille qui ne s'ouvre pas → code 5 |

Essais à la main : app sans fenêtre lancée par `desktop/build/launcher/notes-desktop --headless --data-dir <essai> --sample-data`
(démarrage en 0,6 s, « Base ouverte : 20 notes, révision 34 ; clé créée, gardée dans : fichier master.key »), `data status` et
`data dump` corrects, `sqlite3 notes.db .tables` → « file is not a database », arrêt propre sur SIGTERM (journal WAL vidé) ;
`./gradlew :desktop:captureWindow` : la fenêtre s'ouvre, la capture est faite, l'app s'arrête (code 0). Aucun téléphone utilisé
(cette sous-étape ne touche pas à l'app Android ; `:shared` ne change que pour le fichier de la clé du PC). Rien n'a été installé
sur le laptop. Dossiers d'essai supprimés.

### Problèmes rencontrés

- **`kwallet-query` inutilisable** pour créer une entrée (voir le choix 4) : découvert en lisant son code avant de s'en servir.
- Une note illisible dans la base était signalée dans le journal avec l'erreur de lecture du JSON, qui cite un bout du contenu :
  corrigé avant le commit (seule l'identité de la note est écrite), avec un test.
- Le module `:desktop` n'a pas le plugin de compilation `kotlinx.serialization` : `key.json` est écrit et lu avec `JsonObject` à la
  main, les modèles sérialisables restent dans `:shared`.
- Les appels à KDE Wallet de l'utilisateur relèvent de sa règle « gestionnaire de mots de passe : jamais sans accord » : seul
  l'état du démon (`isEnabled`, `isOpen`, nom du portefeuille par défaut, sans rien ouvrir ni lire) a été demandé, une fois, par
  `busctl`, avant que la règle ne soit relue ; aucune entrée n'a été lue, listée ni écrite.

### Statut

`done`, commit « feat: base de données chiffrée de l'app desktop (clé dans le portefeuille, pièces jointes, accès aux données) »
(celui qui contient ce fichier), non poussé.

## Questions pour l'utilisateur

Aucune question bloquante. Une vérification à faire par l'utilisateur, ou à autoriser :

1. **Le vrai KDE Wallet n'a pas été essayé** (portefeuille de mots de passe de l'utilisateur : pas sans son accord). Tout le reste du
   chemin est testé (faux portefeuille, vrai bus de session). Deux façons de lever le doute :
   - soit l'utilisateur autorise un agent à faire l'essai ci-dessous (il écrit une entrée de test dans le dossier `Notes` du
     portefeuille, la relit, puis la supprime ; rien d'autre n'est lu) ;
   - soit il le fait lui-même :
     1. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:launcher && desktop/build/launcher/notes-desktop --headless --no-sync --data-dir /tmp/notes-essai-wallet --key-store wallet`
        → KDE Wallet peut demander son mot de passe ou si « Notes » a le droit de l'utiliser ; puis le terminal affiche
        « Base ouverte : 0 notes, révision 0 ; clé créée, gardée dans : portefeuille du bureau (KDE Wallet) ». Arrêter par Ctrl+C.
     2. Relancer la même commande → même ligne **sans** « créée », sans question du portefeuille. Arrêter par Ctrl+C.
     3. Ouvrir « KWalletManager » (Gestionnaire de portefeuilles), portefeuille « kdewallet » → un dossier « Notes » contient une
        entrée « master-key-… ».
     4. Supprimer cette entrée dans KWalletManager, puis `rm -r /tmp/notes-essai-wallet`.
     5. Dire ce qui s'est passé à chaque point (ou « tout est bon »). Si le point 1 affiche « Démarrage impossible, données
        inaccessibles », copier la ligne d'erreur : c'est ce qu'il faut pour corriger.
   Sans cet essai, le risque est limité : au premier vrai lancement, si le portefeuille ne répond pas comme prévu, l'app garde la
   clé dans un fichier (`master.key`, `rw-------`) et l'écrit dans son journal.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail et options écartées dans « Notes du sous-agent ») :

1. **Base SQLite chiffrée en entier (format SQLCipher 4) par la bibliothèque `io.github.willena:sqlite-jdbc`** : une dépendance
   tierce de plus (16 Mo), seule façon trouvée d'avoir le chiffrement du fichier sur le bureau sans écrire un pilote. Où le changer :
   `data/Sql.kt` (tout le reste ne voit que du SQL).
2. **La clé est dans KDE Wallet pour le vrai dossier de données, dans un fichier `master.key` sinon** (pas de portefeuille, ou
   dossier d'essai). Hors KDE, c'est donc un fichier protégé par ses seuls droits. Où le changer : `data/KeyVault.kt`
   (`--key-store wallet` force le portefeuille).
3. **Si la clé est introuvable, l'app refuse de démarrer (code 5) et ne touche à rien**, plutôt que de repartir d'une base vide.
4. **Les pièces jointes sont chiffrées sur le disque** (format propre à l'app) : pour les ouvrir avec une autre application, il faudra
   les exporter en clair (sous-étape 12).
5. **Pas de `BaseNote` ni de Room sur le PC** : la note du PC est le modèle commun `Note`, en JSON, et son identité de synchro est sa
   clé. Le suivi des changements est fait par le code (`NotesWriter`), pas par des triggers.
6. **Les appareils appairés restent dans `sync/devices.json`, hors de la base** ; la clé privée du PC (`sync/identity.p12`) est
   désormais fermée par la clé des données (donc par le portefeuille).
7. **Dialogue avec KDE Wallet par un client D-Bus écrit pour l'app** (`data/SessionBus.kt`), plutôt qu'une bibliothèque ou
   `kwallet-query` (qui ne sait pas créer une entrée dans la version installée).

Mineurs :

8. Nom de l'entrée du portefeuille : dossier `Notes`, entrée `master-key-<16 caractères>` (une par dossier de données), nom d'app
   `Notes` montré par le portefeuille. Où le changer : `KWalletSecretStore`, `KeyVault.ENTRY_PREFIX`.
9. Attente de l'ouverture du portefeuille : 2 minutes (`KWalletSecretStore.OPEN_TIMEOUT_MILLIS`), puis arrêt avec le code 5.
10. Fichiers du dossier de données : `notes.db`, `key.json`, `master.key`, `notes.lock`, `attachments/{images,files,audios,partial}`.
11. Durabilité : `synchronous = FULL` (chaque écriture est sur le disque avant de rendre la main, 1 ms sur ce laptop).
12. Copie de la base avant une migration : `notes.db.v<version>.bak`, jamais supprimée par l'app.
13. Fichiers de pièces jointes qu'aucune note ne désigne : supprimés au démarrage après un jour
    (`AttachmentStore.UNUSED_AFTER_MILLIS`), pour laisser « Annuler » et les notes en cours d'édition tranquilles.
14. Options de lancement `--key-store`, `--sample-data` ; commandes `--control "data status"` et `"data dump"` (cette dernière sort le
    contenu des notes : pour les essais ; le canal de commandes n'est ouvert qu'à l'utilisateur de la session).
15. Les fonctions bloquantes de la base lèvent une erreur si elles sont appelées sur le fil de l'interface, au lieu de la figer.
16. Jeu d'essai en français, avec des contenus inventés (`SampleData.kt`).
17. `AGENTS.md` et `CLAUDE.md` : quelques lignes ajoutées (la documentation complète reste à la 19).
