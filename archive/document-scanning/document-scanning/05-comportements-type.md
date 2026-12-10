# 05 Comportements par type

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 04. Statut : tableau de la spec.

## Objectif

Sur les deux apps, chaque comportement qui dépend du type d'une note traite `DOCUMENT` selon les décisions, avec des tests :

- widgets (D28) et conversion (D27) ;
- exports TXT, Markdown, HTML et JSON (partie texte de D29) ;
- doublons, rappels, notes masquées ;
- tout test sur le type qui reste après 04.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D27, D28, D29, D36, « Règles du chantier ».
3. Ce fichier, puis les « Notes du sous-agent » de [04](04-modele-bases.md) (liste de ce qui reste pour 05) et
   `docs/agent/documents-scan.md` (modèle des pages, API).
4. `docs/agent/desktop-sauvegardes.md` (exports du PC).
5. Android : `utils/backup/ExportExtensions.kt`, `presentation/viewmodel/ExportMimeType.kt`, `data/imports/DuplicateNotes.kt`,
   `data/imports/` (import JSON), `presentation/activity/note/PickNoteActivity.kt` et le fournisseur des widgets (`WidgetProvider`),
   les menus « Convertir » (à chercher). PC : `desktop/…/desktop/backup/NoteExport.kt`, `ExportDialog.kt`.

## Contexte utile

- Au 2026-11-21, environ 21 fichiers d'Android utilisent `Type.LIST` et environ 21 du PC et de `:shared` utilisent `NoteType.LIST`.
  Chercher `Type\.LIST|Type\.NOTE|NoteType\.` dans les trois modules et revoir chaque usage : ce que fait un document à cet endroit.
- **D29** : pour un document, les exports TXT, Markdown, HTML et JSON des deux apps contiennent le titre, le corps et le texte OCR des
  pages, avec le PDF du document à côté. Le PDF lui-même vient en 15 (Android) et en 18 (PC). Ici :
  - faire et tester la partie texte ;
  - laisser un point clair où le PDF s'ajoutera ;
  - pour le JSON exporté, vérifier ce que l'import JSON (`data/imports/`) en fait : le texte de la note ne se perd pas. Ce que deviennent
    les pages est au choix du sous-agent, à noter.
- **Export PDF des notes** : il existe déjà (`ExportMimeType.PDF`, tests `PdfExport*Test`). Pour un document, ce PDF sera celui du
  document (14, 15). En attendant, l'export ne doit pas produire un PDF faux : masquer l'option, ou autre choix, à noter.
- **D27** : aucune conversion entre note et document. Les menus « Convertir » ne proposent pas Document, et un document n'a pas de menu
  « Convertir ».
- **D28** : un widget ne propose jamais un document. Le choix de la note (`PickNoteActivity`) les écarte, et un widget existant ne peut
  pas pointer vers un document.
- **Doublons** (`DuplicateNotes`, détection à l'import) : définir quand deux documents sont des doublons (titre, corps, empreintes des
  pages…) et le tester.
- **Notes masquées et rappels** : un document suit les règles des notes, des deux côtés. Les requêtes sont faites par 04 ; ici, les
  chemins de l'interface. Les points qui ouvrent une note (notification de rappel, recherche, raccourcis) devront ouvrir l'éditeur de
  document (09 sur Android, 18 sur le PC) : les relever dans « Notes du sous-agent », sans écrire ces écrans.
- Si la logique des listes est touchée, la changer des deux côtés (`ListManager` et `editor/list/`). Un bug trouvé en route : d'abord un
  test rouge.

## Tâches

1. Revoir chaque usage du type dans les trois modules, et décider du comportement pour un document selon D27, D28, D29 et les règles des
   notes.
2. Widgets : aucun document proposé, test compris.
3. Conversion : aucune vers ni depuis un document, test compris.
4. Exports TXT, Markdown, HTML et JSON d'un document, des deux côtés : titre, corps, texte OCR, avec le point d'ajout du PDF. Tests des
   deux côtés.
5. Doublons, rappels, notes masquées : comportement et tests.
6. Mettre à jour `docs/agent/documents-scan.md` : ce que fait un document à chaque endroit, et les points d'ouverture pour 09 et 18.

## Hors périmètre

