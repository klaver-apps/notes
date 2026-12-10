# 04 Modèle et bases

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `fable` / `high` (tâche critique). Dépend de : 01, 03. Statut :
> tableau de la spec.

## Objectif

À la fin de cette sous-étape, le type `DOCUMENT` existe sur les deux apps, avec un modèle de pages qui :

- est stocké dans la base Android (Room) et dans celle du PC ;
- est converti entre `BaseNote` et `Note` ;
- est cherchable par son texte, OCR compris ;
- offre une API d'écriture des pages et du texte OCR, pour les écrans, l'OCR et la synchro qui suivent.

Rien ne se perd : les migrations ne détruisent rien et sont testées, base chiffrée comprise.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (surtout « Database & Storage Patterns », « Shared Code, Synchronisation & Linux App », « Legacy NotallyX
   identifiers »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1–D4, D11, D14, D16, D24, D25, D27–D29, D33, D36, « Contexte
   technique », « Règles du chantier », « Risques ».
3. Ce fichier, puis `docs/agent/documents-scan.md` et `archive/document-scanning/design/design.md` (ce que les écrans montrent d'une page).
4. `docs/agent/desktop-donnees.md`, `docs/agent/synchronisation.md` ; au besoin
   `archive/app-linux-synchro/03-android-preparation-synchro.md`, `04-shared-modeles-fusion.md`, `06-desktop-base-donnees.md`.
5. Android : `data/model/Type.kt`, `BaseNote.kt`, `Converters.kt`, `data/NotesDatabase.kt` (migrations, `version = 15`),
   `data/dao/BaseNoteDao.kt`, `data/sync/SyncTracking.kt`, `SharedModels.kt`, `AndroidSyncStore.kt`, `utils/IOExtensions.kt`.
6. `:shared` : `model/Note.kt`, `merge/NoteMerge.kt`, `sync/SyncFormat.kt`, `sync/engine/SyncKnownLimitsTest` (dans `commonTest`).
7. PC : `desktop/…/desktop/data/` (`Schema.kt`, `NotesDatabase.kt`, `Models.kt`, `AttachmentStore.kt`, `NotesWriter`), `desktop/schemas/`.
8. FairScan : `app/…/domain/Page.kt` (`PageMetadata`, `ScanPage`, `Rotation`), `imageprocessing/…/Ocr.kt` (`OcrTextBox`,
   `OcrCoordinateConverter`), `app/…/platform/AndroidPdfWriter.kt` (`OcrDocument` : comment la couche de texte utilise les positions).

## Contexte utile

- **Contenu d'une page** :
  - page scannée (D3) : la photo d'origine, la page traitée et ses réglages (quadrilatère, rotation, mode de couleur…), le texte OCR ;
    le PDF n'est pas stocké ;
  - PDF importé (D4) : gardé tel quel, ses pages référencées dans l'ordre du document, mêlées aux pages scannées ; l'export fusionne
    (14) ;
  - texte d'un PDF importé (D36) : extrait du PDF à l'import ; une page sans texte est marquée « OCR à refaire », et l'OCR du téléphone
    sert à la recherche seulement.
- **Fichiers** : synchronisés par empreinte comme les pièces jointes (D14). Sur Android, stockés comme les pièces jointes actuelles
  (`filesDir/attachments` ou le dossier public choisi, D16). Sur le PC, chiffrés par `AttachmentStore`.
- **OCR et couche de texte du PDF (D11)** : la couche de FairScan place chaque mot à sa position. Le modèle garde ce qu'il faut pour une
  couche bien alignée, et dit ce que devient la couche d'une page retravaillée sur le PC : D25 garde l'ancien texte, mais ses positions
  ne correspondent plus.
- **« OCR à refaire » (D25)** : la marque d'une page changée sur le PC, ou importée sans texte (D36). L'OCR du téléphone jette son
  résultat si l'empreinte de la page a changé entre-temps : le modèle définit ce qu'est l'empreinte d'une page, y compris pour une page
  de PDF importé.
- **Contraintes d'`AGENTS.md`** :
  - migrations non destructives ; jamais `INSERT OR REPLACE` ;
  - chaque note a sa propre révision ;
  - les tables de synchro se lisent et s'écrivent par `SyncDao` seulement ; sur le PC, pas de SQL hors de `NotesWriter` ;
  - travail lourd hors du fil principal ;
  - identifiants hérités de NotallyX intacts (`NotallyDatabase`…) ;
  - tests de migration, base chiffrée (SQLCipher) comprise ;
  - un nouveau `desktop/schemas/<version>.sql` et une entrée de `Schema.MIGRATIONS` pour le PC.
- **D33, arrêt obligatoire** : avant de créer la version 16 de la base Room, s'arrêter et demander à l'utilisateur. `AGENTS.md` note en
  effet la décision « pas de version 16 » liée aux limites connues de la synchro (`SyncKnownLimitsTest` : le téléphone ne garde ni
  `sentRevision` ni `seenRevision`). Concevoir d'abord le modèle, sans rien écrire en base, pour que la question soit concrète.
- **Interfaces avec les autres sous-étapes** :
  - **05** traite les widgets, la conversion, les exports texte, les doublons, les rappels et les notes masquées côté interface. 04 fait
    compiler chaque `when` exhaustif avec un comportement sûr, et liste dans ses notes ce qu'il laisse à 05.
  - **06** fait la fusion des pages (D24), la montée du format (D15) et le transport des fichiers des pages. Jusqu'à 06, rien d'un
    document ne doit pouvoir se perdre par la synchro : le sous-agent choisit l'état intermédiaire (par exemple, des documents pas encore
    échangés) et le documente. Rien ne casse la synchro actuelle : `SyncSessionSimulationTest` reste vert.
  - **07** met les documents dans les sauvegardes. `AndroidDatabase` (PC) suit le schéma Room : si une version 16 rend
    `AndroidDatabaseTest` rouge, 04 accorde `AndroidDatabase` au schéma, et 07 fait le reste.
  - **09 à 13, 17 à 19** (écrans, OCR, imports) utilisent l'API d'écriture des pages : créer un document, ajouter, retirer et réordonner
    des pages, remplacer le fichier traité et les réglages d'une page, écrire le texte OCR d'une page à condition que son empreinte n'ait
    pas changé, poser ou retirer la marque « OCR à refaire », lire les pages pour l'affichage. Cette API passe par les chemins prévus :
    `NoteModel` et `BaseNoteDao` pour l'éditeur, `SyncDao` et `AndroidSyncStore` pour ce qui est reçu, `NotesWriter` sur le PC. Un
    écrivain en fond (l'OCR) n'écrit jamais par-dessus le changement d'un éditeur : il lit puis écrit dans une transaction (comme
    `WidgetProvider.checkItem`) et respecte `NotesBeingEdited`.
  - **Recherche** : le texte des pages compte dans la recherche des deux apps (requêtes de `BaseNoteDao`, `NoteQuery` du PC). Les
    documents masqués ne sont jamais listés hors de leur écran.
  - **Corbeille** : supprimer un document pour de bon supprime les fichiers de ses pages, des deux côtés, mais jamais un fichier dont
    une autre note ou une autre page a encore besoin.

## Tâches

Résultats attendus (la manière revient au sous-agent) :

1. Le modèle des pages, conçu des deux côtés et écrit dans `docs/agent/documents-scan.md`, **avant** toute écriture en base.
2. **Arrêt D33** : la question à l'utilisateur, avec les choix et leurs conséquences (voir « Actions de l'utilisateur »).
3. Après la réponse : `Type.DOCUMENT` et `NoteType.DOCUMENT`, le modèle dans `BaseNote` et dans `Note`, les conversions de
   `SharedModels.kt` et leurs tests.
