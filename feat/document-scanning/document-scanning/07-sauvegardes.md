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

### État (2026-11-22, en cours) : code et tests écrits, vérification complète et essai Pixel 7 à passer

Pour un agent qui reprendrait : tout ce qui suit est dans l'arbre de travail (premier commit intermédiaire à faire après la
vérification complète). Référence à jour : `docs/agent/documents-scan.md`, « Sauvegardes des documents ».

**Fait** :

- **`:shared`** : `List<NotePage>.withFilesRenamed` (`NotePages.kt`), la seule règle qui renomme les fichiers des pages d'une
  note restaurée (noms inchangés : pages inchangées à la lettre ; le texte reste celui de sa page ; une page garde ce qui
  reste de ses fichiers). Tests `NotePagesTest` (3 de plus).
- **Android** : `exportAsZip` et la sauvegarde « en quittant une note » (`toBackupFiles`, `referencedAttachmentNames`)
  emportent les fichiers des pages (`pageFilesForBackup`) ; `readBaseNotes` lit les documents et la colonne `pages`
  (`documentsLeftOut` retiré) ; `importZip` restaure les fichiers des pages (`importPageFile`) ; `import` refait l'index du
  texte (`PageTexts.refresh`) ; `CommonDao.importBackup` coupe le corps trop long d'un document
  (`withDocumentTextWithinLimit`). `SyncDebugReceiver` : option `pdf` de la commande `document`.
- **PC** : `AndroidDatabase.read` rend les documents ; `Note.withFiles` renomme les fichiers des pages ; `NotesRestore` indexe
  le texte des documents écrits.
- **Tests** : `utils.backup.DocumentBackupTest` (Android, 11), `backup.DocumentBackupTest` (PC, 8),
  `AndroidDatabaseTest.aDocumentIsWrittenAndReadBackWithItsPages`, jeu de données des deux sauvegardes de référence avec un
  document (refaites, `NOTES_RECORD_FIXTURES=1`, Android puis PC), tests à données aléatoires de nouveau sur `Type.entries`
  avec des pages au hasard (`RandomPages.kt`).
- **Essai** : `scripts/backup-e2e.sh` étendu aux documents (pas encore passé).
- **Documentation** : `docs/agent/documents-scan.md`, `docs/agent/desktop-sauvegardes.md`, `AGENTS.md`.

**Reste** : fichier nommé par deux pages restauré une seule fois (mémo dans `withFilesRenamed`), vérification complète,
`scripts/backup-e2e.sh --build` puis `--reset-phone` sur le Pixel 7, tableau de la spec, commit.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
