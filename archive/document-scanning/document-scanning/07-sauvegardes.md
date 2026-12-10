# 07 Sauvegardes

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `fable` / `high` (tâche critique). Dépend de : 04, 06. Statut :
> tableau de la spec.

## Objectif

Les sauvegardes d'Android et du PC contiennent les documents en entier : originaux, pages traitées, réglages, texte OCR (D17). Leur
format reste celui de Notes Android, lu et écrit par les deux apps. La restauration ajoute sans jamais remplacer, comme aujourd'hui.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Backups, imports and exports of the Linux app », « Database & Storage Patterns »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D4, D16, D17, D33, « Règles du chantier ».
3. Ce fichier, puis les « Notes du sous-agent » de [04](04-modele-bases.md) (schéma, ce qui a été fait d'`AndroidDatabase`) et de
   [06](06-synchronisation.md), et `docs/agent/documents-scan.md`.
4. `docs/agent/desktop-sauvegardes.md` ; au besoin `archive/app-linux-synchro/15-desktop-sauvegarde-import.md`.
5. Android : `utils/backup/ExportExtensions.kt` (sauvegarde, `copyDatabaseForBackup`), la restauration, `DesktopBackupCompatibilityTest`,
   `AndroidBackupFixtureTest`. PC : `desktop/…/desktop/backup/` (`AndroidDatabase.kt`, `BackupArchive.kt`, `NotesRestore`,
   `BackupService`), `AndroidDatabaseTest`.
6. `scripts/backup-e2e.sh`.

## Contexte utile

- **Format** : un ZIP (zip4j, AES avec mot de passe) qui contient :
  - la base Room `NotallyDatabase` (écrite et lue sur le PC par `AndroidDatabase`) ;
  - `appearance.json` ;
  - les fichiers sous `Images/`, `Files/`, `Audios/`.

  Les fichiers des pages vont dans un nouveau sous-dossier ou dans un sous-dossier existant, au choix du sous-agent : le format doit
  rester compatible dans les deux sens (Android ↔ PC).
- **Version de la base** : `AndroidDatabase` suit la version de la base Android décidée en 04 (D33). Une nouvelle version de la base
  Android change aussi `AndroidDatabase` (`AndroidDatabaseTest` le signale) et les deux sauvegardes de référence. Celles-ci
  s'enregistrent de nouveau avec `NOTES_RECORD_FIXTURES=1` : `DesktopBackupCompatibilityTest` sur Android, `AndroidBackupFixtureTest`
  sur le PC.
- **Restauration** (`NotesRestore` et la restauration Android) :
  - elle ajoute seulement : une note garde l'identité de la sauvegarde si l'appareil ne la connaît pas, sinon c'est une autre note ;
  - c'est décidé dans la transaction qui écrit : une note reçue entre-temps n'est jamais écrasée ;
  - jamais écraser ni supprimer une note.
- **Règles** :
  - `pragma WAL_CHECKPOINT(FULL)` avant toute copie de la base ;
  - la copie de la base pour une sauvegarde Android laisse de côté ce qui est gardé pour les appareils appairés (`SyncDevice`,
    `SyncNoteBase`, `PendingAttachment`) ;
  - sur le PC, rien des notes ne passe en clair sur le disque (base dans `PrivateTemp`, pièces jointes en flux) ;
  - noms hérités `NotallyX_Backup_*` et `NotallyX_AutoBackup*` intacts.
- **Langues OCR** : les langues téléchargées (16) ne vont pas dans les sauvegardes, elles se retéléchargent. Les langues embarquées sont
  dans l'APK.
- **Ancienne app** : décider ce que fait une version de l'app d'avant ce chantier avec une sauvegarde qui contient des documents. Rien ne
  doit se perdre ni se corrompre en silence, et le choix est à noter.
- **Essais (D35)** : `backup-e2e.sh` (Pixel 7 ↔ PC), étendu aux documents (documents créés par `SyncDebugReceiver`, étendu en 06).
  `scripts/*.sh` est ignoré par `.gitignore` : `git add -f` pour un nouveau script. Toujours `adb devices -l` et la série.

## Tâches

Résultats attendus (la manière revient au sous-agent) :

1. Sauvegarde Android et sauvegarde du PC avec les documents en entier.
2. Restauration des documents sur les deux apps, qui ajoute sans remplacer, avec les fichiers des pages.
3. `AndroidDatabase` complet pour la base des documents ; les deux sauvegardes de référence enregistrées de nouveau et vérifiées.
4. Les langues OCR téléchargées laissées hors des sauvegardes.
5. `backup-e2e.sh` étendu aux documents, passé sur Pixel 7 ↔ PC.
6. `docs/agent/desktop-sauvegardes.md`, `docs/agent/documents-scan.md` et `AGENTS.md` à jour.

## Choix techniques

À la charge du sous-agent :

- l'emplacement des fichiers des pages dans l'archive ;
- la compatibilité avec les anciennes versions des deux apps ;
- la façon de restaurer les pages, et un document déjà connu.

Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans
« Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

L'export PDF et les exports de notes (14, 15, 18) ; la synchro (06).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test` : vert, `DesktopBackupCompatibilityTest`,
  `AndroidBackupFixtureTest` et `AndroidDatabaseTest` compris.
- Tests : sauvegarde Android → restauration PC, sauvegarde PC → restauration Android, avec un document qui a des pages scannées, un PDF
  importé et du texte OCR ; restauration sur un appareil qui connaît déjà le document (rien d'écrasé).
- `scripts/backup-e2e.sh` avec des documents : passe sur Pixel 7 ↔ PC (commande et sortie notées).

## Actions de l'utilisateur

Aucune, sauf si le Pixel 7 est verrouillé : le dire dans le rapport, l'orchestrateur demande le geste.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et l'essai `backup-e2e.sh` (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

### État (2026-11-22) : terminé, essai Pixel 7 ↔ PC passé

**Statut** : `done` — commentaire : « documents entiers dans les sauvegardes des deux apps (fichiers des pages dans `Images/` et
`Files/`), restauration qui ajoute sans jamais changer un document connu, sauvegardes de référence refaites avec un document,
`backup-e2e.sh` des documents passé sur Pixel 7 ↔ PC (21 vérifications, 32 avec `--reset-phone`) ». Commits sur `main`, non
poussés : `604de785` (code, tests, sauvegardes de référence, script, documentation), puis le commit de fin (script : compte des
fichiers, notes, statut). Commons inchangé. Référence à jour : `docs/agent/documents-scan.md`, « Sauvegardes des documents ».

**Vérifications** (`export JAVA_HOME=~/android-studio/jbr`) :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :scan-core:test :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` : **vert** (BUILD SUCCESSFUL, 21 min, sur l'état committé ; Android 962 tests, PC 982, `:shared` 323 (JVM) et 323
  (Android), `:scan-core` 33 ; aucun échec ; ignorés : ceux d'avant, 4 dans `:shared` et 1 de FairScan). `DesktopBackupCompatibilityTest`,
  `AndroidBackupFixtureTest` et `AndroidDatabaseTest` compris. Aucune image Roborazzi ne change.
- **Rouge avant, vert après** : `utils.backup.DocumentBackupTest` (Android) lancé sur le code d'avant (les deux fichiers
  `ExportExtensions.kt` et `ImportExtensions.kt` remis à leur état d'avant) : 9 rouges sur 11, par exemple « a document is
  backed up whole… » (`expected:<[Images/photo1.jpg, …, Files/contract.json]> but was:<[]>` : aucun fichier de page dans la
  sauvegarde), « a document the phone knows is restored as another document… » (`expected:<2> but was:<1>` : document
  laissé de côté), « the text of a document that is too long is cut… » (`expected:<393216> but was:<393266>`). Les deux
  sauvegardes de référence d'avant : 3 rouges sur 4 (`DesktopBackupCompatibilityTest`), puis vertes une fois refaites.
- **Chaque partie retirée une à une**, son test échoue : PC, lecture des documents (8 rouges sur 8), fichiers des pages
  renommés (7), index du texte (6) ; Android, fichiers des pages de la note enregistrée (1 : « the backup on save takes the
  files of the pages », `photo1.jpg` resté abîmé), fichiers des pages manquants de la sauvegarde précédente (1, même test),
  index du texte (6).
- **Les deux sens avec un document** (pages scannées, PDF importé, texte OCR) : sauvegarde d'Android restaurée par le PC
  (`AndroidBackupFixtureTest.theBackupOfAndroidIsRestoredWhole`), sauvegarde du PC restaurée par Android
  (`DesktopBackupCompatibilityTest`, « a backup made by the Linux app… gives the same notes back »), et sur le Pixel 7.
- **Appareil qui connaît déjà le document** : rien n'est écrasé (`DocumentBackupTest` des deux côtés : document inchangé,
  changé depuis, supprimé ; `DesktopBackupCompatibilityTest`, « restored without the check… adds them as other notes » ; et
  sur le Pixel 7, document retravaillé depuis la sauvegarde).
- **Pixel 7 ↔ PC** (`adb devices -l` : le Pixel 7 seul, déverrouillé ; app PC d'essai sans fenêtre ni réseau, dossiers
  `/tmp/notes-backup-e2e`, effacés ensuite) :

  ```text
  $ scripts/backup-e2e.sh --reset-phone        (debug installé avant par : scripts/backup-e2e.sh --build)
  Téléphone → PC
    ok    document d'essai sur le téléphone (deux pages scannées, un PDF de trois pages, leurs textes)
    ok    le téléphone écrit sa sauvegarde
    ok    les 8 fichiers des pages du document sont dans la sauvegarde (photos, pages, PDF, textes)
    ok    le PC la restaure
  1 notes identiques, mêmes identités
    ok    mêmes notes, mêmes identités (le document avec ses pages)
    ok    fichiers des pages du document sur le PC, mêmes noms, mêmes empreintes
    ok    texte lu par le téléphone trouvé par la recherche du PC
    ok    texte du PDF trouvé par la recherche du PC
  PC → téléphone (qui a déjà ces notes)
    ok    document d'essai sur le PC (une page lue, un PDF de deux pages)
    ok    le PC écrit sa sauvegarde
    ok    les fichiers des pages des deux documents sont dans la sauvegarde du PC
    ok    restaurée avec la vérification des doublons : seuls s'ajoutent le document du PC et le document d'avant le retravail
    ok    le document changé sur le téléphone n'est pas écrasé (mêmes pages, mêmes fichiers)
    ok    document du PC sur le téléphone, sous son identité, mêmes pages
    ok    fichiers de ses pages sur le téléphone, mêmes noms, mêmes empreintes
    ok    texte écrit sur le PC trouvé par la recherche du téléphone
    ok    texte de son PDF trouvé par la recherche du téléphone
    ok    document de la sauvegarde ajouté à côté, entier : autre identité, ses 8 fichiers à lui, mêmes empreintes
    ok    aucun fichier partagé entre les deux documents
    ok    restaurée une deuxième fois : rien ne s'ajoute
  PC → téléphone remis à neuf
  2 notes identiques, mêmes identités
    ok    le téléphone retrouve ses notes et le document du PC, sous leurs identités
    ok    fichiers des pages des deux documents sur le téléphone, mêmes noms, mêmes empreintes
    ok    les deux documents sont trouvés par le texte de leurs pages
  Jeu d'essai du PC → téléphone → PC, avec mot de passe
    ok    le PC écrit sa sauvegarde protégée
    ok    mauvais mot de passe : rien n'est restauré
    ok    le téléphone restaure les 20 notes du PC et son document
    ok    le PC restaure la sauvegarde protégée du téléphone
  21 notes identiques, mêmes identités
    ok    aller-retour PC → téléphone → PC sans perte
    ok    le document revient avec les fichiers de ses pages, mêmes noms, mêmes empreintes
    ok    et il est trouvé par le texte de ses pages
  Le téléphone retrouve ses notes du début
  1 notes identiques, mêmes identités
    ok    notes du début, sous leurs identités
    ok    documents d'essai supprimés du téléphone : il a ses notes du début
  Tout passe.
  ```

  Sans option (`scripts/backup-e2e.sh`), les deux premières parties et le ménage : « Tout passe. » aussi. État laissé :
  0 note sur le téléphone (comme au départ), debug de l'arbre de `604de785` installé, tampon `crash` sans Notes, aucune app
  PC d'essai en marche, dossier d'essai effacé. Le Pixel 9a n'était pas branché.

**Fait, par module** :

- **`:shared`** : `List<NotePage>.withFilesRenamed` (`NotePages.kt`), la seule règle qui renomme les fichiers des pages d'une
  note restaurée : noms inchangés, pages inchangées à la lettre ; un texte reste celui de sa page (sa `source` suit le nouveau
  nom du fichier montré), un texte « à refaire » le reste ; une page garde ce qui reste de ses fichiers et n'est retirée que
  sans rien à montrer ; un fichier nommé par deux pages est restauré une seule fois. Tests : `NotePagesTest` (4 de plus).
- **Android** : `exportAsZip` et la sauvegarde « en quittant une note » (`toBackupFiles`, `referencedAttachmentNames`)
  emportent les fichiers des pages (`pageFilesForBackup`, chaque fichier une fois) ; `readBaseNotes` lit les documents et la
  colonne `pages` (`documentsLeftOut` retiré) ; `importZip` restaure les fichiers des pages (`importPageFile`) ; `import`
  refait l'index du texte (`PageTexts.refresh`) ; `CommonDao.importBackup` coupe le corps trop long d'un document
  (`withDocumentTextWithinLimit`). `SyncDebugReceiver` : option `pdf` (et `pdf-bytes`) de la commande `document`.
- **PC** : `AndroidDatabase.read` rend les documents (`documentsLeftOut` retiré) ; `Note.withFiles` renomme les fichiers des
  pages ; `NotesRestore` indexe le texte des documents écrits. La sauvegarde du PC emportait déjà les fichiers des pages (04).
- **Tests** : `utils.backup.DocumentBackupTest` (Android, 12), `backup.DocumentBackupTest` (PC, 9),
  `AndroidDatabaseTest.aDocumentIsWrittenAndReadBackWithItsPages`, `DocumentPagesTest` (le test « a restore leaves the
  documents out… » de 04 devient « the documents of the database of a backup are read with their pages »).
- **Sauvegardes de référence** : le jeu de données a un document de plus (« Document scanné » : page scannée et lue avec la
  place de ses mots, page retravaillée « à refaire », image gardée telle quelle, PDF de trois pages au texte partiel) ;
  `android-backup.zip` et `desktop-backup.zip` refaites (`NOTES_RECORD_FIXTURES=1`, Android puis PC), 14 notes, 15 entrées
  chacune, puis vérifiées sans enregistrement.
- **Tests à données aléatoires** : `BackupFuzzTest`, `FullBackupRoundTripFuzzTest` et `UnicodeBackupRoundTripFuzzTest` tirent
  de nouveau dans `Type.entries` ; un document y a un texte et des pages au hasard avec leurs fichiers (`RandomPages.kt`).
- **Langues OCR** : rien à faire pour les laisser hors des sauvegardes : une sauvegarde ne prend que la base,
  `appearance.json` et les fichiers que les notes nomment. Test de garde dans `DocumentBackupTest` (Android) : un
  `.traineddata` dans les fichiers de l'app, ou même dans le dossier des fichiers joints, ne va pas dans l'archive.
- **Essai** : `scripts/backup-e2e.sh` étendu aux documents (voir sa sortie plus haut).
- **Documentation** : `docs/agent/documents-scan.md` (état, section « Sauvegardes des documents », commandes, table des
  comportements), `docs/agent/desktop-sauvegardes.md`, `AGENTS.md` (« Documents », « Backups… of the Linux app »).

**Choix techniques** (détail et tables : `documents-scan.md`, « Sauvegardes des documents »)

- **Emplacement des fichiers des pages dans l'archive : les dossiers existants**, `Images/` (photo d'origine, page traitée)
  et `Files/` (PDF importé, fichier de texte). C'est là qu'ils sont sur le téléphone, c'est ce que le PC écrivait déjà (04),
  et une seule règle dit où va un fichier (`AttachmentKind`). *Écarté* : un sous-dossier `Pages/` (une deuxième règle de
  rangement à tenir des deux côtés, la sauvegarde partielle d'Android à adapter, et rien à y gagner : une ancienne app ignore
  de toute façon les entrées qu'aucune de ses notes ne nomme). *Risque* : aucun de plus que pour les pièces jointes.
- **Compatibilité avec les anciennes versions** : une sauvegarde d'avant (sans colonne `pages`) se restaure comme avant. Une
  app d'avant ce chantier qui restaure une sauvegarde nouvelle retrouve ses notes et ses listes ; un document y devient une
  **note** (titre et texte) sans ses pages, sous l'identité du document ; la sauvegarde n'est pas modifiée. C'est ce qui a été
  annoncé à D33. *Écarté* : rendre les sauvegardes nouvelles illisibles pour l'ancienne app (elle ne vérifie aucune version :
  il faudrait renommer la base dans l'archive, donc casser pour elle toutes les sauvegardes nouvelles, même sans document) ;
  ranger les documents dans une table à part (la base d'une sauvegarde d'Android ne serait plus une copie de la sienne).
  *Risque* : l'utilisateur d'une ancienne app ne voit pas que des pages manquent (rien ne le lui dit) ; si cet appareil est
  ensuite mis à jour et synchronisé, la fusion voit une note et un document sous la même identité et garde les deux
  (`mergeNote`, copie de conflit) : rien n'est perdu.
- **Restauration des pages** : sous l'identité du document et les noms de ses fichiers quand l'appareil ne les connaît pas
  (pages à la lettre : la synchro suivante trouve les deux appareils égaux) ; sinon un autre document, fichiers à lui.
  L'identité d'une page ne change jamais (elle ne sert qu'à l'intérieur de sa note). L'index de la recherche n'est pas
  restauré, il est refait à partir des fichiers de texte.
- **Document déjà connu** : jamais touché. Identique : doublon, rien ne s'ajoute. Changé depuis, ou supprimé : celui de la
  sauvegarde s'ajoute comme un autre document. *Écarté* : fusionner les pages de la sauvegarde dans le document de l'appareil
  (une restauration qui modifie une note, contraire à la règle « ajoute seulement » ; et sans base commune, la fusion
  doublerait les pages retravaillées).
- **Fichier manquant** : la page garde ce qui reste, plutôt que d'être retirée entière ou gardée avec un nom sans fichier.

**Problèmes et trouvailles**

- **Fichier nommé par deux pages** (une page retravaillée des deux côtés garde deux entrées faites de la même photo, 06) :
  trouvé à la relecture, la restauration l'aurait extrait deux fois, la deuxième sous un autre nom, et le document restauré
  n'aurait plus été celui des autres appareils. Corrigé dans `withFilesRenamed` (un fichier est demandé une fois), tests
  `NotePagesTest.aFileNamedByTwoPagesIsRestoredOnce` et « a photo named by two pages… » des deux côtés. La sauvegarde
  d'Android ne met chaque fichier qu'une fois dans l'archive.
- **`scripts/backup-e2e.sh`** : sa fonction `phone` passait les valeurs au shell du téléphone sans apostrophes (un titre
  avec des espaces était coupé) : corrigé ; le script réveille maintenant le téléphone et s'arrête si Notes n'est pas au
  premier plan. Mon premier passage échouait sur une seule vérification, fausse : j'attendais 9 fichiers pour le document
  du téléphone, il en a 8.
- Le build du site n'est toujours pas vérifiable ici (`yarn` absent) : je n'ai pas touché au site (20).

**Écarts** : aucun sur le fond. `verifyRoborazziDebug`, `:scan-core:test`, `:desktop:verifyRoborazziJvm` et `:desktop:check`
ajoutés à la commande des conditions de succès. `backup-e2e.sh` sans option crée maintenant des documents d'essai sur le
téléphone et les supprime à la fin (voir « Choix à vérifier »).

**Ce que la suite doit savoir**

- **09, 10 à 13 (écrans, scan, OCR, imports)** : rien à faire pour les sauvegardes tant que les pages sont écrites par
  `DocumentPages` et leurs fichiers rangés dans `Images/` ou `Files/`. La sauvegarde « en quittant une note » n'est lancée que
  par l'enregistrement d'un éditeur (`NoteModel.saveNote`) : elle prend alors aussi les fichiers de pages qui lui manquent,
  mais une page ajoutée ou un texte lu sans qu'aucun éditeur n'enregistre attend le prochain enregistrement ou la sauvegarde
  périodique. Si l'éditeur de document (09) doit lancer cette sauvegarde à chaque page ajoutée, c'est
  `autoBackupOnSave(…, savedNote)` (`attachmentsDifferFrom` ne regarde pas les pages : la sauvegarde partielle suffit).
- **16 (langues OCR)** : les ranger dans les fichiers de l'app, hors de `Images/`, `Files/`, `Audios/` ; rien d'autre à faire
  pour les sauvegardes.
- **20 (site)** : dire que les documents vont dans les sauvegardes avec leurs pages, et ce que fait une ancienne app (une
  note sans pages).
- **21 (essais)** : `scripts/backup-e2e.sh --build`, puis `scripts/backup-e2e.sh --reset-phone` ; quand les écrans existeront,
  refaire l'essai avec un vrai document scanné (vraies images, vrai texte lu).
- **22 (revue)** : `importRawDatabase` d'Android garde les pages telles que la base les nomme, comme il garde les pièces
  jointes des notes (fichiers absents compris) ; le PC, lui, retire les pages dont les fichiers ne sont pas là.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

Les plus structurants d'abord. Détail : « Notes du sous-agent » et `docs/agent/documents-scan.md`, « Sauvegardes des
documents ».

1. **Un document que l'appareil a déjà, et qui a changé depuis la sauvegarde, n'est pas fusionné** : la restauration ajoute
   le document de la sauvegarde **à côté**, comme un autre document (deux documents à la fin, à l'utilisateur de supprimer
   celui qu'il ne veut pas). C'est la règle des notes. Où changer : `CommonDao.importBackup` (Android), `NotesRestore` (PC).
2. **Une ancienne app (d'avant les documents) qui restaure une sauvegarde nouvelle** en fait des **notes sans pages** (titre et
   texte), sans rien dire ; la sauvegarde reste entière et l'app à jour la restaure bien. Je n'ai pas rendu les sauvegardes
   nouvelles illisibles pour les anciennes apps (toutes le seraient devenues, même sans document). À confirmer : mettre à jour
   l'app avant de restaurer une sauvegarde récente.
3. **Fichiers des pages dans les dossiers actuels de l'archive** (`Images/`, `Files/`), pas de nouveau dossier.
4. **Fichier d'une page absent de la sauvegarde** : la page garde ce qui reste (sans la page traitée, la photo est montrée et
   le texte est « à refaire » ; sans le fichier de texte, plus de texte) ; une page sans plus rien à montrer est retirée du
   document restauré. Où changer : `withFilesRenamed` (`shared/…/model/NotePages.kt`).
5. **Corps de texte trop long d'un document** (plus de 393 216 caractères, ce qu'aucun des deux éditeurs n'écrit) : **coupé à
   la limite** à la restauration, jamais découpé en plusieurs notes ; les pages sont gardées. Où changer :
   `CommonDao.withDocumentTextWithinLimit`.
6. **Sauvegarde d'Android, fichier de page absent du téléphone** (pas encore reçu par la synchro, ou perdu) : compté dans la
   notification « fichiers ignorés » (ligne « Page: nom du fichier ») ; le bouton « Nettoyer » de cette notification ne retire
   jamais une page (décision de 05), donc la notification revient à chaque sauvegarde tant que le fichier manque.
7. **Base nue** (l'export de l'écran d'erreur, sans fichiers) : restaurée sur le PC, un document revient avec son titre et son
   texte, sans les pages dont les fichiers ne sont pas sur l'ordinateur ; sur Android, les pages restent telles que la base
   les nomme, comme les pièces jointes des notes.
8. **`scripts/backup-e2e.sh` sans option** crée maintenant trois documents d'essai sur le téléphone et les supprime à la fin
   (il en reste les traces de suppression) : avant, il ne changeait rien sur le téléphone. Seulement le Pixel 7 de test.
9. **Le texte d'une page restaurée est cherchable tout de suite** : l'index de la recherche est refait à la fin de la
   restauration, il ne vient pas de la sauvegarde (la base écrite par le PC a la table `PageTextIndex` vide).
