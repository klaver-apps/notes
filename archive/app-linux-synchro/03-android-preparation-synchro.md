# 03 Préparation de la synchro (Android)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Les données de Notes Android permettent une synchro fiable entre appareils : chaque note a une identité valable sur tous les appareils,
tout changement est repérable (y compris ceux qui ne touchent pas `modifiedTimestamp`), les suppressions définitives laissent une trace,
une étiquette garde son identité quand on la renomme, et chaque pièce jointe a une empreinte de contenu. Une migration Room non
destructive y amène les bases existantes, chiffrées ou non. Rien ne change pour l'utilisateur.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (surtout « Database & Storage Patterns » et les identifiants hérités de NotallyX)
2. La spec : « Objectif », « Décisions prises », « Synchro attendue », « Environnement de test », « Règles communes »
3. Ce fichier
4. Le code cité ci-dessous (chemins sous `android/src/main/java/com/klaver/notes/`)

## Contexte utile

Constats du 2026-11-11 (à vérifier) :

- `data/model/BaseNote.kt` : `id` `Long` auto-incrémenté, propre à chaque appareil ; `modifiedTimestamp` ; `hidden` (notes masquées).
- `modifiedTimestamp` est volontairement conservé quand une note est seulement déplacée (archive, corbeille) :
  `presentation/viewmodel/edit/NoteModel.kt` (`modifiedTimestampWithoutMove`, vers la ligne 460),
  `presentation/activity/main/fragment/NotesFragment.kt` (`moveBaseNoteBack`).
- Suppressions définitives : `data/dao/BaseNoteDao.kt` (`delete`, `deleteFrom`), `utils/AutoRemoveDeletedNotesWorker.kt`.
- `data/model/Label.kt` : clé primaire = texte de l'étiquette ; renommage par `data/dao/CommonDao.kt` (`updateLabel`) qui réécrit les
  notes.
- `data/model/ListItem.kt` : `id` `Int` propre à la note ; sous-tâches dans `children`.
- `data/model/FileAttachment.kt`, `Audio.kt` : fichiers dans le stockage de l'app (`localName`).
- `data/model/Converters.kt` : JSON des types complexes. `data/NotesDatabase.kt` : version 13, schémas dans `android/schemas/`, SQLCipher
  optionnel, remplacement de base dans `presentation/activity/DatabaseTransitionActivity.kt`.
- Sauvegardes : `utils/backup/ExportExtensions.kt`, `ImportExtensions.kt` (noms de fichiers hérités `NotallyX_Backup_*`, à garder).
- Les vraies notes de l'utilisateur (Pixel 9a, plus tard) passeront par cette migration : elle doit être sûre sur des données réelles et
  anciennes.

Interfaces avec les autres sous-étapes :