4. La base Android selon la réponse : migration, schéma exporté (`kspDebugKotlin`), triggers de `SyncTracking`, `AttachmentHash` pour
   les fichiers des pages, tests de migration (base chiffrée comprise).
5. Le schéma 4 du PC : `Schema.MIGRATIONS`, `desktop/schemas/4.sql`, `StoredNote`, tests de migration.
6. La recherche dans le texte des pages, des deux côtés (D11, D36).
7. La corbeille et la suppression des fichiers des pages, des deux côtés.
8. L'API d'écriture des pages et de l'OCR, sur Android et sur le PC, documentée dans `docs/agent/documents-scan.md`, avec ses tests. Les
   tests couvrent l'écriture conditionnée par l'empreinte et un éditeur qui tient la note pendant une écriture en fond.
9. Chaque `when` sur le type compile avec un comportement sûr ; la liste de ce qui reste pour 05 est dans « Notes du sous-agent ».
10. `mergeNote` fusionne les champs communs d'un document comme ceux d'une note. Pour les pages, l'état intermédiaire est défini et
    documenté (la fusion des pages est pour 06).
11. `AGENTS.md` décrit le type et ce qui change dans les bases (« Database & Storage Patterns », modèles partagés).

## Choix techniques

À la charge du sous-agent :

- la représentation des pages : colonne JSON ou table, identité stable de chaque page (nécessaire à la fusion, D24) ;
- les réglages du traitement gardés ;
- le stockage de l'OCR, positions comprises ;
- la représentation d'une page de PDF importé ;
- l'empreinte d'une page ;
- la stratégie de migration des deux bases ;
- les états intermédiaires pour la synchro et les sauvegardes ;
- la forme de l'API.

Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans
« Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

