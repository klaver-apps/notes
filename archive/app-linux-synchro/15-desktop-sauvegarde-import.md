# 15 Sauvegarde et import desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 06, 09. Statut : tableau de la spec.

## Objectif

L'app PC sauvegarde et restaure les notes dans un format **compatible avec Notes Android dans les deux sens** (une sauvegarde faite sur le
PC se restaure sur le téléphone, et inversement), exporte les notes comme Android, et importe depuis les mêmes sources (Google Keep,
Evernote, Quillpad, JSON, texte). Aucune perte de données, y compris notes masquées, pièces jointes et informations de synchro.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (noms de fichiers de sauvegarde hérités `NotallyX_Backup_*`, `NotallyX_AutoBackup*`)
2. La spec : « Critères d'acceptation globaux », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) (format de sauvegarde mis à jour), de la
   [04](04-shared-modeles-fusion.md) et de la [06](06-desktop-base-donnees.md)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `utils/backup/` (export, import, sauvegarde automatique), `data/imports/`

## Contexte utile

- Restaurer une sauvegarde sur un appareil synchronisé ne doit pas provoquer de suppressions ou de doublons en cascade chez l'autre
  appareil : à concevoir avec les informations de synchro de la 03 et de la 04.
- Les importeurs et exporteurs Android sont du Kotlin en partie indépendant d'Android : les faire passer dans `:shared` est souhaitable si
  le comportement Android ne change pas (tests Android verts).
- Les réglages de sauvegarde s'ajoutent par le point d'extension de l'écran de réglages (14).

## Tâches

1. Sauvegarde et restauration compatibles avec Android, dans les deux sens.
2. Sauvegarde automatique sur PC, si elle a un sens (à justifier).
3. Exports et imports équivalents à ceux d'Android.
4. Réglages de sauvegarde dans l'écran de la 14.
5. Tests : aller-retour Android → PC → Android sur un jeu de données complet ; anciennes sauvegardes ; restauration sur un appareil
   synchronisé.

## Choix techniques

À la charge du sous-agent : partage du code de sauvegarde et d'import avec Android, comportement d'une restauration vis-à-vis de la
synchro, sauvegarde automatique sur PC. Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ;
les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Le format de sauvegarde Android lui-même (déjà adapté par la 03), sauf correction nécessaire et testée.

## Conditions de succès

