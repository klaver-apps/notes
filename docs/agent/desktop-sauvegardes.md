# Sauvegardes, imports et exports (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/backup/` et `settings/BackupSettingsSection.kt`. Les sauvegardes du PC ont **le
format de Notes Android dans les deux sens** : un ZIP (zip4j, AES avec un mot de passe) qui contient la base d'Android
`NotallyDatabase` (SQLite en clair, tables de Room version 16, identités de synchro comprises), `appearance.json` et les fichiers des
pièces jointes (`Images/`, `Files/`, `Audios/`), celles des pages des documents comprises (photos et pages traitées dans
`Images/`, PDF importés et fichiers de texte dans `Files/`). Réglages → Sauvegardes : « Sauvegarder maintenant… », dossier, sauvegardes
automatiques (fréquence, nombre gardé, en quittant une note), mot de passe ; Restaurer : « Restaurer une sauvegarde… » (ZIP d'Android
ou du PC, XML de Notally, base nue), « Importer des notes depuis une application externe » (Google Keep, Evernote, Quillpad, texte /
Markdown, JSON ; sur Android, ce code existe mais n'a plus d'entrée dans les réglages). « Exporter… » (TXT, MD, HTML, JSON ; pas de
PDF d'une note) dans le menu ⋮ de la sélection et de l'éditeur ; un document y a son PDF à côté de son fichier, en qualité par
défaut (D29, `BackupService.exportNotes` / `exportNote`, `NotesExportResult.pdfsMissing` ; sous-étape 18, voir
[documents-scan](documents-scan.md)).

```bash
# Tests : format (base d'Android écrite et relue, anciennes bases), sauvegarde et restauration, identités, imports (fichiers des
# tests d'Android), exports, sauvegardes automatiques, écran des réglages (images Settings_backups_*), restauration et synchro
./gradlew :desktop:test --tests '*backup*' --tests '*BackupSettingsScreenTest*' --tests '*SyncSynchronisationTest*'
# Android : la sauvegarde faite par le PC est restaurée sans perte (Android → PC → Android), vérification des doublons
./gradlew testDebugUnitTest --tests '*DesktopBackupCompatibilityTest*' --tests '*ImportDuplicatesTest*'
# Documents dans les sauvegardes, des deux côtés (mêmes cas)
./gradlew :desktop:test --tests '*backup.DocumentBackupTest*'
./gradlew testDebugUnitTest --tests '*utils.backup.DocumentBackupTest*'
# Refaire les deux sauvegardes de référence (commitées) après un changement du format ou du jeu de données, dans cet ordre
NOTES_RECORD_FIXTURES=1 ./gradlew :android:testDebugUnitTest --tests '*DesktopBackupCompatibilityTest*'
NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*AndroidBackupFixtureTest*'
# Essai réel Pixel 7 ↔ app PC par adb (dossiers d'essai, sans réseau), documents compris ; sans option, le téléphone
# retrouve ses notes à la fin (les documents d'essai créés sont supprimés) ;
# --reset-phone vide Notes sur le téléphone puis lui rend ses notes (ses appairages sont perdus)
scripts/backup-e2e.sh --build
scripts/backup-e2e.sh --reset-phone
# Commandes d'essai de l'app PC lancée avec un dossier d'essai (refusées sur les données de l'utilisateur)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup export /tmp/essai.zip"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup restore /tmp/essai.zip"   # restore-all : sans vérifier les doublons
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup import GOOGLE_KEEP /chemin/Takeout.zip"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "backup folder /tmp/sauvegardes"  # dossier existant ; puis : backup periodic | on-save
# Côté téléphone (debug) : --es do backup-export --es file x.zip [--es password …] ; backup-restore (fichiers de files/sync-debug/)
```

- **Sauvegardes d'Android** : la copie de la base mise dans une sauvegarde (`copyDatabaseForBackup`) n'a pas ce que le téléphone
  garde pour ses appareils appairés (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`) ; les identités des notes y restent.
- **Format** : `AndroidDatabase` écrit et lit la base d'Android (colonnes JSON de `Converters.kt`, `AndroidJson`). Quand Android change
  de version de base, `AndroidDatabaseTest` échoue : reporter le schéma (`android/schemas/…/<version>.json`) dans
  `AndroidDatabase.SCHEMA`, `VERSION`, `IDENTITY_HASH`, les colonnes de `insertNote` et de `toNote`, puis refaire les sauvegardes de
  référence. Noms hérités de NotallyX jamais renommés : `NotallyDatabase`, `NotallyX_Backup_<date>.zip`, `NotallyX_AutoBackup.zip`.
- **Rien en clair sur le disque** : la base d'une sauvegarde est écrite et lue dans `PrivateTemp` (mémoire de la session), les pièces
  jointes vont de leur fichier chiffré au ZIP (et retour) en flux. Le ZIP lui-même est en clair sans mot de passe (c'est ce qu'est
  une sauvegarde sans mot de passe). Le mot de passe des sauvegardes est dans `backup-password.bin` (AES-GCM, clé dérivée de la clé
  des données), jamais dans `settings.json`.
- **Restauration** (`NotesRestore`) : ajoute, ne remplace ni ne supprime jamais. Une note garde l'identité de la sauvegarde (et les
  noms de ses fichiers) si le PC ne la connaît pas (ni note, ni trace de suppression) ; sinon c'est une autre note (nouvelle
  identité, fichiers à elle). L'identité est décidée dans la transaction qui écrit : une note reçue par la synchro pendant la
  restauration n'est jamais écrasée (sous-étape 23). « Vérifier les doublons » (coché par défaut) écarte les notes déjà là, au contenu identique. Sur un PC
  synchronisé : rien n'est supprimé ni doublé sur le téléphone (`SyncSynchronisationTest`, scénario `sauvegarde` de `sync-e2e.sh`).
- **Documents** : un document va dans une sauvegarde et en revient comme une note, avec ses pages (colonne `pages` de la base,
  le JSON de `NotePage`) et leurs fichiers, qui sont des pièces jointes (`Note.attachmentKeys()`). `Note.withFiles` renomme
  aussi les fichiers des pages (`withFilesRenamed` de `:shared`, la même règle que la restauration d'Android) ; le texte des
  pages restaurées est indexé pour la recherche à la fin de la restauration. Un document que le PC connaît n'est jamais
  changé : celui de la sauvegarde s'ajoute à côté. La table `PageTextIndex` de la base écrite reste vide (chaque app la refait
  à partir des fichiers). Détail, cas et choix : [documents-scan](documents-scan.md), « Sauvegardes des documents ».
- **Sauvegardes automatiques** (`BackupService`, lancé par `Main.kt`, avec ou sans fenêtre) : tous les N jours un
  `NotallyX_Backup_<date>.zip` dans le dossier choisi, les plus anciens supprimés ; « en quittant une note » réécrit
  `NotallyX_AutoBackup.zip`. Réglages sous les clés d'Android (`autoBackupPeriodDays`, `maxBackups`, `backupOnSave`), dossier sous
  `desktopBackupsFolder`.
- **Code commun avec Android** : la lecture du HTML (Keep, Evernote) et la lecture / écriture du Markdown sont dans `:shared`
  (`com.klaver.notes.shared.text`), Android y passe par ses fonctions d'avant (`HtmlUtils.kt`, `MarkdownUtils.kt`). Le reste des
  imports est porté dans `backup/NotesImporter.kt` (mêmes règles, fichiers de test d'Android).
- Les tests ne lancent aucun dialogue de fichiers (`LocalFilePicker` remplacé) ; `LocalBackups` absent : section et « Exporter… » cachés.
- Détails (choix, limites) : `archive/app-linux-synchro/15-desktop-sauvegarde-import.md`.