La fusion des pages et le format d'échange (06) ; les sauvegardes des documents (07) ; les widgets, la conversion et les exports (05) ;
tout écran (08 et suivants).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test` : vert, `SyncSessionSimulationTest` et
  `AndroidDatabaseTest` compris.
- Tests de migration de la base Android depuis la version 15, base chiffrée comprise, et du PC de 3 à 4 : verts, sur des bases qui
  contiennent des notes, des listes et des pièces jointes.
- Tests de l'API : écriture conditionnée par l'empreinte, marque « OCR à refaire », écriture en fond pendant qu'un éditeur tient la
  note.
- `docs/agent/documents-scan.md` décrit le modèle, l'API et les états intermédiaires ; `AGENTS.md` est à jour.

## Actions de l'utilisateur

**Décision D33**. Une fois le modèle conçu, et avant toute version 16, écrire la question dans « Questions pour l'utilisateur ». Elle
présente les choix possibles, chacun avec ses conséquences (migrations, synchro, sauvegardes, `SyncKnownLimitsTest`) et la
recommandation du sous-agent :

- une version 16 pour les documents seulement ;
- une version 16 qui lève aussi les limites connues de la synchro ;
- une autre solution.

Ensuite, s'arrêter avec un rapport « en partie ». L'orchestrateur pose la question et reprend ce sous-agent avec la réponse.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

### Premier passage (2026-11-21) : modèle conçu, arrêt D33

**Statut proposé** : `ongoing` — commentaire : « modèle conçu ; arrêt D33, question posée ». Aucun code, aucune base touchée :
seulement de la documentation.

**Fait** :

- Lu : `CLAUDE.md`, `AGENTS.md`, la spec, ce fichier, les notes de 01 à 03, `design/design.md`, `docs/agent/documents-scan.md`,
  `desktop-donnees.md`, `synchronisation.md`, l'histoire de la décision « pas de version 16 » (`archive/app-linux-synchro.md`,
  `23-corrections-revue-2.md`, `25-evaluation-revue-3.md`), le code demandé (Android : `Type`, `BaseNote`, `Converters`,
  `NotesDatabase`, `BaseNoteDao`, `SyncTracking`, `SharedModels`, `AndroidSyncStore`, `SyncDao`, `AttachmentHashes`,
  `IOExtensions`, `NoteModel.write` ; `:shared` : `Note`, `NoteMerge`, `SyncFormat`, `SyncStore`, `SyncKnownLimitsTest` ; PC :
  `Schema`, `Models`, `NotesAccess`, `AttachmentStore`, `AndroidDatabase`) et FairScan (`Page.kt`, `DocumentMetadata.kt`,
  `Ocr.kt`, `OcrService.kt`, `AndroidPdfWriter.kt`).
- Écrit le modèle dans `docs/agent/documents-scan.md`, section « Modèle des documents (sous-étape 04) » : entrées de `pages`,
  fichiers, texte reconnu, empreinte, « OCR à refaire », stockage des deux côtés, API, états intermédiaires. C'est la référence :
  ce qui suit n'en garde que les raisons.
- Posé la question D33 ci-dessous, avec ce que chaque choix change.

**Choix du modèle, options écartées, risques** :

1. **`pages` : une colonne JSON de `BaseNote`** (et un champ de `Note`), pas une table. Comme `items`, `images`, `reminders` : la
   note s'écrit en une ligne, les triggers de `SyncTracking` suivent la colonne sans changement (ils sont refaits à l'ouverture
   à partir des colonnes), `BaseNoteDao.observe` la donne à l'éditeur, et `AndroidDatabase` du PC n'a qu'une colonne de plus.
   *Écarté* : une table `Page` (il faudrait des triggers de plus pour donner une révision à la note quand une page change, et
   une note ne serait plus une seule ligne).
2. **Une seule classe, `NotePage` de `:shared`, des deux côtés** : `BaseNote.pages` est une `List<NotePage>`, écrite avec
   `SyncFormat.json`. Pas de jumeau Android ni de conversion, et le PC écrit dans une sauvegarde exactement le JSON qu'Android
   lit. Le convertisseur Room lit élément par élément, pour qu'une entrée illisible ne fasse pas perdre les autres (règle de
   `Converters`).
3. **Un PDF importé est une seule entrée** (`kind = PDF`, `pageCount`) : indivisible par construction (Q5). *Écarté* : une entrée
   par page du PDF (un PDF de 300 pages ferait 300 entrées à fusionner, et rien n'empêcherait de les séparer). Conséquence à
   retenir pour tous les écrans : le nombre de pages est `Note.pageCount`, pas `pages.size`.
4. **Le texte reconnu est un fichier par entrée** (texte et positions des mots), nommé dans la page ; un index local
   (`PageTextIndex`) sert la recherche. Raisons et options écartées : « Pourquoi le texte est dans un fichier » de la page de
   doc. *Risque* : l'index est une donnée dérivée, il peut manquer une ligne (document introuvable par son texte, jamais une
   perte) ; `PageTexts.refresh()` le complète, et sa clé est un nom de fichier immuable, donc il ne peut pas être faux.
5. **L'empreinte d'une page est le nom du fichier montré** (`processed`, sinon `original` ; le PDF pour un PDF), parce qu'un
   fichier ne change jamais. *Écarté* : le SHA-256 du contenu (à calculer, et inconnu tant que le fichier n'est pas arrivé).
6. **« OCR à refaire » est calculé** (`text.source` différent de l'empreinte, ou pas de texte, ou `partial`), pas stocké. Une
   page retravaillée sur le PC est donc à refaire sans que le PC ait rien à poser, et la marque ne peut pas contredire l'image.
7. **`processed` est exactement ce qui est montré** (rotation comprise) : tout changement de réglage refait un fichier. Le PC et
   le téléphone montrent la même image sans rien recalculer, et l'empreinte couvre tous les réglages. *Écarté* : la rotation
   comme simple réglage d'affichage (le texte reconnu d'une page tournée ne vaut plus rien, et chaque écran devrait tourner).
8. **Fichiers dans les dossiers existants** (`Images/`, `Files/`), pas de nouveau genre de pièce jointe : `AttachmentHash`,
   `PendingAttachment`, la synchro par empreinte et le format des sauvegardes servent tels quels. *Risque principal de la
   sous-étape* : chaque endroit qui liste « les fichiers que les notes nomment » doit compter ceux des pages, sinon ils sont
   pris pour des fichiers sans note. Relevé sur Android : `AttachmentHashes.referenced`, `AndroidSyncStore.named` et
   `attachmentFiles`, `IOExtensions.referencedAttachments` et `deleteAttachments`, `withCopiedAttachmentFiles`,
   `ImportExtensions.deleteUnreferencedAttachments`, `ExportExtensions` (trois listes), `CleanupMissingAttachmentsWorker`,
   `AutoRemoveDeletedNotesWorker`, `DeletedViewModel` ; dans `:shared` : `SyncSession.attachmentKeys`, `NoteMerge.copyOf` ; sur
   le PC : `NotesAccess.attachmentNames` et `referencedAttachments`, `AttachmentStore.deleteUnused`, `BackupArchive`,
   `NotesImporter`, `NoteDuplicates`. Une seule fonction commune, et un test par liste.
9. **Pas de schéma 4 pour les pages elles-mêmes sur le PC** : elles sont dans le JSON de la note, qui ne change pas pour les
   notes existantes (`encodeDefaults = false`). Le schéma 4 n'ajoute que la table de l'index du texte.

**Ce que la version 16 contiendrait** (rien n'est écrit) : `ALTER TABLE BaseNote ADD COLUMN pages TEXT NOT NULL DEFAULT '[]'`
(seulement si la colonne manque, comme `Migration13`), `CREATE TABLE IF NOT EXISTS PageTextIndex (name TEXT NOT NULL, page
INTEGER NOT NULL, text TEXT NOT NULL, PRIMARY KEY(name, page))`, et, selon la réponse, `ALTER TABLE SyncDevice ADD COLUMN
sentRevision INTEGER` et `seenRevision INTEGER`. Aucune ligne existante n'est réécrite. Le type lui-même ne demande pas de
schéma (`type` est un texte), mais sans la colonne il n'a nulle part où ranger ses pages.

**Suite prévue après la réponse** (ordre) : `NoteType.DOCUMENT`, `NotePages.kt` et ses tests dans `:shared`, `mergeNote` (corps
d'un document fusionné comme celui d'une note, pages par `id`), `SyncSession` qui n'envoie pas de document ; Android : `Type`,
`BaseNote.pages`, convertisseur, `Migration16`, schéma exporté, tests de migration (Robolectric depuis une base 15 avec notes,
listes et pièces jointes ; base chiffrée en test instrumenté sur le Pixel 7, comme `Migration14EncryptedTest`), fichiers nommés,
index, recherche, corbeille, `DocumentPages` ; PC : schéma 4, `NotesWriter`, recherche, `deleteUnused`, `DocumentPages`,
`AndroidDatabase` en 16 et les deux sauvegardes de référence ; les `when` sur le type ; `AGENTS.md`.

**Problèmes** : aucun. **Écart** : aucun par rapport à la sous-étape ; le modèle est décrit avant la question, comme demandé.

### Deuxième passage (2026-11-21) : réponse B, tâches 3 à 11

**Statut proposé** : `done` — commentaire : « type `DOCUMENT`, `NotePage` commun, Room 16 (pages, index, repères), schéma PC 4,
`DocumentPages` ; limites de synchro fermées ; `Migration14EncryptedTest` rouge avant comme après (voir fichier) ». Commits
`eb78fa61` (code) puis le commit de fin (sauvegardes de référence, documentation), sur `main`, non poussés. Commons inchangé.

**Vérifications** (`export JAVA_HOME=~/android-studio/jbr`) :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` : **vert** (sortie 0). Android 935 tests, PC 960, `:shared` 283 (JVM)
  et 283 (Android), aucun échec ; 3 ignorés, ceux d'avant (`SyncOnceSimulationTest`). `SyncSessionSimulationTest` et
  `AndroidDatabaseTest` compris. Aucune image Roborazzi ne change.