Le PDF du document et son export (14, 15, 18) ; les écrans des documents (08, 09, 17, 18) ; le modèle et les bases (04).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm`
  : vert.
- Nouveaux tests verts : widgets, conversion, exports texte d'un document (Android et PC), doublons.
- Il ne reste dans le code aucun usage du type dont le cas « document » n'a pas été décidé (liste dans « Notes du sous-agent »).

## Actions de l'utilisateur

Aucune.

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

**Fin** : statut `done`, commit `a9085607` (code, tests, documentation), sur `main`, non poussé. Commons inchangé.

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Vérifications** : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
:desktop:verifyRoborazziJvm :desktop:check --continue` : **vert** (BUILD SUCCESSFUL, 18 min) ; aucune image Roborazzi changée.
Pixel 7 et app PC non utilisés (rien de visible, tout est couvert par les tests).

**Statut proposé** : `done` — commentaire : « exports texte avec le texte des pages (commun), pas de PDF de note ni de
« Convertir » pour un document, widgets sans document, import JSON en note, doublons par les pages, copie indexée ».

**Fait** (référence à jour : `docs/agent/documents-scan.md`, « Comportements par type ») :

- **`:shared`** : `model/DocumentText.kt` : `textsByPage` (texte de chaque page du document, un PDF compte ses pages, lu dans les
  fichiers de texte), `DocumentExportText` (sections « --- Page 3 --- », « ## Page 3 », `<h3>Page 3</h3>`, clé JSON `pageTexts`),
  `importedFromJson` ; `model/PageDuplicates.kt` (clé des pages et comparaison des fichiers et des textes). Test : `DocumentTextTest`.
- **Exports (D29)** : Android `BaseNote.toTxt` / `toMarkdown` / `toHtml` / `toJson` prennent `pageTexts`, lus par
  `exportPlainTextFile` ; PC `NoteExport` (même texte), `BackupService.exportNote` / `exportNotes` (`pageTexts`). Point d'ajout du
  PDF à côté : Android `exportDocumentPdfBeside` (vide, appelé par `exportPlainTextFileFolder`), PC
  `NoteExport.exportToFolder(besideDocument = …)`.
- **Export PDF d'une note** : pas proposé dès qu'un document est en jeu (`ExportMimeType.offeredFor`) : feuille « Exporter » de
  l'éditeur, sous-menu « Exporter » de la sélection (visibilité mise à jour à chaque changement de la sélection).
- **Import JSON** (Android `toBaseNote`, PC `NotesImporter.jsonNote`) : un document revient en note, corps + texte des pages.
- **Conversion (D27)** : « Convertir » retiré du menu d'un document (Android `MoreNoteBottomSheet.actionGroups(…, type)`, PC
  `NoteEditorState.canConvert` dans `editorMenu`).
- **Widgets (D28)** : `ConfigureWidgetActivity` n'offre pas de document (`PickNoteActivity.canPick`, `documentsPickable`) ;
  `WidgetProvider.canShow` ; `updateWidget` traite un document comme une note disparue (`BaseNoteDao.getTypeOfNote`, nouvelle
  requête, pas de changement de schéma) ; `WidgetFactory` ne le montre pas. Les liens entre notes peuvent viser un document.
- **Doublons** : `DuplicateNotes` et `NoteDuplicates` comparent les pages (`PageDuplicates`).
- **Bug trouvé en route, test d'abord** : la copie d'un document (« Dupliquer », Android) n'était pas trouvée par le texte de ses
  pages avant le prochain démarrage (fichiers de texte copiés mais pas indexés). Test
  `DocumentBehavioursTest.the copy of a document is found by the text of its pages` : **rouge avant** (`expected:<[1, 2]> but
  was:<[1]>`), vert après `PageTexts.index(context, pages)` appelé par les deux `duplicateNotes`.
- **Rappels, notes masquées** : rien à changer ; tests ajoutés (Android `createNotification`, PC `reminderNotification`).
- Tests : `DocumentBehavioursTest` (Android, 8), `backup.DocumentExportTest` (PC, 4), `NoteEditorListTest.aDocumentIsNeverConverted…`,
  `ReminderListTest.theNotificationOfADocument…`, `DocumentTextTest` (`:shared`, 5).
- `AGENTS.md` (paragraphe « Documents ») et `docs/agent/documents-scan.md` mis à jour.