- **04** définit les modèles communs et le format d'échange à partir de ces champs.
- **07** a besoin, côté Android, de : lister ce qui a changé depuis un point donné, appliquer un changement reçu sans qu'il soit compté
  comme un changement local (pas d'écho), lire et purger les traces de suppression.

## Tâches

1. Ajouter ce qu'il faut au modèle et à la base pour les besoins de l'objectif, avec la migration 13 → 14 et le schéma exporté.
2. Faire en sorte que **tous** les chemins de modification (éditeur, actions groupées, étiquettes, couleur, épinglage, masquage,
   déplacements, corbeille vidée, nettoyage automatique, import, restauration de sauvegarde) mettent à jour ces informations.
3. Garder la compatibilité des sauvegardes : les nouvelles contiennent ces informations, les anciennes s'importent toujours.
4. Exposer pour la 07 une interface claire (documentée dans « Notes du sous-agent »).
5. Tests : migration sur des données réalistes (y compris une base chiffrée si c'est testable), chemins de modification, sauvegarde et
   import.
6. Installer sur le Pixel 7, créer des notes et listes, vérifier que tout marche comme avant.

## Choix techniques

À la charge du sous-agent : forme de l'identité globale, stratégie de suivi des changements (compteur, horloge logique, autre), rétention
des traces de suppression, identité des étiquettes, algorithme et moment du calcul des empreintes (hors du fil principal), migration et
remplissage des données existantes, format des sauvegardes. Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et
pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Modèles communs et format d'échange (04), réseau (05), moteur de synchro (07). Aucun changement visible dans l'interface.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` verts, nouveaux tests compris.
- Schéma `android/schemas/…/14.json` exporté ; test de migration 13 → 14 vert.
- Sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) : l'app s'installe, les notes créées avant et après une mise à
  jour sont intactes.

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

La base passe en **version 14**. Les notes (`BaseNote`) et les étiquettes (`Label`) **ne changent pas** (ni table, ni modèle Kotlin, ni
JSON) : tout ce qui sert à la synchro vit dans six tables à côté, tenues à jour par des **triggers SQLite**. Rien ne change pour
l'utilisateur.

| Table (entité Room, `data/sync/SyncEntities.kt`) | Contenu |
| --- | --- |
| `NoteSync(noteId, syncId, revision, origin)` | Une ligne par note : son identité globale, la révision de son dernier changement, d'où il vient |
| `DeletedNote(syncId, noteId, revision, deletedTimestamp, origin)` | Trace d'une note supprimée définitivement (jamais d'une note mise à la corbeille : c'est un déplacement) |
| `LabelSync(value, syncId, revision, origin)` | Une ligne par étiquette : son identité, gardée quand l'étiquette est renommée |
| `DeletedLabel(syncId, value, revision, deletedTimestamp, origin)` | Trace d'une étiquette supprimée |
| `SyncState(id = 0, revision, remoteOrigin, databaseId)` | Une seule ligne : le compteur de changements, l'appareil dont on applique les changements, l'identité de la base |
| `AttachmentHash(subfolder, name, sha256, size, lastModified)` | Empreinte SHA-256 du fichier d'une pièce jointe |

Choix retenus, options écartées, risques :

1. **Identité globale** (`syncId`) : 32 caractères hexadécimaux aléatoires (128 bits, `lower(hex(randomblob(16)))`), donnés par le trigger
   d'insertion. `SyncDao` accepte toute identité de 16 à 64 caractères `[0-9a-zA-Z-]` (`String.isSyncId()`), donc aussi un UUID avec
   tirets venu du PC. *Écarté* : une colonne `syncId` dans `BaseNote` (tous les `BaseNote(...)` du code et des tests à changer, `equals`,
   JSON des exports, et surtout les écritures « ligne entière » de Room qui réécriraient une valeur périmée) ; dériver l'identité du
   contenu ou de la date (collisions, notes dupliquées).
2. **Suivi des changements** : un **compteur logique** par base (`SyncState.revision`), jamais l'horloge. Chaque insertion, modification
   ou suppression d'une note ou d'une étiquette l'incrémente et estampille la ligne (`revision`). Le trigger de modification compare
   **toutes les colonnes** (liste lue dans `PRAGMA table_info` à l'ouverture) : un changement qui ne touche pas `modifiedTimestamp`
   (archivage, épinglage, couleur, masquage, étiquettes, repli des tâches, case cochée depuis un widget…) est vu ; une note réécrite à
   l'identique ne l'est pas (pas de faux changement). *Écarté* : marquer les changements dans le code Kotlin (une quarantaine de chemins
   d'écriture, et tout futur `@Query` l'oublierait) ; s'appuyer sur `modifiedTimestamp` (volontairement conservé lors des déplacements,
   et dépendant de l'horloge) ; un simple drapeau « modifié » (ne marche qu'avec un seul autre appareil).
3. **Pourquoi des triggers** : ils voient tous les chemins sans exception (éditeur, actions groupées, étiquettes, widgets,
   `ReminderReceiver`, corbeille vidée, `AutoRemoveDeletedNotesWorker`, `CleanupMissingAttachmentsWorker`, imports, restauration,
   `DataSchemaMigrations`, et les requêtes futures), SQLCipher compris, et vivent dans le fichier de la base (donc dans les sauvegardes
   et après chiffrement ou déchiffrement). Aucune instruction d'un trigger ne peut violer une contrainte : une note est toujours
   enregistrée, suivie ou non. `SyncTracking.install` (rappel `onOpen` de Room) les (ré)installe à chaque ouverture **seulement s'ils
   diffèrent** du texte attendu (aucune écriture sinon) et recrée la ligne d'état si elle manque ; si un trigger manquait, il répare
   aussi (identité pour une note qui n'en a pas, trace pour une note disparue). Une colonne ajoutée plus tard à `BaseNote` est donc
   suivie sans rien changer. À l'ouverture, il ne lit que le schéma et la ligne d'état, **jamais les notes** : une base dont une page
   de notes est corrompue se comporte comme avant (signalée à la lecture des notes, `BackupOpenHelperFactory`). Il n'y lève jamais
   d'exception SQLite : le helper d'androidx (`FrameworkSQLiteOpenHelper`) **supprime la base** quand `onOpen` échoue deux fois de
   suite avec une `SQLiteException` (vérifié dans le bytecode de sqlite-framework 2.7.1). À retenir pour tout futur rappel `onOpen`.
4. **Pas d'écho** : `NotesDatabase.applyRemoteChanges(origin) { … }` (une transaction) fait estampiller par les triggers tout ce qui y est
   écrit avec `origin` (l'identifiant de l'appareil d'où viennent les changements). Ces changements prennent quand même une révision (un
   troisième appareil les reçoit), mais `getNoteChangesSince(since, exceptOrigin = origin)` les laisse de côté. *Écarté* : ne pas
   compter du tout les changements reçus (un deuxième PC ne les recevrait jamais par le téléphone).
5. **Suppressions** : trace par trigger `AFTER DELETE`, avec `syncId`, révision, date (horloge, pour information) et origine.
   **Rétention : gardées jusqu'à ce que la 07 les purge** (`purgeDeletedNotes(upTo)` quand tous les appareils appairés ont dépassé la
   révision, ou `purgeDeletedNotesOlderThan(date)` pour ne pas attendre un appareil disparu). La 03 ne purge rien toute seule : sans
   savoir quels appareils existent, une purge au temps ferait revenir des notes supprimées. Coût : une ligne d'une centaine d'octets par
   note supprimée définitivement (l'éditeur en crée une chaque fois qu'on ouvre une nouvelle note et qu'on la referme vide).
   « Annuler » d'une suppression définitive réinsère la note avec son id : le trigger lui **rend son identité** et retire la trace.
6. **Étiquettes** : identité dans `LabelSync`, suivie au renommage par le trigger `AFTER UPDATE` (le renommage reste
   `CommonDao.updateLabel`, qui réécrit aussi les notes : elles prennent une révision). Une étiquette supprimée puis recréée sous le même
   nom est une **autre** étiquette (il n'y a pas d'« Annuler » pour une étiquette). Les notes continuent de désigner leurs étiquettes
   **par leur texte** (`BaseNote.labels`), inchangé.
7. **Empreintes** : SHA-256 du contenu du fichier (hexadécimal, minuscules), dans `AttachmentHash`, par dossier (`Images`, `Files`,
   `Audios`) et nom de fichier. Calculées hors du fil principal (`Dispatchers.IO`) : au démarrage de l'app pour toutes celles qui manquent
   (`AttachmentHashes.refresh`, dans `NotesApplication`), et **à la demande** (`AttachmentHashes.of`), ce qui garantit qu'elles existent
   quand la 07 en a besoin. Gardées tant que le fichier a la même taille et la même date (un fichier de pièce jointe est écrit une fois,
   sous un nom unique). Elles ne font pas partie de la note : les calculer ne compte pas comme un changement. *Écarté* : l'empreinte dans
   le JSON de la pièce jointe (change le modèle, les sauvegardes et chaque note au moment du calcul) ; calcul à chaque ajout dans
   l'éditeur (double lecture sur le chemin de l'utilisateur, alors que le calcul à la demande suffit).
8. **Migration 13 → 14** (`NotesDatabase.Migration14`) : `CREATE TABLE IF NOT EXISTS` des six tables et de leurs index, puis
   `SyncTracking.install` (état, triggers, une identité et la révision 1 pour chaque note et chaque étiquette). Elle ne lit que `id` et
   `value`, **n'écrit jamais** dans `BaseNote` ni `Label`, et peut être rejouée (version remise à 13) sans rien changer.
   **Corrigé par la [26](26-depannage-synchro-partielle.md)** : la même révision pour toutes les notes faisait que la synchro n'en
   envoyait que 50 ; chaque note migrée a maintenant sa révision (2 à N + 1).
9. **Enregistrement d'une note** : `BaseNoteDao.insert(baseNote)` n'est plus un `INSERT OR REPLACE` (qui supprime puis réinsère la ligne,
   donc sans « avant » à comparer) mais une mise à jour si l'id existe, sinon une insertion (`@Transaction`). Même résultat pour l'app
   (pas de clé étrangère ni d'autre index unique), et une note enregistrée sans changement ne prend pas de révision. Un vrai
   `INSERT OR REPLACE` reste géré par les triggers (identité gardée, pas de trace).
10. **Sauvegardes** : une sauvegarde est une copie de la base, elle contient donc ces tables sans rien changer à l'export
    (`ExportExtensions.kt` intact). À la restauration (`readBaseNotes`, `CommonDao.importBackup`), une note ou une étiquette **garde
    l'identité de la sauvegarde** si l'appareil ne la connaît pas (ni note présente, ni trace de suppression) : restaurée sur un téléphone
    réinitialisé, elle reste la même note pour le PC (pas de doublons à la synchro suivante). Sinon elle reçoit une nouvelle identité
    (note restaurée à côté d'elle-même modifiée, ou après sa suppression définitive). Les sauvegardes d'avant (sans ces tables) et
    celles dont les identités sont illisibles ou invalides se restaurent comme avant, avec de nouvelles identités. Les empreintes ne
    sont pas lues de la sauvegarde (recalculées). Les autres imports (Keep, Evernote, Quillpad, JSON, texte) donnent de nouvelles
    identités.

Risques connus :

- La logique du suivi est dans la base (triggers), pas dans le Kotlin : invisible en lisant un DAO. Signalé dans `AGENTS.md` et dans
  la documentation de `BaseNoteDao.insert` et de `SyncTracking`.
- Le compteur repart en arrière si une copie plus ancienne du fichier de la base est remise en place (hors de l'app) : à détecter par
  la 07 (`getDatabaseId`, repère plus grand que `getRevision`). La restauration d'une sauvegarde par l'app, elle, fusionne les notes
  dans la base courante : le compteur continue.
- Les traces de suppression s'accumulent tant que la 07 ne purge pas (voir point 5).
- `DatabaseConfiguration.copy` est une API réservée de Room (voir « Choix à vérifier », point 8).

### Interface pour la 07 (et la 04)

Tout est dans `android/src/main/java/com/klaver/notes/data/sync/` ; `NotesDatabase.getSyncDao()`.

- **Savoir qu'il y a du nouveau** : `SyncDao.observeRevision(): Flow<Long>` émet à chaque changement d'une note ou d'une étiquette,
  quel que soit le code qui l'a fait (pour l'envoi « en direct » quand Notes est ouverte, et pour planifier l'envoi à la sortie).
- **Point de reprise** : `SyncDao.getRevision()` (compteur actuel). Pour chaque appareil appairé, la 07 garde la révision jusqu'à laquelle
  il a tout reçu (lue **dans la même transaction** que la liste des changements). Conseil : garder ces repères **dans la base** (table
  ajoutée par la 07), ils suivent alors la base si une copie est remise en place.
- **Ce qui a changé depuis un point** : `getNoteChangesSince(since, exceptOrigin, limit)` → `List<NoteSync>` (ordre des révisions ; la
  note se lit avec `BaseNoteDao.get(noteId)` ou `SyncDao.getNoteBySyncId`), `getLabelChangesSince`, `getDeletedNotesSince`,
  `getDeletedLabelsSince`. `since = 0` : tout (premier appairage). `exceptOrigin = <appareil>` : sans ce qui vient de lui.
- **Appliquer un changement reçu sans écho** : `database.applyRemoteChanges(origin) { … }`, et dedans n'importe quel DAO, ou les aides
  `SyncDao.upsertNoteBySyncId(syncId, note)` (écrit sur la note de cette identité, ou l'ajoute et lui donne cette identité ; l'`id` du
  `BaseNote` reçu est ignoré), `deleteNoteBySyncId(syncId)` (rend la note supprimée : pièces jointes, rappels et widgets restent à
  traiter par l'appelant, comme le fait `NotesFragmentViewModel.deleteBaseNotes`), `setLabelIdentity(value, syncId)` (deux appareils qui
  ont chacun créé « Travail » se mettent d'accord sur une identité). Renommer une étiquette reçue : `CommonDao.updateLabel` dans le bloc.
  Si le résultat d'une fusion diffère de ce que l'autre appareil a envoyé, l'écrire **hors** du bloc (ou dans un bloc d'une autre
  origine) pour qu'il lui soit renvoyé.
- **Traces de suppression** : lecture ci-dessus, `getDeletedNote(syncId)`, purge `purgeDeletedNotes(upTo)`, `purgeDeletedLabels(upTo)`,
  `purgeDeletedNotesOlderThan(timestamp)`, `purgeDeletedLabelsOlderThan(timestamp)`.
- **Identités** : `getNoteSync(noteId)`, `getNoteSyncBySyncId(syncId)`, `getAllNoteSync()`, `getLabelSync(value)`,
  `getLabelSyncBySyncId(syncId)`, `getAllLabelSync()`.
- **Vérification** : `database.repairSyncTracking()` redonne une identité à toute note ou étiquette qui n'en aurait pas (rien à faire
  tant que les triggers sont là ; à appeler si on veut une garantie avant de tout comparer avec un appareil).
- **Base refaite** : `getDatabaseId()` change si les données de l'app sont effacées ; un repère gardé ailleurs plus grand que
  `getRevision()` signifie qu'une copie plus ancienne de la base a été remise. Dans les deux cas : tout recomparer avec cet appareil.
- **Empreintes** : `AttachmentHashes.of(context, subfolder, name)` (calcule si besoin), `AttachmentHashes.refresh(context)`,
  `AttachmentHashes.find(context, sha256)` (un fichier local de ce contenu, pour ne pas le retransférer), `File.sha256()`.

À savoir pour la suite :

- `origin` et `remoteOrigin` sont un texte libre non vide choisi par la 05/07 (identifiant stable de l'appareil appairé).
- Une identité peut **revenir** après une trace de suppression (« Annuler », ou note reçue à nouveau) : la trace est alors retirée.
- Deux appareils peuvent avoir la même étiquette (même texte) avec deux identités : la fusion (04) doit les rapprocher par le texte
  (`setLabelIdentity`).
- Les éléments de liste (`ListItem`) n'ont **pas** d'identité stable enregistrée (`id` n'est pas dans le JSON, il est recalculé à
  l'ouverture) : la fusion des listes (04) doit s'appuyer sur le contenu et l'ordre, ou ajouter une identité aux éléments (hors 03).
- `isPinnedToStatus` et `viewMode` sont suivis comme le reste (toute colonne) : à la 04 de décider s'ils s'échangent.
- Les notes masquées sont suivies comme les autres ; `NoteSync` et `DeletedNote` ne contiennent aucun contenu de note.
- Ne pas écrire dans `NoteSync`, `LabelSync`, `DeletedNote`, `DeletedLabel`, `SyncState` en dehors de `SyncDao`.
- Tests qui construisent leur propre base (`Room.inMemoryDatabaseBuilder(...)`) : le suivi y est installé aussi
  (`NotesDatabase.init` ajoute le rappel d'ouverture quel que soit le constructeur).

### Fichiers

- Nouveaux : `android/src/main/java/com/klaver/notes/data/sync/{SyncEntities,SyncTracking,SyncDao,SyncExtensions,AttachmentHashes}.kt`,
  `android/schemas/com.klaver.notes.data.NotesDatabase/14.json`,
  `android/src/test/kotlin/com/klaver/notes/data/sync/{SyncTrackingTest,Migration14Test,SyncBackupTest,AttachmentHashesTest}.kt`,
  `android/src/androidTest/kotlin/com/klaver/notes/data/Migration14EncryptedTest.kt`.
- Modifiés : `data/NotesDatabase.kt` (version 14, entités, `getSyncDao`, `init`, `Migration14`), `data/dao/BaseNoteDao.kt` (`insert`),
  `data/dao/CommonDao.kt` et `utils/backup/ImportExtensions.kt` (identités à la restauration), `NotesApplication.kt` (empreintes au
  démarrage), `AGENTS.md`.

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue` : **BUILD SUCCESSFUL** (11 min 23 s),
  **704 tests, 0 échec** (668 avant + 36 nouveaux), Roborazzi vert sans toucher à une référence, `ktfmtCheck` vert sur les trois modules.
- Nouveaux tests (`android/src/test/kotlin/com/klaver/notes/data/sync/`) :
  - `SyncTrackingTest` (16) : une trentaine de chemins de modification (éditeur, déplacements avec date conservée, masquage, couleur,
    épinglage, étiquettes, widgets, pièces jointes, rappels, renommage et suppression d'étiquette, requête brute), note réécrite à
    l'identique, suppressions (une, plusieurs, corbeille vidée, corbeille masquée), « Annuler », `INSERT OR REPLACE`, étiquettes,
    changements depuis un point, purge, pas d'écho, échec d'un bloc de changements reçus, observation du compteur, réparation.
  - `Migration14Test` (7) : base 13 écrite comme l'écrivait la version précédente (liste à sous-tâches, mise en forme, pièces jointes,
    rappels, notes masquées, archive, corbeille, Unicode, note de 336 000 caractères, ids manquants) : notes et étiquettes identiques
    **octet pour octet** après migration, identités uniques, migration rejouée sans changement, base rouverte sans écriture (triggers
    non recréés), base modifiée sans ses triggers réparée, base neuve, 20 bases aléatoires.
  - `SyncBackupTest` (8) : la sauvegarde contient les identités ; restauration sur appareil vide (identités gardées), deux fois,
    à côté de la note modifiée, après suppression définitive ; sauvegarde d'avant (version 13) ; identités invalides ou illisibles.
  - `AttachmentHashesTest` (5) : valeurs SHA-256 connues, fichier manquant ou hors des pièces jointes, cache et recalcul, toutes les
    notes, recherche par empreinte.
- **Base chiffrée** (SQLCipher n'a pas de bibliothèque native sur la JVM des tests unitaires) : test instrumenté
  `android/src/androidTest/kotlin/com/klaver/notes/data/Migration14EncryptedTest.kt`, **vert sur le Pixel 7** (1 test, 5,6 s) : base 13
  chiffrée par `encryptDatabase` (le chemin de l'app), migrée et suivie par Room + SQLCipher, enregistrement par mise à jour,
  `applyRemoteChanges`, puis déchiffrée (`sqlcipher_export` garde tables, identités et triggers) et rechiffrée.
  **Attention : le dossier `androidTest` ne compile pas en l'état** (`SettingsFragmentTest.kt`, `FakeBiometricAuthenticator.kt`,
  `UiUtils.kt` : références disparues, sans rapport avec cette sous-étape, non corrigé). Le test a donc été lancé seul, avec un script
  d'initialisation Gradle temporaire qui remplace les sources `androidTest` par un dossier ne contenant que ce fichier :

  ```groovy
  // only-my-androidtest.init.gradle (hors dépôt)
  allprojects { afterEvaluate { project -> if (project.path == ':android') {
      def dir = new File('/chemin/vers/un/dossier/avec/seulement/le/test')
      project.android.sourceSets.androidTest.kotlin.setSrcDirs([dir])
      project.android.sourceSets.androidTest.java.setSrcDirs([dir])
  } } }
  ```

  ```bash
  ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew -I only-my-androidtest.init.gradle :android:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.data.Migration14EncryptedTest
  ```

  (`connectedDebugAndroidTest` efface les données de l'app puis la désinstalle : à relancer `installDebug` ensuite.)
- **Pixel 7** (`$PIXEL7_SERIAL`, seul téléphone branché, vérifié par `adb devices -l` ; captures d'écran non utilisées, seulement des
  dumps d'interface `uiautomator` et la copie de la base par `run-as`) :
  1. Une version 13 (debug du jour) y était installée, base vide. Créé par l'interface : une note épinglée avec l'étiquette
     « Travail », une liste de trois éléments dont un coché, une note archivée, une note à la corbeille, une note simple.
  2. `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` par-dessus : l'app s'ouvre, toutes les notes sont là. Base copiée et comparée
     à celle d'avant : `user_version` 14, `BaseNote` et `Label` **identiques octet pour octet**, 5 identités, révision 1, 6 triggers,
     `PRAGMA integrity_check` : ok.
  3. Après la mise à jour, par l'interface : note d'avant modifiée, note et liste créées, note ouverte puis refermée vide, élément
     coché dans la liste d'avant, note archivée depuis une sélection, corbeille vidée, étiquette renommée (« Boulot »). Dans la base :
     chaque note touchée a une nouvelle révision (la note archivée garde son `modifiedTimestamp`), les notes non touchées restent à la
     révision 1, deux traces de suppression (la note vide et celle de la corbeille, avec son identité), l'étiquette garde son identité.
  4. Image ajoutée à une note (sélecteur de photos), app relancée : `AttachmentHash` contient l'empreinte, **égale au `sha256sum`** du
     fichier fait sur le laptop (image de test générée, 852 octets).
  Aucune erreur dans `logcat`. Le Pixel 7 est laissé avec la version 14 (debug) et ces notes de test ; rotation automatique remise
  comme elle était, fichiers de test retirés de `/sdcard`. Aucun outil installé sur le laptop.

### Problèmes rencontrés

- Le rappel `onOpen` vérifiait d'abord que chaque note avait une identité (lecture des ids de toutes les notes) : sur une base à la page
  corrompue, la corruption était alors détectée pendant l'ouverture au lieu de la première requête, et le helper d'androidx réessayait
  en silence sur une base vide (4 tests de `NotesDatabaseCorruptionTest` rouges). Corrigé : à l'ouverture, plus aucune lecture des
  notes (voir point 3).
- Sans rapport avec la 03, vus en passant : le dossier `androidTest` ne compile pas (ci-dessus) ; au démarrage,
  `NotesDatabase.removeLeftoverCopies` supprime le fichier de verrou de Room `NotallyDatabase.lck` du cache (« Deleting the leftover
  copy 'NotallyDatabase.lck' » dans `logcat`), sans effet visible.

### Statut

`done`, commit « feat: suivi des changements pour la synchro (base 14 : identités, révisions, suppressions, empreintes) » (celui qui
contient ce fichier), non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail et options écartées dans « Notes du sous-agent ») :

1. **Suivi par triggers SQLite dans des tables à côté**, `BaseNote` et `Label` intacts, plutôt que des colonnes ajoutées aux notes et
   un marquage dans le code Kotlin. Raison : aucun chemin d'écriture ne peut être oublié, et la migration ne touche à aucune note.
   Où le changer : `data/sync/SyncTracking.kt`.
2. **Compteur de changements par base** (`SyncState.revision`) et origine du dernier changement, plutôt que des dates : la synchro ne
   dépend pas de l'horloge des appareils. Les conflits et la fusion restent à la 04.
3. **Traces de suppression gardées sans limite de temps** jusqu'à ce que la synchro (07) les purge. Une limite de durée (par exemple
   90 jours) reste possible avec `SyncDao.purgeDeletedNotesOlderThan`, au prix de notes supprimées qui reviendraient d'un appareil resté
   éteint plus longtemps.
4. **Une sauvegarde restaurée garde l'identité des notes** quand l'appareil ne les connaît pas (téléphone réinitialisé : pas de doublons
   avec le PC), et en donne de nouvelles sinon. Où le changer : `CommonDao.importBackup`, `SyncDao.adoptNoteSyncId`.
5. **Une étiquette supprimée puis recréée sous le même nom est une nouvelle étiquette** (nouvelle identité).

Mineurs :

6. **Empreintes SHA-256**, calculées au démarrage de l'app pour celles qui manquent et à la demande ; pas de calcul au moment où une
   pièce jointe est ajoutée dans l'éditeur. Où le changer : `data/sync/AttachmentHashes.kt`, `NotesApplication.onCreate`.
7. **`BaseNoteDao.insert` met à jour la note au lieu de la remplacer** (`INSERT OR REPLACE` retiré) : même effet pour l'app, nécessaire
   pour qu'une note enregistrée sans changement ne soit pas vue comme modifiée.
8. **`NotesDatabase.init` utilise `DatabaseConfiguration.copy`**, une API de Room marquée « réservée à la bibliothèque »
   (`@SuppressLint("RestrictedApi")`), seul moyen d'installer le suivi sur toute base quel que soit son constructeur (les tests en
   construisent une cinquantaine). Si une version de Room la retire, la compilation échoue (pas de panne silencieuse) ; l'alternative
   est `addCallback(SyncTracking.callback)` dans chaque constructeur de base.
9. **Le suivi est vérifié à chaque ouverture de la base** (rappel `onOpen`) : lecture du schéma et d'une ligne d'état, sans écriture
   quand tout est en place, et sans jamais lire les notes ni lever d'erreur (voir « Notes du sous-agent », point 3).
10. **Format de l'identité** : 32 caractères hexadécimaux aléatoires (pas un UUID avec tirets) ; le PC peut en créer sous une autre
    forme (16 à 64 caractères `[0-9a-zA-Z-]`).
11. `AGENTS.md` : une ligne ajoutée dans « Database & Storage Patterns » pour décrire le suivi (la documentation complète reste à la 19).