- Tests de `:desktop` et `:shared` verts ; Android vert (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`).
- Essai réel : une sauvegarde du Pixel 7 restaurée sur le PC (dossier de données isolé), puis l'inverse, sans perte.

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

### Ce qui a été fait (2026-11-12)

L'app PC **sauvegarde et restaure dans le format de Notes Android, dans les deux sens**, fait des sauvegardes automatiques, importe
depuis Google Keep, Evernote, Quillpad, des fichiers texte / Markdown et JSON, et exporte les notes en TXT, MD, HTML et JSON. Tout est
dans `desktop/src/main/kotlin/com/klaver/notes/desktop/backup/` :

| Fichier | Contenu |
| --- | --- |
| `AndroidDatabase.kt` | La base de Notes Android (`NotallyDatabase`, SQLite en clair) **écrite** table pour table comme Room la fait (version 15, `room_master_table`, `NoteSync`, `LabelSync`, `DeletedNote`, `DeletedLabel`, `SyncState`, `AttachmentHash`) et **lue** quelle que soit sa version (colonnes absentes = valeur par défaut, comme `readBaseNotes` d'Android) ; `AndroidJson` : le JSON des colonnes (`Converters.kt`), lu avec la même tolérance |
| `BackupArchive.kt` | Le ZIP (zip4j, AES si mot de passe) : `export`, `restore`, `restoreDatabase` ; `NotesRestore` : les règles d'une restauration (identités, fichiers, liens, étiquettes) |
| `NoteDuplicates.kt` | « Vérifier les doublons », portage de `DuplicateNotes` d'Android |
| `NotesImporter.kt`, `ListSyntax.kt` | Imports Keep, Evernote, Quillpad, texte / Markdown, JSON, et ancienne sauvegarde XML de Notally |
| `NoteExport.kt`, `ExportDialog.kt` | Exports TXT, MD, HTML, JSON (contenu de `toTxt`, `toMarkdown`, `toHtml`, `toJson` d'Android), dialogue « Exporter… » |
| `BackupService.kt` | Le service de l'app lancée : actions de l'écran, sauvegardes automatiques, réglages (`BackupSettings`), mot de passe (`SealedBackupPassword`) |

Ailleurs : `settings/BackupSettingsSection.kt` (la section, plus cachée), `Main.kt` (service créé, démarré, fermé ; `LocalBackups`),
`sync/ControlSocket.kt` (commandes `backup …`), `data/MasterKey.kt` et `NotesStorage.kt` (clé et fichier du mot de passe),
`attachments/SystemTools.kt` (`FilePicker.chooseFolder`), `main/SelectionBar.kt`, `main/MainScreen.kt`, `editor/NoteEditor.kt`
(« Exporter… »), `desktop/build.gradle.kts` (zip4j, module `java.xml` du paquet). Dans `:shared` :
`shared/src/jvmCommonMain/…/shared/text/{MarkdownSpans,HtmlSpans}.kt`. Côté Android : `HtmlUtils.kt` et `MarkdownUtils.kt` (réduits à un
appel du code commun), `SharedModels.kt` (`toNoteSpan`, `toSpanRepresentation`), `DuplicateNotes.kt` (correction, voir plus bas),
`SyncDebugReceiver.kt` (commandes `backup-export`, `backup-restore`), chaînes `desktop_backup*` (en, fr). `scripts/backup-e2e.sh`.

### Choix retenus, options écartées, risques

1. **Format : exactement celui d'Android, écrit par le PC.** Le ZIP contient `NotallyDatabase` (la base Room 15 en clair),
   `appearance.json` et `Images/`, `Files/`, `Audios/`. Le PC n'a pas Room : il écrit les mêmes tables par JDBC (le pilote SQLite de
   la 06, sans clé), avec les colonnes JSON de `Converters.kt` (mêmes propriétés ; les étiquettes dans la forme exacte que la requête
   `LIKE` d'Android cherche, « / » échappé). `AndroidDatabaseTest` compare le schéma écrit au fichier `android/schemas/…/15.json` :
   une version 16 d'Android fait échouer le test tant que `AndroidDatabase` n'a pas suivi. *Écartés* : un format propre au PC avec
   conversion (deux formats à tenir) ; copier `notes.db` du PC (chiffré par la clé de ce PC, illisible ailleurs, et ce n'est pas le
   format d'Android).
2. **Ce qu'une sauvegarde du PC contient** : toutes les notes (masquées comprises, comme la sauvegarde d'Android qui est une copie de
   sa base), toutes les étiquettes, les fichiers de toutes les pièces jointes, et les informations de synchro qui appartiennent aux
   notes : identité de chaque note et de chaque étiquette, révisions, traces de suppression, compteur et identité de la base,
   empreintes. **Pas** les appairages ni les bases de fusion par appareil (`SyncDevice`, `SyncNoteBase` restent vides) : ils
   appartiennent à une installation, pas aux notes (choix de la 06 pour `devices.json`), et aucune restauration ne les lit.
3. **Restauration = ajout, jamais remplacement** (comme Android : `CommonDao.importBackup`). Pour chaque note de la sauvegarde :
   - son identité est **inconnue** du PC (ni note, ni trace de suppression) → elle la **garde**, et ses fichiers gardent leurs noms :
     restaurée sur un PC neuf, elle reste la même note pour le téléphone, la synchro suivante la trouve égale (ni doublon de note, ni
     pièce jointe en double) ;
   - son identité est **connue** (la note est là, modifiée ou non, ou elle a été supprimée ici) → c'est une **autre note** (nouvelle
     identité, fichiers à elle) : une restauration n'écrase jamais une note et ne fait jamais revenir sous son identité une note que
     les appareils viennent de supprimer ;
   - « Vérifier les doublons » (coché par défaut, comme Android) écarte la note si le PC a déjà une note au contenu identique.
   Une restauration est un changement fait sur ce PC : les notes ajoutées partent vers les appareils appairés comme toute note
   neuve. **Rien n'est supprimé chez l'autre appareil, rien n'y est doublé** : testé avec la vraie synchro
   (`SyncSynchronisationTest`, deux scénarios). *Écartés* : « remplacer tout par la sauvegarde » (supprimerait en cascade sur le
   téléphone ce qui a été écrit depuis) ; fusionner la note restaurée dans la note présente (une restauration sert justement à
   retrouver un état ancien à côté de l'actuel).
4. **Liens entre notes** : Android désigne la cible par son numéro dans la base (`note://12/NOTE`), le PC par son identité. À
   l'écriture, la cible devient le numéro de la note dans la base écrite ; à la restauration, l'identité de la note restaurée (ou du
   doublon présent).
5. **Rien en clair sur le disque en chemin** (règle de la 12) : la base d'une sauvegarde est écrite et lue dans `PrivateTemp`
   (`$XDG_RUNTIME_DIR`, en mémoire), les pièces jointes passent en flux de leur fichier chiffré au ZIP et retour ; les exports Keep /
   Quillpad ne sont jamais décompressés sur le disque (Android les décompresse dans son cache), les ressources d'Evernote sont
   décodées note par note. Le ZIP est écrit sous un nom temporaire dans le dossier de destination, relu (base comparée), puis mis en
   place d'un coup. Sans mot de passe, le ZIP est en clair : c'est le choix de l'utilisateur, comme sur Android.
6. **Mot de passe des sauvegardes** : fichier `backup-password.bin` du dossier de données, AES-256-GCM, clé dérivée de la clé des
   données (donc du portefeuille quand elle y est), `rw-------` ; jamais dans `settings.json`, ni exporté, ni sauvegardé. *Écarté* :
   une table de plus dans la base (migration de schéma pour une seule valeur).
7. **Sauvegarde automatique sur PC : oui, elle a un sens.** La synchro n'est pas une sauvegarde (une suppression ou une erreur se
   propage aux deux appareils) ; l'app tourne en fond (16) ; un dossier du PC peut être celui d'un disque externe ou d'un outil de
   copie. Reprise telle qu'Android : tous les N jours `NotallyX_Backup_<date>.zip`, les plus anciennes supprimées (jamais celle qui
   vient d'être écrite, jamais par une sauvegarde vide ou coupée), et « en quittant une note » `NotallyX_AutoBackup.zip`. Désactivée
   par défaut (il faut choisir un dossier). Un échec est écrit dans le journal et sous la section des réglages (le PC n'a pas encore
   de notifications : 17).