**Revue de chaque usage du type** (rien n'est resté sans décision ; détail dans la table de `documents-scan.md`) :

- Décidés et changés ici : exports (`ModelExtensions`, `ExportExtensions`, `NoteExport`), import JSON, `ExportBottomSheet` et
  sous-menu de la sélection, `MoreNoteBottomSheet`, `NoteEditor` / `NoteEditorState`, `PickNoteActivity`,
  `ConfigureWidgetActivity`, `WidgetProvider`, `WidgetFactory`, `DuplicateNotes`, `NoteDuplicates`, duplication.
- Décidés, inchangés : `RemindersUtils.createNotification` et `ReminderTexts` (comme une note) ; `CommonDao.importBackup`,
  `NotesImporter` Android, `DataSchemaMigrations`, `NoteSplitUtils` (découpage des corps trop longs pour `NOTE` seulement :
  un document ne se coupe jamais) ; importeurs Keep, Evernote, Quillpad, texte, XML (notes et listes seulement) ;
  `SharedModels`, `Type.valueOfOrDefault`, `createNoteUrl` / `getNoteTypeFromUrl` ; `NotesPreferences.overviewTab`,
  `AppSettings` (valeur `DOCUMENT` possible, pour 08 et 17) ; `NoteMerge` (04) ; `SyncSession` (06) ; `ImportExtensions`,
  `AndroidDatabase` (07) ; `shareNote` (15).
- Pour les écrans (comportement sûr de 04 gardé) : `NotesOverviewFragment`, `OverviewPageFragment`, `NotesViewModel`,
  `MainActivity`, `NotesFragment`, `BaseNoteVH` (08) ; `EditActivity`, `EditNoteActivity`, `NoteModel` (09) ; `NavigationMenu`,
  `ColumnHeader`, `MainScreen`, `MainModel`, `NoteCard`, `App.kt` (Ctrl+1/2), `SampleData` (17) ; `EditorPane`, `EditorDialogs`,
  `NoteEditor` (contenu) (18).

**Ce que la suite doit savoir** :

- **06** : rien de neuf ; un document exporté en JSON puis importé est une note (pas de pages à synchroniser).
- **07** : la restauration des documents devra décider du corps trop long (pas de découpage) ; les doublons d'un document
  restauré sont prêts (`PageDuplicates`) et testés avec des fichiers copiés sous d'autres noms. `PageTexts.refresh` (ou
  `PageTexts.index(context, pages)`) après une restauration.
- **08 et 17** : un document masqué n'apparaît dans aucun onglet de l'écran des notes masquées tant que l'onglet Documents n'existe
  pas (filtre par type) ; l'onglet doit l'y mettre.
- **09 et 18** : points qui ouvrent une note, listés dans `documents-scan.md` (« Points qui ouvrent une note »).
- **15 et 18** : le PDF à côté se branche sur `exportDocumentPdfBeside` (Android) et `besideDocument` (PC) ; un export vers un
  seul fichier n'a pas de dossier pour le PDF (à décider) ; remettre l'export PDF pour un document (`ExportMimeType.offeredFor`)
  quand il sera le PDF du document ; « Partager » d'un document.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Forme du texte des pages dans les exports** : après le corps, une section par page qui a un texte, titrée « Page N » (numéro
   dans le document, un PDF compte toutes ses pages ; pages sans texte sautées), mot « Page » non traduit, comme les autres
   marques des exports (« Attached Images »), pour que le fichier soit le même quelle que soit la langue. Où changer :
   `DocumentExportText` (`shared/…/model/DocumentText.kt`).
2. **JSON d'un document** : champ `pageTexts` (texte de chaque page, toutes les pages), pas les pages elles-mêmes (sans leurs
   fichiers, elles ne servent à rien). **Import d'un tel JSON** : une **note** dont le corps est le corps du document suivi du
   texte des pages, plutôt qu'un document sans pages. Ce n'est pas une conversion d'une note existante (D27) : c'est une nouvelle
   note. Où changer : `importedFromJson`.
3. **Export PDF d'une note** : l'option PDF est **masquée** dès qu'un document est en jeu (éditeur et sélection), plutôt que
   d'imprimer sa page de texte, en attendant le PDF du document (15). Où changer : `ExportMimeType.offeredFor`.
4. **Doublons de documents** : mêmes pages dans le même ordre, fichiers par leur contenu, texte de chaque page et état « OCR à
   refaire » compris ; détails des fichiers de texte (date, moteur, places des mots) ignorés. Où changer : `PageDuplicates`.
5. **Widget qui nommerait un document** (cas qui ne peut pas arriver par l'interface) : traité comme une note disparue (le widget
   propose d'en choisir une autre). Les **liens** entre notes peuvent, eux, viser un document (D28 ne parle que des widgets).
6. **« Partager » d'un document** : titre et corps seulement, jusqu'à 15 (le partage lira alors le PDF) ; pas de lecture de
   fichiers dans le fil de l'interface.

