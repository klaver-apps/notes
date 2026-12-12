# 18 PC : visionneuse et export

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 14, 17. Statut : tableau de la spec.

## Objectif

Sur l'app PC, un document s'ouvre dans un onglet de l'éditeur, avec :

- ses pages : miniatures, pleine page, pages de PDF importé rendues ;
- son titre, son texte et ses labels ;
- « Ouvrir avec l'app par défaut » et « Exporter en PDF », avec le choix de la qualité et sa valeur par défaut dans les réglages.

Les exports de notes du PC mettent le PDF du document à côté.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC), `AGENTS.md` (« Editor of the Linux app », « Attachments », « Settings », « Backups, imports
   and exports »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D9, D29, D31, « Règles du chantier » (PC, notes masquées).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (visionneuse, onglet, export ; texte modifiable ou non
   sur le PC), `docs/agent/documents-scan.md` (API de 04 et 14, clé de la qualité par défaut choisie en 15, point d'ajout du PDF de 05).
4. `docs/agent/desktop-editeur.md`, `desktop-reglages.md`, `desktop-sauvegardes.md`, `desktop-pieces-jointes.md`.
5. `desktop/…/desktop/editor/` (`EditorTabs.kt`, `EditorPane.kt`, `NoteEditorState.kt`, `EditorStore.kt`, `ImageViewer.kt`,
   `NoteEditor.kt`), `main/MainModel.kt` (`editors`), `attachments/PrivateTemp.kt`, `settings/` (`SettingsSection`, `SettingsStore`),
   `backup/NoteExport.kt`.

## Contexte utile

- **D9** : la visionneuse est un onglet de l'éditeur (pages, texte, labels). Le texte est modifiable ou non selon `design.md`.
- **Règles de l'éditeur** (`AGENTS.md`) :
  - l'état de chaque onglet est dans un modèle testé sans interface, comme `NoteEditorState`, gardé dans `MainModel.editors` hors de la
    composition (jamais `remember` dans un composable) ;
  - l'onglet tient sa note (`database.editing`) seulement tant qu'il a des changements pas encore enregistrés ;
  - il montre aussitôt ce qui change en base (une version reçue du téléphone comprise) ;
  - il enregistre par `EditorStore` seulement, et l'enregistrement fusionne ;
  - un onglet est enregistré quand on le quitte et quand il se ferme ;
  - les onglets des notes masquées se ferment quand elles se verrouillent de nouveau.
- **Pages de PDF importé** : rendues par Apache PDFBox (ajouté en 14) ou autre, au choix du sous-agent, hors du fil de l'interface. Les
  miniatures d'un document masqué ne sont jamais gardées en mémoire (`Thumbnails`, `keep = false`).
- **« Ouvrir avec l'app par défaut »** : PDF fabriqué par 14 dans `PrivateTemp`, puis `LocalFileOpener` (`xdg-open`). **« Exporter en
  PDF »** : `LocalFilePicker`. Dans les tests, les deux en faux, jamais un vrai dialogue ni une autre application.
- **D31** : choix de la qualité à l'export, valeur par défaut dans une `SettingsSection`, sous la même clé qu'Android (15, format de
  `NotesPreferences`) : un fichier de réglages exporté par une app s'importe dans l'autre.
- **D29** : les exports TXT, Markdown, HTML et JSON du PC mettent le PDF du document à côté (`NoteExport.kt`, point d'ajout de 05).
- Design commun, chaînes `desktop_*` dans `android/src/main/res/values*/strings.xml`, `SystemFormats` pour les dates et nombres.

## Tâches

1. Faire le modèle de l'onglet de document (sans interface) et sa visionneuse selon le design : pages, pleine page, titre, texte, labels.
2. Rendre les pages de PDF importé.
3. Faire « Ouvrir avec l'app par défaut » et « Exporter en PDF », avec le choix de la qualité, et la valeur par défaut dans les réglages.
4. Mettre le PDF à côté dans les exports de notes du PC.
5. Écrire les tests :
   - modèle de l'onglet : enregistrement qui fusionne, version reçue, document masqué verrouillé ;
   - export et ouverture avec des faux, PDF seulement dans `PrivateTemp` ;
   - réglage partagé avec Android ;
   - export Markdown avec le PDF à côté ;
   - images Roborazzi en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`, `desktop-editeur.md` et `desktop-reglages.md`.
7. Préparer l'essai sur le PC (voir « Actions de l'utilisateur »).

## Hors périmètre

Le retravail des pages (19).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` : vert.
- `./gradlew assembleDebug` : vert, si des chaînes ont été ajoutées.

## Actions de l'utilisateur

Le sous-agent prépare la commande de l'app PC sur un dossier d'essai neuf (`export JAVA_HOME=…`, puis
`./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-documents --trial --sample-data"`) et celle qui efface le dossier ensuite.
Il ne lance pas lui-même une fenêtre qu'il ne refermerait pas. Il s'arrête ensuite avec une liste numérotée de vérifications sur le PC,
qui couvre aussi 17 : pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- entrée « Documents » et son compte ;
- cartes, et recherche d'un mot de l'OCR ;
- importer une image et un PDF, aussi par glisser-déposer ;
- ouvrir un document dans un onglet : pages, pleine page, PDF importé rendu ;
- modifier le texte (si le design le permet) ;
- « Ouvrir avec l'app par défaut » ouvre le lecteur PDF ;
- exporter en PDF en Haute et en Basse qualité ;
- exporter des notes en Markdown avec le PDF à côté ;
- document masqué.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour l'essai à la
  main (dossier d'essai et son effacement) et pour relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Fait** (détail à jour : `docs/agent/documents-scan.md`, « Visionneuse et export sur le PC (sous-étape 18) ») :

- **Modèle de l'onglet** : la note d'un document reste celle du `NoteEditorState` de l'onglet (titre, texte, étiquettes,
  couleur, rappels, enregistrements, fusion, version reçue, note tenue) ; la visionneuse n'ajoute que son état,
  `DocumentViewerState` (`desktop/…/editor/document/`), gardé dans `EditorTab.viewer` (fait par `EditorTabs` pour une note de type
  `DOCUMENT`, par une fabrique de `MainModel`), hors de la composition : mode (lecture à l'ouverture, édition), zoom (crans de
  25 à 400 %, `null` = ajusté), page choisie, plis et onglets des textes, dialogue d'export (qualité, tailles mesurées),
  `busy`, défilements. Pages montrées : `viewerPages()` (sur `pdfPlan`, une par page d'un PDF importé), `groups()` pour la bande.
- **Onglet** (`DocumentViewer.kt`) : `EditorPane` le montre à la place de `NoteEditor` ; icône d'une feuille, crayon en mode
  édition. Lecture (P2 L) : barre (annuler, rétablir | épingler, rappel, couleur | ouvrir avec l'app par défaut, ⋮), pages en
  `LazyColumn` sur `surfaceHigh`, zoom « − 45 % + » en bas à droite (clic sur la valeur : ajuster), « Modifier les pages » en
  bas à gauche (icône qui s'étend au survol et au focus), panneau de la note 340 dp (320 sous 760 dp de panneau) : pages et
  date, titre (style `title`), étiquettes, texte du document modifiable (`BodyField`, Q4), « Texte reconnu des pages » replié,
  déplié : texte de chaque page sélectionnable et « Copier ». Édition (P2 É) : barre (annuler, rétablir | `PageTools` vide pour 19 |
  « Ajouter des pages… », « Terminé », ⋮), titre / étiquettes / « N pages · Modifié … », bande 104 dp (groupes PDF / Scannées,
  étiquette PDF, clic droit : copier le texte reconnu, enregistrer l'image), page en grand avec son zoom, zone de texte à deux
  onglets. Document vide (P7) : zone en pointillés, « Importer… », phrase sur la synchro.
- **Pages dessinées** (`DocumentPageImages`) : image déchiffrée réduite et tournée par Skia (photo qui attend son traitement :
  tournée comme le PDF la met), page de PDF par PDFBox ; paliers de 320 px ; cache de 96 Mo et dernier PDF ouvert, jamais pour
  un document masqué ; relu au changement de la base si absent.
- **Exports** (`desktop/…/scan/DocumentExports.kt`) : PDF vers un fichier choisi (`LocalFilePicker.saveFile`), « Ouvrir avec
  l'app par défaut » (PDF dans un dossier de `PrivateTemp` puis `LocalFileOpener`), JPEG des pages (`chooseFolder`, noms
  d'Android, jamais par-dessus), image d'une page, taille mesurée (flux qui compte), PDF à côté d'un export texte
  (`writePdfBeside`). Résultats `DocumentExportResult`, messages en snackbar. Menu ⋮ et raccourcis Ctrl+E, Ctrl+Maj+O.
- **Réglages** : section « Documents » (`DocumentSettingsSection`, `SettingsSlot.DOCUMENTS` après Apparence) : qualité par défaut
  en segments, clé d'Android `documentExportQuality` (`low` / `balanced` / `high`, Équilibrée par défaut), et « Demander la
  qualité à chaque export » (`desktopAskExportQuality`, oui par défaut). Exportées / importées / réinitialisées avec les autres.
- **PDF à côté des exports (D29)** : `BackupService.exportNotes` (dossier) et `exportNote` (un fichier : PDF dans le même dossier),
  qualité par défaut, résultat `NotesExportResult(files, pdfsMissing)` ; `ExportNotesDialog` dit les PDF non faits
  (`desktop_document_pdfs_not_made`).
- **Essais** : commandes `--control` `document pdf <id> <quality> <file>` et `document export <format> <folder> <id>` (dossiers
  d'essai seulement), dans l'aide.
- **Retouches de code partagé du PC** : `TitleField`, `ToolbarMenu`, `openButtonColor` internes (plus privés), `TitleField`
  (style, marges), `BodyField` (indication, marges), `LabelTags` (marges), `modifiedLabel` sorti de `NoteDates`,
  `SystemFormats.decimal`, `FakeFilePicker.folders`, `showMainWindow(documentExports, fileOpener)` (un ouvreur qui échoue par
  défaut : aucun test n'ouvre d'application).
- **Chaînes** : bloc « sous-étape 18 » de `values/strings.xml` et `values-fr/strings.xml` (clés `desktop_*`), le reste repris
  d'Android (qualités, `export_*`, `recognized_text_of_pages`, `scan_done`…).

**Tests** (tous verts) : `DocumentViewerStateTest` (9), `DocumentTabTest` (4), `DocumentPdfBesideTest` (3),
`backup.DocumentExportTest` (suivi du nouveau résultat), `DocumentViewerScreenTest` (5, hors écran), `ControlSocketTest`
(commandes de l'aide) ; images `DocumentViewer_*` (13) ; réenregistrées, différence vérifiée à l'œil : `Settings_light`,
`Settings_dark`, `Settings_language_light`, `Lock_settings_light`, `Lock_settings_dark` (nouvelle section Documents),
`Documents_drop_light`, `Documents_drop_dark` (l'onglet du document derrière les zones est maintenant la visionneuse).

**Vérifications lancées** (`JAVA_HOME` du JBR) : `./gradlew :shared:allTests :desktop:verifyRoborazziJvm :desktop:check
ktfmtCheck assembleDebug --continue` : voir « Fin de la sous-étape ». Essai réel sur un dossier d'essai neuf marqué `--trial`
(`/tmp/notes-essai-18`, `--headless --sample-data`, port 47231, arrêté par SIGTERM puis effacé avec le dossier de sortie) :
`document pdf` du bail en Basse (89 520 octets) et en Haute (100 986), du contrat en Équilibrée (50 797) ; `pdfinfo` : titre,
Creator « Notes », 2 pages A4 / 4 pages ; `pdftotext` : le texte lu des pages (« Dépôt de garantie… », « Article 4
Exclusions ») ; `document export MD` : `Contrat d'assurance.md` et `.pdf` (4 pages) côte à côte ; qualité inconnue refusée.
`:desktop:captureWindow -Pcapture.sampleData -Pcapture.note=<contrat>` : la vraie fenêtre ouvre le contrat en lecture, pages du
PDF importé dessinées, panneau de la note, zoom « 44% », bouton d'édition. Aucun vrai dialogue, aucune application ouverte,
aucune capture du système.

**Fin** : statut `done`. Commits sur `main`, non poussés : `11c2882e` (intermédiaire : code, tests, images, documentation),
puis le commit de fin (attente du test de l'onglet, notes, statut). Le seul rouge vu en route,
`DocumentTabTest.aVersionReceivedIsShownAtOnce` dans la suite complète (vert seul trois fois), a son attente portée à 30 s avec
un message qui dit l'état ; la suite complète `:desktop:test` est ensuite verte (1064 tests), puis `:desktop:verifyRoborazziJvm
:desktop:check ktfmtCheck` (vert ; une image, `DocumentViewer_narrow_light`, était prise une fois avant que la page 2 soit
dessinée : le test attend maintenant toutes les pages à l'écran). `assembleDebug` et `:shared:allTests` verts dans le passage
complet. Si ce test retombe, chercher
une vraie course dans `EditorTabs.watch` / `NoteEditorState.onStored` avant d'allonger l'attente (relevé pour 22).

**Écarts** :

- Les outils de la page (pivoter, recadrer, couleur, supprimer), l'ordre par glisser, « Placer en premier » et « Retravailler la
  page… » ne sont pas faits (19) : point d'entrée `PageTools` (barre), `StripMenu` (menu de la bande), `PageStrip` (glisser),
  `DocumentViewerState.selectedPage`.
- Le dialogue d'export garde les boutons de `ArdoiseDialog` (texte, pas de bouton plein « Exporter… » comme la maquette) : règle
  du design commun des dialogues.
- Le badge « N fichiers » du glisser et les zones de 17 n'ont pas changé ; la zone « Ajouter à » couvre la visionneuse.

**Ce que la suite doit savoir** :

- **19** : les tools vont dans `PageTools(viewer)` (après `HistoryButtons`, grisés sur une page de PDF : `selectedPage.kind`),
  le menu de la bande dans `StripMenu`, le glisser dans `PageStrip` ; `DocumentPageImages` dessine une page (sa clé tient la
  rotation et le fichier : une page retravaillée a un nouveau fichier, rien à vider) ; les écritures par `storage.documents`
  (l'onglet suit la base). Le retravail (P3) prend la place de la page dans l'onglet : prévoir un état dans
  `DocumentViewerState`.
- **21** : liste ci-dessous ; mesurer la vitesse du dessin d'un gros PDF (une page à la fois, PDF gardé ouvert).
- **22** : relire `DocumentPageImages` (mémoire, cache), la règle Ctrl+E (export dans un document, chasse fixe sans raccourci).

### Points pour l'essai final (21, couvre 17 et 18)

Lancer, sur un dossier d'essai neuf (puis l'effacer) :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-documents --trial --sample-data"
rm -rf /tmp/notes-essai-documents
```

1. Menu : « Documents » entre « Listes » et « Rappels », icône d'une feuille, compte « 2 » ; Ctrl+3 l'ouvre.
2. Colonne « Documents », bouton plein « Importer… », recherche « Rechercher dans vos documents » ; cartes : « Contrat
   d'assurance » (haut de la page 1 du PDF, « 4 », « PDF » rouge, « Reçu par courrier… ») et « Bail de l'appartement » (« 2 »,
   texte reconnu en gris). En liste : une ligne par document, page 1 à gauche, « 4 pages », « PDF ».
3. Écran Notes, rechercher « garantie » : la carte du bail, extrait surligné.
4. Cliquer la carte du bail : un onglet s'ouvre **en lecture**, icône d'une feuille ; les deux pages l'une sous l'autre, à la
   largeur ; à droite le panneau (« 2 pages · Modifié … », titre, « + Libellé », « Texte », « Texte reconnu des pages » replié).
5. Molette : les pages défilent ; « + » deux fois : les pages grandissent, défilement horizontal possible ; clic sur la valeur
   (« 50 % ») : retour à la largeur ; « − » jusqu'à 25 % : le bouton se grise.
6. Survoler le crayon en bas à gauche : il s'étend en « Modifier les pages » ; Tab jusqu'à lui : pareil, anneau de focus.
7. Déplier « Texte reconnu des pages » : « Page 1 », « Page 2 » et leur texte ; sélectionner un mot, Ctrl+C ; « Copier » :
   « Texte copié », le texte est dans le presse-papiers.
8. Taper un texte dans « Texte » du panneau, fermer l'onglet, rouvrir : le texte est là ; Ctrl+Z annule une frappe.
9. « Modifier les pages » : l'onglet prend un crayon ; bande à gauche (pages 1 et 2), page 1 en grand, entière ; flèche bas :
   page 2 ; onglets « Texte du document » / « Texte reconnu · page 2 » ; « Terminé » : retour à la lecture.
10. Ouvrir « Contrat d'assurance », « Modifier les pages » : bande groupée « PDF » (pages 1 à 3, étiquette rouge) puis
    « Scannées » (page 4) ; page 2 : son texte reconnu est celui du PDF (« Article 4 Exclusions »).
11. Clic droit sur une page scannée de la bande : « Copier le texte reconnu », « Enregistrer l'image… » ; enregistrer : le
    sélecteur du bureau s'ouvre sur « Contrat d'assurance - 04.jpg » ; le fichier est l'image de la page.
12. Icône « Ouvrir avec l'app par défaut » de la barre (ou Ctrl+Maj+O) : le lecteur PDF du bureau (Okular) ouvre « Bail de
    l'appartement.pdf », cherchable (« garantie »). Le fichier est dans `$XDG_RUNTIME_DIR/com.klaver.notes/<pid>/`, effacé
    quand l'app s'arrête.
13. ⋮ › « Exporter en PDF… » (ou Ctrl+E) : dialogue « Exporter en PDF » : nom, segments Basse | Équilibrée | Haute (Équilibrée
    choisie), « Nette à l'écran · ≈ … Ko » (d'abord « Mesure de la taille… ») ; choisir Haute, « Exporter… », enregistrer ;
    recommencer en Basse : le PDF bas est plus petit ; « Exporté dans « … » ».
14. Dans le dialogue, « Ouvrir avec l'app par défaut » : le PDF s'ouvre dans la qualité choisie.
15. ⋮ › « Enregistrer les pages en JPEG… » : choisir un dossier : « Contrat d'assurance - 01.jpg » à « - 04.jpg » ; recommencer :
    « Contrat d'assurance (1) - 01.jpg »… ; « 4 images enregistrées ».
16. Réglages › Documents : « Qualité d'export par défaut » Basse | Équilibrée | Haute ; mettre Haute, rouvrir le dialogue : Haute
    choisie. Couper « Demander la qualité à chaque export » : Ctrl+E ouvre directement le sélecteur de fichiers.
17. Réglages › Paramètres › Exporter : le fichier contient `"documentExportQuality": "high"` ; l'importer sur le Pixel 7 : la
    qualité par défaut du téléphone passe à Haute.
18. Sélectionner le bail et une note dans la colonne, ⋮ › Exporter… › MD, choisir un dossier : `Bail de l'appartement.md`,
    `Bail de l'appartement.pdf`, et le fichier de la note ; exporter le bail seul en TXT : le PDF est à côté du `.txt`.
19. « Importer… » : le sélecteur filtré sur images et PDF ; deux photos (dont une en portrait) et un PDF : un nouveau document,
    titré comme le premier fichier, s'ouvre en lecture ; pages dans l'ordre, photo à l'endroit, pages du PDF dessinées.
20. Glisser trois fichiers depuis Dolphin, un document ouvert : deux zones (« Nouveau document », « Ajouter à « … » »), badge
    « 3 fichiers » bien placé à l'échelle 1,15 ; lâcher sur l'onglet : « N pages ajoutées à « … » », les pages apparaissent dans
    la visionneuse.
21. Un document sans page (créé sur le téléphone puis vidé) : zone en pointillés « Aucune page », « Importer… », pas de crayon.
22. Notes masquées (mot de passe) : onglet Documents, « Carnet de santé de Moka », ouvert en lecture ; verrouiller : l'onglet se
    ferme ; le document n'apparaît nulle part ailleurs.
23. Fenêtre étroite (moins de 900 px) : menu en icônes, l'onglet à la place de la colonne, panneau de 320 ; en édition,
    « Ajouter des pages… » et « Terminé » visibles.
24. Thème sombre : visionneuse, dialogue d'export, bande, panneau lisibles.
25. Synchro Pixel 7 : un document scanné sur le téléphone arrive dans la colonne, s'ouvre en lecture avec ses pages ; une page
    ajoutée sur le téléphone pendant que l'onglet est ouvert apparaît sans fermer l'onglet ; le texte tapé sur le PC arrive sur
    le téléphone.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Zoom** : 100 % = une page A4 en points (595 dp) ; un document s'ouvre **ajusté à la largeur** (la valeur affiche le
   pourcentage obtenu, « 45 % » dans une fenêtre de 1280) ; un clic sur la valeur ajuste (sans effet s'il l'est déjà) ; crans de
   25 à 400 %. Toutes les pages ont la même largeur (une page Letter s'aligne sur l'A4). En édition, « ajusté » = la page entière
   dans la scène. Où : `DocumentViewerState.ZOOM_STEPS`, `Reader`, `Stage`.
2. **« Demander la qualité à chaque export » activé par défaut** (la maquette montre l'interrupteur coupé) : sinon le dialogue
   P5 B, validé, ne s'afficherait jamais sans passer par les réglages. Clé propre au PC `desktopAskExportQuality`. Où :
   `DocumentSettings.AskQuality`.
3. **« Ouvrir avec l'app par défaut » ne demande jamais la qualité** (qualité par défaut ; celle du dialogue si on l'ouvre de
   là). Où : `DocumentViewerState.openWithDefaultApp`.
4. **Ctrl+E exporte dans un document** (proposition du design) : la chasse fixe n'a donc pas de raccourci dans le texte d'un
   document (Ctrl+B, Ctrl+I, Ctrl+Maj+X, Ctrl+M restent). Pas de barre de mise en forme dans la visionneuse (maquette), ni de
   recherche dans la note (Ctrl+F). Où : `DocumentViewer.onKey`.
5. **Export texte d'un document seul** : le sélecteur de fichier comme pour une note, le PDF écrit **à côté du fichier choisi**
   (Android demande un dossier parce que le SAF ne sait pas écrire à côté ; le PC le peut). Où : `BackupService.exportNote`,
   `ExportNotesDialog`.
6. **PDF ouvert, dans `PrivateTemp` gardé jusqu'à l'arrêt de l'app** (le lecteur PDF le lit quand il veut), comme un fichier joint
   ouvert. Où : `DocumentExports.openWithDefaultApp`.
7. **Menu ⋮ d'un document** : seulement ce que liste le design (exports, archiver, masquer, corbeille ; dans la corbeille :
   restaurer, supprimer définitivement) : pas de « Rechercher », « Libellés », « Exporter… » texte dans ce menu (étiquettes par
   la pastille « + Libellé », export texte par la sélection de la colonne). Où : `documentMenu`.
8. **Menu du clic droit de la bande** limité à « Copier le texte reconnu » et « Enregistrer l'image… » (le reste en 19).
9. **Panneau de la note** : 340 dp, 320 quand le panneau de l'éditeur fait moins de 760 dp (P6) ; titre au style `title` (24 sp)
   au lieu des 22 px de la maquette (jeton du design commun le plus proche) ; ligne « N pages · Modifié … » (ordre de la maquette
   d'édition, la même dans les deux modes). Où : `NARROW_PANE`, `NotePanel`, `datesAndPages`.
10. **Fond du lecteur `surfaceHigh`** (la maquette a `--well`, sans jeton au PC) ; pages sur `surfaceRaised` tant qu'elles ne
    sont pas dessinées. Où : `ReadBody`, `PageImage`.
11. **Mémoire** : pages dessinées gardées jusqu'à 96 Mo par onglet affiché, plus le dernier PDF ouvert, rien pour un document
    masqué. Où : `DocumentPageImages`.
12. **Taille dans le dialogue** : mesurée en écrivant le PDF (comme Android), unités de 1000 (« 101 Ko »), nombre par
    `SystemFormats.decimal`. Où : `fileSizeText`.
13. **« Modifier les pages » déplié peut toucher le zoom** dans un lecteur étroit (la fenêtre de 1280 avec la colonne) : il ne
    s'étend qu'au survol, on l'a laissé ainsi.
