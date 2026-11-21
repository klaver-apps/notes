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
3. Ce fichier, puis `docs/agent/documents-scan.md` et `feat/document-scanning/design/design.md` (ce que les écrans montrent d'une page).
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

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