- Migration Android depuis la base 15 : `Migration16Test` (Robolectric, base faite d'après `15.json`, avec notes, liste, pièces
  jointes, suivi et appareil appairé : rien n'est réécrit, la révision ne bouge pas) ; **base chiffrée** :
  `Migration16EncryptedTest` sur le Pixel 7, vert (`adb devices -l` ne montrait que le Pixel 7). PC 3 → 4 :
  `SchemaTest.theVersion4AddsTheIndexOfTheTextOfThePagesAndKeepsEverything`.
- API : `DocumentPagesTest` des deux côtés (écriture sous condition d'empreinte, marque « à refaire » posée et retirée,
  écriture en fond pendant qu'un éditeur tient la note : `HELD`, puis écrite une fois la note rendue ; enregistrement de
  l'éditeur qui garde un texte et une page écrits entre-temps).
- Repères de synchro : `SyncPhoneMarksTest`, 5 tests. Les deux enchaînements perdent un changement avec un téléphone sans
  repères (les deux témoins : « Milk Bread Eggs Tea Butter » sans « Jam », « Milk Tea » sans « Coffee ») et ne perdent rien
  avec les repères : rouge avant, vert après, dans le même fichier.
- Sauvegardes de référence refaites (`NOTES_RECORD_FIXTURES=1`, Android puis PC), puis `DesktopBackupCompatibilityTest` et
  `AndroidBackupFixtureTest` verts sans enregistrement.
- Pixel 7 : app debug remise (`installDebug`) après les tests instrumentés (ils la désinstallent), lancée : processus vivant,
  tampon `crash` vide, base créée (journal filtré sur l'app ; aucune capture).

**Problèmes et trouvailles** :

- **`Migration14EncryptedTest` (instrumenté) échoue, et échouait déjà avant cette sous-étape.** Il attend que toutes les notes
  migrées aient la révision 1 (`identities.all { it.revision == 1L … }`), ce qui n'est plus vrai depuis la sous-étape 26 de
  l'app Linux (`SyncTracking.spread` donne une révision à chaque note). Vérifié en le lançant sur le code d'avant (commit
  `b1ced241`) : même échec, même ligne. Je lui ai seulement ajouté `Migration16`, sans quoi il n'ouvrait plus la base. À
  corriger à part (ses assertions de révision sont à reprendre) : hors périmètre.
- **Site** : `npm run build` dans `documentation/` ne tourne pas sur cette machine (`spawn yarn ENOENT`, avant toute page) : la
  page `pairing-and-sync.mdx` modifiée n'a pas pu être vérifiée par le build. Le changement est du texte et un encadré
  `:::tip`, comme les autres de la page.
- Les tests de sauvegarde à données aléatoires tiraient le type dans `Type.entries` : ils ne tirent plus que `NOTE` et `LIST`
  (une restauration laisse les documents de côté jusqu'à 07). À remettre à `Type.entries` en 07 : `BackupFuzzTest`,
  `FullBackupRoundTripFuzzTest`, `UnicodeBackupRoundTripFuzzTest`.
- Des tests qui écrivaient `BaseNote` par SQL avec la liste des colonnes ont pris la colonne `pages` (`Migration14Test`,
  `SyncTrackingTest`) ; trois tests attendaient la version 15 de la base.

**Écarts** : aucun sur le fond. Le schéma 4 du PC ne porte que l'index du texte (les pages sont dans le JSON de la note).
`verifyRoborazziDebug`, `:desktop:verifyRoborazziJvm` et `:desktop:check` ont été ajoutés à la commande des conditions de
succès.

Réponse de l'utilisateur à D33 : **B, branchement en 04** (voir « Questions pour l'utilisateur »). Le modèle écrit au premier
passage est appliqué tel quel ; `docs/agent/documents-scan.md`, « Modèle des documents », est la référence à jour.

**Ce qui est fait, par module** :

- **`:shared`** : `NoteType.DOCUMENT` ; `model/NotePages.kt` (`NotePage`, `NotePageKind`, `PageSettings`, `PageTextRef`,
  `PageTextFile` et ses pages et mots, `PageTextWrite`, `fingerprint`, `needsText`, `Note.pageCount`, `Note.attachmentKeys()`
  pages comprises, `withPagesAdded` / `Removed` / `withPageMoved` / `withProcessed` / `withText` / `withTextStale`) ;
  `Note.pages` ; `mergeNote` (corps d'un document fusionné comme celui d'une note, pages par `id`, copie de conflit avec ses
  propres pages et fichiers) ; `SyncFormat.DOCUMENTS_EXCHANGED = false` et `SyncSession` qui n'envoie aucun document
  (`nextChanges`, `acknowledgeLost`). Tests : `NotePagesTest`, `PagesMergeTest`, `SyncDocumentsNotExchangedTest` (rouge sans
  la garde : vérifié en la retirant), `SyncKnownLimitsTest` refait en test de non-régression.
- **Android** : `Type.DOCUMENT` ; `BaseNote.pages` (`List<NotePage>`, convertisseur `Converters.pagesToJson` / `jsonToPages`
  qui saute une page illisible sans perdre les autres) ; base **16** : `Migration16` (colonne `pages` avec défaut `'[]'`, table
  `PageTextIndex`, colonnes `SyncDevice.sentRevision` et `seenRevision`, chacune seulement si elle manque), schéma exporté
  `android/schemas/…/16.json` ; `AndroidSyncStore` garde les deux repères (`peerState`, `putPeerState`, `sent`,
  `applyIncoming`) ; `data/document/DocumentPages` et `PageTexts` ; recherche (`BaseNoteDao.getByKeyword` avec l'index) ;
  fichiers des pages dans toutes les listes de fichiers (`AttachmentHashes.referenced`, `AndroidSyncStore.named` et `local`,
  `referencedAttachments`, `deleteAttachments`, `withCopiedAttachmentFiles`, `deleteUnreferencedAttachments`,
  `AutoRemoveDeletedNotesWorker`, `DeletedViewModel`) ; `NoteModel` qui garde les pages et le type d'un document ;
  `readBaseNotes` qui laisse les documents de côté ; `PageTexts.refresh` au démarrage et à la réception d'un fichier.
  Tests : `Migration16Test` (base 15 faite d'après `15.json`, notes, liste, pièces jointes, suivi, appareil), `DocumentPagesTest`
  (14), `SyncPhoneMarksTest` (les deux anciennes limites sur la vraie base Room, avec leurs témoins sans repères),
  `Migration16EncryptedTest` (instrumenté, base chiffrée).
- **PC** : schéma **4** (`PageTextIndex`, `desktop/schemas/4.sql`) ; `NotesReader.notes(query)` cherche aussi dans l'index ;
  `NotesWriter.putPageTexts` / `removePageTexts` ; `Note.attachmentNames()` renvoie `attachmentKeys()` (pages comprises :
  `referencedAttachments`, `deleteUnused`, `DesktopSyncStore`, `BackupArchive`…) ; images des pages d'un document masqué dans
  `hiddenImages` ; `data/DocumentPages` et `PageTexts` (`NotesStorage.documents`, `pageTexts`) ; `AndroidDatabase` en version
  16 (colonne `pages` lue et écrite, `SyncDevice`, `PageTextIndex`, nouvelle empreinte Room) et restauration qui laisse les
  documents de côté. Tests : `SchemaTest.theVersion4…`, `data.DocumentPagesTest` (8), `AndroidDatabaseTest`.

**Chaque `when` sur le type, comportement sûr retenu** (liste pour 05, 08, 09, 17 et 18) :

| Où | Document traité comme | Reste à faire |
| --- | --- | --- |
| `openNote`, `getOpenNoteIntent`, `NotesFragment`, `MainActivity.startNewNote`, `WidgetProvider.setOpenNoteIntent`, `SyncDebugReceiver` | ouvre l'éditeur des notes (titre et texte) ; `NoteModel.setState` reprend le type `DOCUMENT` et les pages, donc l'enregistrement ne change ni l'un ni les autres | éditeur de document (09) |
| `createNoteUrl` | lien `note://<id>/DOCUMENT` | — |
| `toTxt`, `toJson`, `toHtml`, `toMarkdown`, `shareNote` (Android) ; `NoteExport` (PC) | une note : titre et texte | texte reconnu et PDF à côté (05, D29) |
| `BaseNoteVH` (carte, vide, « titre seul »), `NoteCard` et `EditorDialogs.preview` (PC) | une note : titre et texte ; une carte de document n'est « vide » que sans pages | carte avec la page 1 (08, 17) |
| `MainActivity.setFabType`, `NotesOverviewFragment` (segment, titre), `OverviewPageFragment.getBackground` | une note ; pas de segment | onglet Documents (08) |
| `EditActivity` (boutons de saut, pied de liste), `NoteEditor` (PC) | une note : champ de texte | éditeur (09), visionneuse (18) |
| `NoteActionHandler.convertTo`, `NoteModel.convertTo`, `NoteEditorState.convert` | ne font rien (D27) | retirer « Convertir » du menu d'un document (05) |
| `WidgetFactory` | une note (son texte) | empêcher de choisir un document (05, D28) |

**À 05 aussi** : doublons (`DuplicateNotes`, `NoteDuplicates` : les pages ne sont pas comparées), rappels et notes masquées côté
interface, `CleanupMissingAttachmentsWorker` (ne touche pas aux pages : rien n'y est retiré), import JSON
(`ModelExtensions` lit `type` : un `DOCUMENT` exporté en JSON revient sans pages).

**À 06** : retirer `SyncFormat.DOCUMENTS_EXCHANGED` avec la montée de `READABLE_SINCE` ; fusion des pages champ par champ et de
l'ordre (aujourd'hui : entrée entière de la version changée en dernier) ; un document créé avant 06 et déjà dépassé par une
session ne repart qu'à son prochain changement (essais seulement) ; `AndroidSyncStore.receiveAttachment` et
`DesktopSyncStore` indexent déjà un fichier de texte reçu (`PageTexts.refresh`).

**À 07** : fichiers des pages dans l'archive d'Android (`ExportExtensions`, trois listes : pas touchées), restauration des
documents des deux côtés (retirer `documentsLeftOut`), `PageTexts.refresh` après une restauration, les deux sauvegardes de
référence (refaites ici pour le schéma 16, sans document).

**À 09 à 13, 17 à 19** : l'API est `DocumentPages` (Android : `DocumentPages(context, database)`, fonctions `suspend` ; PC :
`storage.documents`, fonctions bloquantes, jamais sur le fil de l'interface). Les fichiers d'une page sont mis par l'appelant
dans `Images/` ou `Files/` sous un nouveau nom **avant** d'appeler `add` ou `replaceProcessed`. L'OCR prend
`page.fingerprint` au départ et le rend à `writeText` ; sur `HELD`, il garde son résultat et réessaie quand la note est
rendue. Types de `:shared` à convertir vers ceux de `:scan-core` : `PageQuad` ↔ `Quad`, `PageColorMode` ↔ `ColorMode`,
`PageSettings.rotation` = rotation totale (base + manuelle de FairScan).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

### D33 : faut-il une version 16 de la base de Notes Android, et que doit-elle contenir ? (bloquante)

**Pourquoi la question se pose.** Un document a des pages, et il faut les ranger dans la base du téléphone : une colonne de plus
dans la table des notes, et une petite table pour chercher dans le texte reconnu. Changer les tables, c'est passer la base de
la version 15 à la version 16. Or vous aviez décidé le 2026-11-13 de ne pas faire de version 16 : elle ne servait alors qu'à
fermer deux cas rares où la synchro peut perdre une modification, et une migration pour ces deux cas vous avait paru trop
coûteuse et trop risquée. Ces deux cas sont restés des « limites connues », écrites sur le site.

**Ce qui est vrai quel que soit le choix A ou B** :

- La migration **ajoute** seulement : aucune note, liste ou pièce jointe existante n'est réécrite. Elle est testée sur une base
  15 remplie, base chiffrée comprise (sur le Pixel 7).
- **Pas de retour en arrière** : une fois ouverte par la nouvelle app, la base est en 16, et une ancienne version de Notes ne
  l'ouvre plus. Avant d'installer sur le Pixel 9a, faire une sauvegarde, comme d'habitude.
- **Sauvegardes** : les nouvelles sauvegardes contiennent une base 16. Les anciennes se restaurent toujours. Une ancienne
  version de Notes qui restaurerait une sauvegarde nouvelle retrouverait ses notes et ses listes, mais pas les pages des
  documents. L'app PC est mise à niveau pour lire et écrire ce format (prévu, sous-étapes 04 et 07).
- La base du PC passe du schéma 3 au schéma 4 (une table de plus, vide), avec la copie de sécurité habituelle.

**Choix A : une version 16 pour les documents seulement.**

- Contenu : la colonne des pages et la table de recherche. Rien d'autre ne bouge.
- Synchro : inchangée. Les deux limites connues restent, `SyncKnownLimitsTest` et le texte du site restent tels quels.
- Si vous vouliez fermer ces limites plus tard, il faudrait une version 17 : une deuxième migration, avec les mêmes
  précautions à refaire (tests, sauvegardes de référence, app PC).

**Choix B : une version 16 qui lève aussi les deux limites connues de la synchro. (recommandé)**

- Contenu : le choix A, plus deux nombres gardés par appareil appairé (jusqu'où le téléphone a envoyé, ce qu'il a vu du PC).
  Le PC les garde déjà depuis son schéma 3 ; le téléphone ferait pareil.
- Ce que cela ferme : (a) le fichier de la base du téléphone remplacé par une copie plus ancienne puis beaucoup modifié avant la
  synchro suivante ; (b) le PC remis en arrière (sauvegarde du système, instantané) alors que le téléphone avait reçu un message
  en partie. Dans les deux cas, une modification peut aujourd'hui être perdue sans que rien ne le dise ; avec B, les deux
  appareils s'en aperçoivent et recomparent tout, sans rien écraser.
- Travail en plus : une quarantaine de lignes dans la synchro du téléphone, sur le modèle de ce que fait déjà le PC ; les tests
  des limites deviennent des tests de non-régression ; le site, `AGENTS.md` et `docs/agent/synchronisation.md` sont repris
  (le site peut de nouveau dire que rien n'est perdu dans ces cas).
- Risque : on touche à la synchro du téléphone, celle de vos vraies notes. Il est limité : le moteur est déjà testé avec un
  appareil qui garde ces deux nombres (c'est le cas du PC, et de la simulation à 120 000 scénarios), et `sync-e2e.sh` repasse
  en 21.
- Je propose de faire ce branchement dans cette sous-étape, avec la migration. Si vous préférez ne toucher à la synchro qu'en
  06 (la sous-étape de la synchro), dites-le : la 04 n'ajouterait alors que les deux colonnes, vides et sans effet.

**Choix C : pas de version 16, une autre solution. (déconseillé)**

- Ranger les pages ailleurs que dans une nouvelle colonne : dans une colonne existante détournée, dans un fichier à part par
  document, ou dans une deuxième base. Dans les trois cas, on perd ce qui protège les notes aujourd'hui : le suivi des
  changements par les triggers (donc la synchro), l'écriture d'une note en une seule fois, et le chemin unique des sauvegardes
  et du chiffrement. La recherche dans le texte reconnu n'aurait pas de table non plus.
- Je ne vois pas de solution sans version 16 qui tienne la règle « aucune note ne se perd ».

**Ma recommandation : B.** La raison de 2026-11-13 était le coût et le risque d'une migration pour deux cas rares. La migration
est maintenant nécessaire de toute façon : fermer les deux limites ne coûte plus qu'un petit ajout, et évite une version 17.
Si vous préférez ne rien changer à la synchro pendant ce chantier, A convient aussi et ne ferme aucune porte, sauf le coût d'une
deuxième migration plus tard.

**Réponse attendue** : A, B (branchement en 04 ou en 06) ou C.

**Réponse de l'utilisateur (2026-11-21, transmise par l'orchestrateur) : B, branchement en 04.** La version 16 contient les
documents (colonne `pages`, index de recherche) et lève les deux limites connues de la synchro : colonnes `sentRevision` et
`seenRevision` de `SyncDevice`, branchées dans `AndroidSyncStore` dès cette sous-étape ; `SyncKnownLimitsTest` devient un test de
non-régression ; le site, `AGENTS.md` et `synchronisation.md` sont repris.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

Premier passage : choix de conception, pas encore dans le code. Les plus structurants d'abord. Détail et raisons : « Notes du
sous-agent » et `docs/agent/documents-scan.md`, « Modèle des documents ».

1. **Le texte reconnu est rangé dans un fichier par page** (avec la position des mots), et non dans la base. La recherche passe
   par un index local qui se refait à partir de ces fichiers. Raison : la note reste légère même pour un gros document (une ligne
   trop grosse ne se lit plus sur Android). Effet visible : un document reçu par la synchro n'est trouvé par son texte qu'une
   fois ses fichiers de texte arrivés.
2. **Un PDF importé compte pour une seule entrée du document**, quel que soit son nombre de pages : on ne peut ni le couper ni
   supprimer une seule de ses pages (Q5). Supprimer « une page de PDF » dans les écrans voudra dire retirer le PDF entier : à
   confirmer en 09 et 18.
3. **« OCR à refaire » est déduit** (le texte ne vient pas de l'image actuelle), il n'y a pas de marque à poser. Une page blanche
   garde un texte vide et n'est pas relue sans fin. Un changement de langues de reconnaissance ne fait rien relire tout seul.
4. **Écrire le texte reconnu ne change pas la date de modification** du document (c'est le téléphone qui lit) ; ajouter,
   retirer, déplacer ou retravailler une page la change.
5. **Page retravaillée dont le texte n'est pas encore relu** : dans le PDF exporté, l'ancien texte est mis sans position (le PDF
   reste cherchable, la sélection du texte n'est pas alignée sur cette page) jusqu'à la relecture par le téléphone. À faire en 14.
6. **Les fichiers des pages vont dans les dossiers actuels des pièces jointes** (`Images`, `Files`), fichiers de texte compris
   (`.json` dans `Files`). Avec les données dans le dossier public, ils y sont visibles comme les autres.
7. **Une seule rotation gardée par page** (le total), pas la rotation de la prise de vue et celle de l'utilisateur à part comme
   FairScan.
8. **Jusqu'à 06, les documents ne sont pas échangés par la synchro** (les notes et les listes le sont comme avant) ; **jusqu'à
   07, une restauration laisse les documents de côté**. Aucun écran ne crée de document avant 08 : ces états ne concernent que
   les essais.

Deuxième passage (dans le code) :

9. **Jusqu'à 09 (et 18 sur le PC), un document s'ouvre dans l'éditeur des notes**, sur son titre et son texte ; il reste un
   document et garde ses pages à l'enregistrement. Raison : c'est le seul comportement qui ne perd rien et ne demande aucun
   écran. Où le changer : `openNote` et `getOpenNoteIntent` (`AndroidExtensions.kt`), `NoteEditor.kt` sur le PC.
10. **La colonne `pages` a le défaut `'[]'` aussi dans une base neuve** (`@ColumnInfo(defaultValue)`) : une base migrée et une
    base créée par cette version ont exactement les mêmes tables, et une écriture qui ne connaît pas la colonne (l'app PC d'avant
    dans une sauvegarde, un test) ne casse pas.
11. **Le test `SyncKnownLimitsTest` garde son nom** bien qu'il soit maintenant un test de non-régression (il est cité dans
    l'historique) ; les simulations `…WithThePhoneAsItIs` deviennent `…WithAPhoneWithoutMarks`. Le pendant sur la vraie base du
    téléphone est `SyncPhoneMarksTest`.
12. **Site** (`pairing-and-sync.mdx`) : l'encadré « Known limits » est remplacé par une phrase (les deux appareils voient une
    copie ancienne, du PC comme du téléphone) et un conseil (restaurer une sauvegarde plutôt que remplacer la base). Texte à
    relire.
13. **Les repères d'une ligne `SyncDevice` migrée restent vides jusqu'à la première synchro** : rien n'est déduit d'un repère
    vide (comme le PC avec ses lignes du schéma 2). La protection vaut donc à partir de la première synchro après la mise à jour.
14. **Une sauvegarde faite par le PC emporte déjà les fichiers des pages** (ils font partie des fichiers de la note), une
    sauvegarde d'Android pas encore ; les deux restaurations laissent les documents de côté jusqu'à 07.