8. **Partage du code avec Android** : la lecture du HTML (Keep, Evernote) et la lecture / écriture du Markdown (500 lignes, dont
   l'aller-retour exact des styles) sont passées dans `:shared` (`shared.text`, sur `NoteSpan`) ; Android garde ses fonctions, qui
   convertissent seulement les spans (ses tests `MarkdownUtilsTest`, fuzz et `HtmlUtilsTest` restent verts sans y toucher). Le reste
   est **porté** dans `:desktop` : les importeurs d'Android sont liés à `Uri`, `DocumentFile`, `BaseNote`, `org.json`, simple-xml,
   et la sauvegarde à Room et SAF ; les passer dans `:shared` aurait demandé de réécrire leur côté Android pour un gain faible, avec
   un risque sur des chemins de données. Les portages sont testés sur **les fichiers de test d'Android**
   (`android/src/test/resources/imports`). Evernote et le XML de Notally sont lus par le XML du JDK (pas de simple-xml sur le PC).
9. **Bibliothèque ajoutée au PC** : zip4j (celle d'Android, 200 Ko), seule façon de lire et d'écrire les ZIP protégés d'Android.
   jsoup et commonmark arrivent par `:shared`. Rien d'installé sur le laptop.

**Correction côté Android** (nécessaire, testée) : `DuplicateNotes` comparait les éléments d'une liste avec leur numéro d'ordre
brut ; une liste enregistrée 1, 2, 3 par le téléphone et 0, 1, 2 par le PC n'était pas reconnue comme la même (trouvé à l'essai réel :
une note en double sur 81 en restaurant sur le téléphone une sauvegarde du PC). Il compare maintenant le **rang** de chaque élément.

Risques et limites connus :

- **Restauration d'Android et pièces jointes** (constat, non corrigé, hors périmètre) : Android renomme toujours les fichiers des
  pièces jointes en restaurant. Un téléphone remis à neuf qui restaure sa sauvegarde puis se réappaire avec un PC qui a encore les
  notes : les notes sont égales (mêmes identités) mais chaque pièce jointe a deux noms, et la fusion sans base (04) garde les deux :
  **pièces jointes en double** dans ces notes. Le PC, lui, garde les noms. À traiter côté Android (garder le nom quand la note garde
  son identité) si ce scénario compte ; voir « Questions pour l'utilisateur ».
- Une note supprimée des deux côtés dont la trace a été purgée par la synchro revient, si on restaure une vieille sauvegarde, sous
  son identité d'origine (elle est redevenue inconnue) : c'est une note neuve pour les deux appareils, sans effet de bord.
- La sauvegarde « en quittant une note » réécrit toute la sauvegarde (Android n'ajoute que la note quittée) : simple et sûr, plus
  lourd avec beaucoup de pièces jointes (réglage désactivé par défaut, sauté si rien n'a changé).
- Le thème et l'accent d'une sauvegarde restaurée s'appliquent au PC (comme Android applique `appearance.json`).
- `MAX_BODY_CHAR_LENGTH` : le PC restaure un texte trop long en entier (Android le découpe en plusieurs notes liées).
- Le fichier Quillpad des tests d'Android a un ZIP retouché à la main (noms des médias incohérents) : ses pièces jointes ne sont
  importées ni par Android ni par le PC ; l'import des médias de Quillpad n'est donc couvert que par le code, pas par un vrai export.

### Android et PC : ce qui est repris ou non

| Android | PC |
| --- | --- |
| Sauvegarder maintenant, dossier, sauvegardes automatiques (fréquence, nombre gardé, en quittant une note), mot de passe | Repris, mêmes textes, mêmes clés de réglages (`autoBackupPeriodDays`, `maxBackups`, `backupOnSave`) ; dossier sous `desktopBackupsFolder` (un chemin du PC n'a pas de sens sur le téléphone, et inversement) |
| Restaurer une sauvegarde (ZIP, XML de Notally), mot de passe, « Vérifier les doublons » | Repris ; en plus une base nue (`NotallyDatabase`, ce que l'écran de plantage d'Android exporte) ; le mot de passe n'est demandé que si le ZIP est protégé |
| Imports Keep, Evernote, Quillpad, texte / Markdown, JSON | Repris (ligne « Importer des notes depuis une application externe »). **Sur Android, ce code existe mais n'a plus d'entrée dans l'écran des réglages de ce fork** (seuls ses tests l'appellent) : le PC l'offre parce que la fiche le demande |
| Export d'une note ou d'une sélection : TXT, MD, HTML, JSON, PDF | Repris sauf **PDF** (Android imprime le HTML avec la WebView du téléphone ; sur le PC l'export HTML s'imprime en PDF depuis un navigateur) |
| Notification d'échec d'une sauvegarde automatique, « pièces jointes manquantes » | Journal et texte sous la section ; les pièces jointes absentes (attendues de la synchro) sont comptées dans le journal |
| Export de la base brute, réimport après plantage (`ErrorActivity`) | Non (pas d'écran de plantage sur le PC) ; la base nue se restaure |

### Ce que la suite doit savoir

- **17 (rappels)** : une restauration ou un import ajoute des notes avec leurs rappels sans rien planifier ; à la 17 de replanifier
  après `BackupService.restore` / `import` (Android : `pinAndScheduleReminders` après `importBackup`). Les notifications d'échec des
  sauvegardes automatiques pourront passer par le même canal (`BackupService.activity.automaticFailure`).
- **18 (bout en bout)** : `scripts/backup-e2e.sh` (sans option : ne change rien sur le téléphone ; `--reset-phone` : tout l'aller-retour,
  puis le téléphone retrouve ses notes mais perd ses appairages). Les sauvegardes passent par adb, pas par le réseau.
- **19 (documentation)** : `documentation/docs/features/backups.mdx` et `import-other-apps.mdx` décrivent Android ; ajouter le PC
  (même format, dossier, mot de passe, restauration qui ajoute). `CLAUDE.md` et `AGENTS.md` ont déjà leur section.
- **Changement de la base d'Android** (version 16…) : `AndroidDatabase.SCHEMA` / `VERSION` / `IDENTITY_HASH`, colonnes de
  `insertNote` et de `toNote`, puis refaire les deux sauvegardes de référence (`NOTES_RECORD_FIXTURES=1`, Android puis PC).
- `FilePicker.chooseFolder` existe (kdialog, zenity, Swing) ; les faux dialogues des tests rendent `null` par défaut.
- Sans `LocalBackups` (tests des autres écrans), la section des sauvegardes et « Exporter… » sont cachés.

### Vérifications

Commandes (JBR, `export JAVA_HOME=~/android-studio/jbr`) :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm
  :desktop:check --continue` : Android **758 tests, 0 échec** (754 avant, +4), Roborazzi Android vert sans toucher à une référence ;
  `:shared` **201 tests sur la JVM et 201 sur Android** (inchangé) ; `:desktop` **647 tests** (597 avant, +50), un seul échec dans la
  suite complète, `MainModelTest > theNotesWithoutLabel` (test de la 09 sensible au moment où la liste arrive, de la même famille que
  `theTypeOfANewNoteFollowsTheTab` signalé par l'orchestrateur) : vert seul (19 / 19), puis **647 / 647 verts** à la relance de
  `ktfmtCheck :desktop:test :desktop:verifyRoborazziJvm :desktop:check` après les derniers changements (du PC seulement).
- `./gradlew :desktop:packageDebian` : le paquet se construit (zip4j, jsoup, commonmark dedans) ; l'app du paquet, lancée **sans
  l'installer**, sans fenêtre, sur des dossiers d'essai, avec sa JVM réduite : sauvegarde protégée, restauration, imports Evernote
  (XML du JDK), Keep et Markdown passent.

Tests ajoutés :

| Classe | Ce qui est vérifié |
| --- | --- |
| `backup/AndroidDatabaseTest` (7) | Les tables écrites sont celles de `android/schemas/…/15.json` (échoue si Android passe à une autre version) ; jeu d'essai écrit puis relu à l'identique ; forme des colonnes d'Android (étiquettes avec « / » et guillemets, tâches cochées en bas avec leur `order`) ; texte avec caractère NUL et demi-paires Unicode ; **ancienne base** de Notally (colonnes en moins, couleur par nom, rappel unique, note illisible comptée sans perdre les autres) ; base de la version 11 des tests d'Android ; ce qui n'est pas une base de Notes (texte, autre base, base chiffrée du téléphone) refusé |
| `backup/BackupArchiveTest` (5) | PC → sauvegarde → autre PC : mêmes notes sous les mêmes identités (masquées comprises), mêmes fichiers, mêmes étiquettes ; restaurée deux fois : rien de plus ; mot de passe (rien en clair dans le fichier, mauvais mot de passe refusé sans rien restaurer) ; noms d'Android dans le ZIP, aucune copie en clair laissée ; ce qui n'est pas une sauvegarde refusé |
| `backup/NotesRestoreTest` (4) | Note connue du PC → restaurée comme une autre note, avec ses propres fichiers ; note supprimée ici (trace présente) → nouvelle identité, la trace reste ; liens entre notes suivis (PC neuf, et copie liée à la copie) ; pièce jointe sans fichier ou au nom dangereux (`../../master.key`) écartée |
| `backup/AndroidBackupFixtureTest` (3) | **La sauvegarde faite par Android** (jeu complet : mise en forme, liste à sous-tâches cochées et repliées, archive, corbeille, masquées, image, fichier, enregistrement, rappels répétés, Unicode, note de 120 000 caractères, lien entre notes, étiquettes) restaurée en entier ; la sauvegarde que le PC en refait est celle que les tests d'Android restaurent |
| `backup/NotesImporterTest` (8) | Keep, Evernote, Quillpad sur **les fichiers des tests d'Android** ; réimport : rien de plus, aucun fichier en trop ; texte et Markdown (listes, mise en forme, dossier) ; JSON exporté par Notes puis réimporté (toutes les notes du jeu d'essai, masquées comprises) ; sauvegarde XML de Notally |
| `backup/NoteExportTest` (5) | TXT, Markdown (relu à l'identique), JSON (propriétés d'Android), HTML (texte échappé, image incluse), plusieurs notes dans un dossier |
| `backup/BackupServiceTest` (10) | Sauvegardes périodiques aux noms d'Android et rotation ; fichiers vides ou coupés jamais comptés ; base vide qui ne chasse pas les sauvegardes ; dossier disparu signalé ; « en quittant une note » (écrite quand quelque chose a changé) ; mot de passe et thème à la restauration ; base nue ; **mot de passe chiffré, `rw-------`, absent des réglages** ; réglages aux clés d'Android ; commandes `--control "backup …"` |
| `settings/BackupSettingsScreenTest` (6) | Souris et clavier, faux dialogues de fichiers : sauvegarder puis restaurer avec mot de passe (mauvais mot de passe, fichier invalide), sauvegardes automatiques (dossier, fréquence, nombre, effacer), imports (Keep, dossier de textes, mauvais fichier), « Exporter… » d'une sélection ; images `Settings_backups_light/dark` |
| `sync/SyncSynchronisationTest` (+2) | **Restauration sur un PC synchronisé** (vraie synchro, deux dossiers de données) : rien n'est supprimé ni doublé sur le téléphone, seules la note modifiée et la note supprimée depuis la sauvegarde reviennent ; **sauvegarde restaurée sur un PC neuf puis appairage** : mêmes notes des deux côtés, aucune pièce jointe en double |
| Android `utils/backup/DesktopBackupCompatibilityTest` (4) | **Android → PC → Android** : la sauvegarde refaite par le PC redonne le jeu de données note pour note, chaque note sous son identité ; restaurée à côté de ses notes avec la vérification des doublons : rien de plus (c'est le test de la correction de `DuplicateNotes`) ; sans la vérification : toutes les notes en double sous de nouvelles identités, aucune écrasée |

Les deux sauvegardes de référence sont commitées : `android/src/test/resources/backup/android-backup.zip` (faite par Android) et
`desktop/src/test/resources/backup/desktop-backup.zip` (faite par le PC à partir de la première).

**Essai réel, Pixel 7 (`$PIXEL7_SERIAL`, seul téléphone branché) ↔ app PC** (sans fenêtre, dossiers d'essai, `XDG_CONFIG_HOME` d'essai,
sauvegardes passées par adb, aucune capture d'écran) : `scripts/backup-e2e.sh --reset-phone`, 12 vérifications sur 12 :

1. Sauvegarde du téléphone (81 notes des essais précédents, 15 fichiers : images, enregistrements, notes masquées) restaurée sur un PC
   vide : 81 notes identiques, mêmes identités.
2. Sauvegarde refaite par le PC, restaurée sur le téléphone qui a encore ses notes, avec la vérification des doublons : 0 note ajoutée
   (1 avant la correction de `DuplicateNotes`).
3. Téléphone vidé (`pm clear`), sauvegarde du PC restaurée : 81 notes identiques, **mêmes identités**, images et enregistrements au
   même contenu (empreintes).
4. Jeu d'essai du PC (20 notes) sauvegardé avec mot de passe, restauré sur le téléphone vidé (mauvais mot de passe : rien ; bon : 20),
   resauvegardé par le téléphone avec un autre mot de passe, restauré sur un autre PC vide : 20 notes identiques, mêmes identités, 7
   fichiers au même contenu, étiquettes dans le même ordre.
5. Le téléphone retrouve ses 81 notes du début sous leurs identités (par sa propre sauvegarde). Il n'avait aucun appareil appairé
   avant l'essai. Notes y reste installée (debug du jour).

Problèmes rencontrés : la liste « 1, 2, 3 contre 0, 1, 2 » (corrigée dans Android, ci-dessus) ; le ZIP de Quillpad des tests d'Android
(noms incohérents) ; `*.sh` est ignoré par git : le script est ajouté de force, comme `sync-e2e.sh`. Aucun outil installé sur le
laptop. L'orchestrateur a committé le tableau pendant la sous-étape (`e76a9272`) : seule ma ligne est modifiée.

### Statut

`done`, commit « feat: sauvegardes de l'app desktop au format d'Android (restauration, sauvegardes automatiques, imports, exports) »
(celui qui contient ce fichier), non poussé.

## Questions pour l'utilisateur

Aucune question bloquante. Une question pour la suite (ne bloque pas la 17) :

1. **Pièces jointes en double après la restauration d'un téléphone remis à neuf** (voir « Risques ») : faut-il corriger la
   restauration d'Android pour qu'une note qui garde son identité garde aussi les noms de ses fichiers (ce que fait le PC) ? C'est un
   changement de `importZip` d'Android (hors du périmètre de la 15, qui ne devait pas toucher à la restauration d'Android sans
   nécessité). Sans correction : dans ce seul scénario (téléphone effacé, restauré depuis sa sauvegarde, puis réappairé avec un PC
   qui a gardé les notes), chaque image ou fichier apparaît deux fois dans sa note ; aucune note n'est perdue ni doublée.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail dans « Notes du sous-agent ») :

1. **Une restauration ajoute, elle ne remplace jamais** ; une note garde son identité seulement si le PC ne la connaît pas, sinon
   elle est restaurée comme une autre note. Où le changer : `NotesRestore` (`backup/BackupArchive.kt`).
2. **Les sauvegardes du PC contiennent les notes masquées**, sans demander le mot de passe de session (comme Android, dont la
   sauvegarde est une copie de la base) ; le mot de passe des sauvegardes est la protection du fichier. Les exports de notes, eux,
   ne portent que sur la sélection ou la note ouverte (une note masquée ne se sélectionne qu'une fois déverrouillée).
3. **Sauvegardes automatiques reprises sur le PC**, désactivées par défaut, aux noms de fichiers d'Android ; « en quittant une
   note » réécrit toute la sauvegarde.
4. **Imports depuis d'autres apps offerts sur le PC** alors que l'écran d'Android de ce fork ne les propose plus (le code y est
   encore). À retirer du PC (une ligne de `BackupSettingsSection`) ou à remettre dans Android, au choix.
5. **Pas d'export PDF sur le PC** (HTML à la place).
6. **Code commun limité au HTML et au Markdown** (`:shared`) ; le reste des imports et la sauvegarde sont portés dans `:desktop`.
7. **Correction d'Android** : la vérification des doublons compare le rang des éléments d'une liste, plus leur numéro brut.
8. **zip4j ajoutée à l'app PC** ; module `java.xml` ajouté à la JVM du paquet.

Mineurs :

9. Dossier des sauvegardes sous une clé propre au PC (`desktopBackupsFolder`), exportée avec les réglages ; date de la dernière
   sauvegarde automatique (`desktopBackupLastExecution`) gardée mais ni exportée ni réinitialisée.
10. Le thème et l'accent de la sauvegarde s'appliquent au PC à la restauration, comme sur Android.
11. Restauration : le mot de passe n'est demandé que pour un ZIP protégé (prérempli avec celui des sauvegardes) ; Android le
    demande toujours.
12. Étiquettes restaurées placées au-dessus de celles du PC, dans l'ordre de la sauvegarde ; le PC écrit ses étiquettes de façon
    qu'Android, qui les renumérote en restaurant, les montre dans le même ordre.
13. Listes écrites dans la base d'une sauvegarde avec les tâches cochées en bas (réglage fixe d'Android).
14. Valeur de réglage hors des bornes d'Android à l'import (`maxBackups` = 0…) : ignorée (Android la ramène dans les bornes).
15. Export de plusieurs notes : un fichier par note dans un dossier, « (1) », « (2) » pour les titres identiques ; noms des
    formats affichés tels quels (TXT, MD, HTML, JSON), comme Android.
16. Icônes des lignes de la section (Android n'en a pas toutes) : `Backup`, `Folder`, `Schedule`, `Repeat`, `History`, `Save`,
    `Lock`, `Unarchive`, `DriveFileMove`.
17. Commandes d'essai `--control "backup …"` (refusées sur les données de l'utilisateur) et, côté téléphone, `backup-export` /
    `backup-restore` du récepteur de debug.
18. Note de Google Keep sans date dans l'export : datée de l'import (Android lui donne une date de 1970).
