# Éditeur (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/editor/`. **Panneau** (nouveau design, sous-étape 06) : `EditorPane` (barre des
onglets `ArdoiseTabBar` : un onglet par note ouverte, icône du type, titre ou première ligne, « × » qui le ferme, l'onglet affiché à
la couleur de sa note, un onglet inactif aussi, plus foncée (`ArdoiseTab(colored)`, `inactiveTabColor` : mêlée à `ink` en clair,
à `surfaceTabs` en sombre ; titre en `ink`, contraste ≥ 4,5:1 sur toute la palette, P11 de 21c, `EditorTabColorTest`, images
`Editor_tabs_*`) ; quand ils dépassent, la barre défile : molette verticale, glissement horizontal du pavé tactile, l'onglet
affiché vient en vue ; un fondu vers `surfaceTabs` au bord dit qu'il y a des onglets cachés de ce côté, `TAB_BAR_FADE_START_TAG` /
`_END_TAG`. Sous X11 (XWayland, le choix par défaut), le glissement horizontal arrive en boutons X 6 et 7, qu'AWT donne comme des
boutons 4 et 5 pressés (« retour » / « avancer » pour Compose, jamais une molette) : la barre les prend pour un pas, P7 de 21c ;
tests `EditorTabBarScrollTest`, avec de vrais événements AWT), puis `NoteEditor(model, tab)` (l'onglet affiché, `MainModel.editors`) : barre d'outils en haut (annuler,
rétablir | gras, italique, barré, chasse fixe, lien pour une note — puis épingler (deux icônes comme Android : `NotesIcons.Pin`, puis
`NotesIcons.Unpin` une fois épinglée, pas un bouton à deux états), « Rappel… », « Modifier la couleur » (rangée des
couleurs sous la barre, `ColorRow` : un `FlowRow` qui passe à la ligne dans un panneau étroit, pas de défilement horizontal, que la
souris ne sait pas faire défiler), « Joindre… » (images, fichier, enregistrement, « Lier une note »), menu ⋮ (rechercher, effacer la mise en
forme, libellés, convertir, exporter, archiver, masquer, supprimer, actions des listes)) ; puis le document centré (640 dp au plus) :
images, dates (« Modifié … · Créé … » : relue après une minute puis à chaque minuit, `rememberNow`, pour que « à l'instant » ne reste pas), titre, fichiers, progression d'une liste, rappel et étiquettes (clic : dialogue des
étiquettes ; « + Libellé » en pointillés), texte ou liste, enregistrements. **Progression d'une liste** : une fois celle du document sortie de la vue par le haut, elle passe
dans la barre d'outils après annuler / rétablir : nom de la liste (la moitié de la place au plus), barre, « 3/8 »
(`CompactProgress`, fondu, comme `updateCompactHeader` d'Android ; `EditorPositions.isAbove`) ; jamais les deux à la fois,
celle du document étant alors sortie (Android, où la barre prend la progression dès que le titre est sorti, efface celle sous
le titre : `fadeListProgress`). Les boutons qui ouvrent un popup
(« Modifier la couleur », « Joindre… », ⋮, « Rappel… », lien) n'ont pas l'accent d'un style allumé : popup ouvert, fond discret
de la couleur de la note éclaircie (`openButtonColor` ; teinte du survol sur une note presque blanche), `ArdoiseToolButton(open,
openColor)`, clé de test `ToolButtonOpenKey`. **Barre de défilement** à droite du panneau (`ArdoiseVerticalScrollbar`, tag `EDITOR_SCROLLBAR_TAG`, à
la couleur de la note), seulement quand la note dépasse. Tout le panneau a la couleur de la note (`surface` sans
couleur). Les boutons de mise en forme agissent sur la sélection, ou sans sélection sur le mot du curseur ; plus de « Aa », de
barre du bas ni de « Retour » : fermer, c'est le « × » de l'onglet (ou Ctrl+W, ou son clic du milieu). Le titre du document a le style
Ardoise `documentTitle` (30 sp, interligne 36, graisse 700, de la maquette ; `TextAppearance.Ardoise.DocumentTitle` de Commons), pour une note
et une liste, et passe à la ligne dans un panneau étroit (sous-étape 11). La recherche dans la note (Ctrl+F) prend la place de
la barre d'outils. L'état et les règles sont dans `NoteEditorState` (testé sans interface), la
mise en forme dans `RichText.kt` (une `StyleRun` par style, comme les spans d'Android), l'accès à la base dans `EditorStore`. Les
listes ont leur éditeur dans `editor/list/` (voir [desktop-editeur-listes.md](desktop-editeur-listes.md)).

**Onglet d'un document** (sous-étape 18 de `archive/document-scanning`) : `EditorPane` montre la visionneuse
(`editor/document/DocumentViewer.kt`) à la place de `NoteEditor` quand l'onglet a un `EditorTab.viewer` (fait par `EditorTabs`
pour une note de type `DOCUMENT`) ; l'onglet a l'icône d'une feuille, celle d'un crayon en mode édition. Toujours ouvert en mode
lecture (pages, zoom, « Modifier les pages », panneau de la note), puis mode édition (bande des pages, page en grand, texte en
deux onglets) ; titre, texte, étiquettes, couleur, rappels restent ceux du `NoteEditorState` de l'onglet (mêmes règles
d'enregistrement et de synchro). Menu ⋮ : exporter en PDF (Ctrl+Maj+E ; Ctrl+E est la chasse fixe du texte, comme dans une note), pages en JPEG, ouvrir avec l'app par défaut (Ctrl+Maj+O),
archiver, masquer, corbeille. Détail : [documents-scan](documents-scan.md), « Visionneuse et export sur le PC ».
Retravail des pages (sous-étape 19) : outils de la page dans la barre du mode édition (pivoter, Ctrl+Maj+← / →,
« Retravailler la page… », Entrée, couleur, supprimer, Suppr), menu du clic droit de la bande, ordre par glisser (Alt+↑ / ↓),
« Retravailler la page » (P3 A) dans l'onglet à la place de la bande et de la page (`PageReworkView`, `PageReworkState`) ; les
touches de la page (Entrée, Suppr) n'agissent que l'onglet ou la bande ayant le focus, jamais dans le titre ou le texte, et le
retravail ouvert garde les siennes (flèches, Échap, Entrée). Détail : [documents-scan](documents-scan.md), « Retravail des pages
sur le PC ».

**Onglets** (`EditorTabs`, nouveau design, sous-étape 03) : plusieurs notes restent ouvertes, une par onglet (`EditorTab` : `key`,
`state`, `noteId`, `note`). Le `NoteEditorState` de chaque onglet vit **hors de la composition**, dans `MainModel.editors`, tant que
l'onglet est ouvert : affiché ou non, il enregistre et suit sa note en base. `tabs`, `active`, `activeNoteId` (`StateFlow`) ; `open`
(une note n'est ouverte qu'une fois : son onglet est activé), `openNew`, `activate`, `activateNext` / `activatePrevious`, `close`
(l'onglet affiché juste avant revient), `closeAll`, `closeHidden`, `saveAll`. L'éditeur de l'onglet actif est à droite de la liste des notes (sous-étape 04 du nouveau
design, cadre dans `App.kt`), ou à sa place dans une fenêtre étroite ; le « × » de son onglet, son clic du milieu et Ctrl+W le ferment, `MainModel.back`
(Alt+←) ne touche plus aux onglets ; un écran à la place de la liste et de l'éditeur (réglages, appareils, étiquettes)
enregistre l'onglet aussitôt (`saveAll`) et le garde. **Onglets rouverts** : les notes
des onglets (dans l'ordre) et celle de l'onglet affiché sont gardées dans les réglages (`AppSettings.OpenTabs` / `ActiveTab`,
à chaque changement et à la fermeture de la fenêtre, `MainModel.rememberTabs`) ; la fenêtre rouverte (barre système, app
relancée) les rouvre (`MainModel.reopenTabs`), sans donner le focus au texte. Jamais une note masquée (le fichier des réglages
n'est pas chiffré), ni une note neuve vide ; une note neuve créée par le dernier enregistrement de son onglet
(`EditorEvent.Created` de `finalSave`) est gardée ; une note supprimée depuis est laissée de côté ; une note ouverte avant
(`--open-note`, rappel) reste affichée. Ne jamais recréer un
`NoteEditorState` dans un composable (`remember`) : il se fermerait au changement d'onglet. Le **défilement** de la note vit aussi dans
l'onglet (`EditorTab.scroll`) : un onglet ré-affiché (clic, Ctrl+Tab, liste remise devant dans une fenêtre étroite) revient où il
était. Le focus rendu à son texte ne ramène pas le curseur à l'écran : `KeepInView` ne suit le curseur que s'il bouge ou que le
texte change, et `Modifier.holdInView` retient les demandes « bring into view » (champ qui prend le focus) jusqu'à la prochaine
touche ou au prochain clic dans l'éditeur (`EditorScrollTest`).

```bash
# Fenêtre ouverte sur une note du jeu d'essai (la première : 5a3b1e00000000000000000000000001)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --no-sync --open-note 5a3b1e00000000000000000000000001"
# Capture de la vraie fenêtre sur cette note (base de capture vide la première fois : rm -r desktop/build/tmp/capture-data)
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=5a3b1e00000000000000000000000001 -Pcapture.theme=dark
# Tests de l'éditeur (logique, base réelle, souris et clavier, images Editor_* en français, clair et sombre ; onglets :
# Editor_tabs_*, menus de la barre d'outils : Editor_menu_dark, Editor_attach_light). Les tests ferment un onglet par
# closeShownTab() (EditorTesting.kt)
./gradlew :desktop:test --tests '*editor*'
# Onglets : modèle sans interface (EditorTabsTest), fenêtre (EditorTabsScreenTest), synchro (aNoteInATabNotShown…)
./gradlew :desktop:test --tests '*EditorTabs*' --tests '*SyncSynchronisationTest.aNote*'
# Flèches tapées (titre, texte, élément ; annuler, chasse fixe, collage), puis les règles communes de :shared
./gradlew :desktop:test --tests '*TypedArrows*'
./gradlew :shared:jvmTest --tests '*TypedArrowsTest*'
# Règles des dates d'enregistrement (communes, dans :shared, celles de NoteModel d'Android)
./gradlew :shared:jvmTest --tests '*NoteEditsTest*'
```

- **Enregistrement** : 1 s après le dernier changement, par Ctrl+S, **en quittant un onglet** (autre onglet activé,
  `NoteEditorState.saveNow` ; app verrouillée ou autre écran à la place de l'éditeur : `EditorTabs.saveAll`) et à la fermeture de
  l'onglet (« × », Ctrl+W ; fenêtre fermée ou app quittée : `MainModel.closeEditors`, appelé par `NotesWindow` quand elle
  s'en va ; dernier enregistrement dans `PendingWrites`, attendu par `Main.kt` avant de fermer les données). Aucun indicateur
  « non enregistré ». Dates : `Note.datedForSave` de `:shared` (une modification date la note, un simple déplacement garde sa
  date, la corbeille la date de la suppression, un repli de tâches la garde). Une note neuve n'est créée qu'une fois non vide
  (une note neuve encore vide laisse sa place à la note neuve suivante) ; une note vidée puis fermée est supprimée
  définitivement (comme Android).
- **Synchro** : l'éditeur ne tient sa note (`database.editing.begin/end`) que pendant qu'il a des changements non enregistrés
  (`changed` → `releaseIfSaved`, sous-étape 27). Ce qui change la note en base pendant l'édition (version reçue du téléphone,
  étiquette renommée, commande d'essai, action de l'écran principal) est fusionné dans l'éditeur (`NoteEditorState.onStored`,
  `mergeNote`), et un enregistrement ne l'écrase jamais (`EditorStore.save` fusionne dans la même transaction si la base a
  changé). Vrai pour chaque onglet, **affiché ou non** (`EditorTabs.watch`). Une note supprimée définitivement ailleurs ferme
  son onglet ; archivée ailleurs, ou mise à la corbeille par la synchro, l'onglet reste et la suit (étiquettes, rappels et pages
  en lecture seule dans la corbeille ; titre et texte modifiables : **écrire dans une note de la corbeille la restaure**, B3 de
  21f, `outOfTheBinIfRewritten` de `:shared` dans `NoteEditorState.saveLocked`, comme Android) ;
  mise à la corbeille **par l'utilisateur** (« Mettre à la corbeille » du menu ⋮, ou la sélection de la colonne : `MainModel.move`, après avoir
  enregistré l'onglet), elle ferme son onglet (sous-étape 11) ; masquée ailleurs pendant que les notes
  masquées sont verrouillées, l'onglet se ferme (une fois que la liste affichée ne la montre plus : `MainModel.awaitUnlisted`).
- **Raccourcis** (dans l'éditeur) : Ctrl+B, Ctrl+I, Ctrl+E (chasse fixe), Ctrl+Maj+X (barré), Ctrl+K (lien), Ctrl+M (effacer la
  mise en forme), Ctrl+Z, Ctrl+Maj+Z ou Ctrl+Y, Ctrl+F (rechercher dans la note), Ctrl+S, Ctrl+N (nouvelle note), et ceux de la
  fenêtre qui passent par l'éditeur : Ctrl+W (ferme l'onglet affiché ; sans effet tant que l'éditeur n'est pas à l'écran, dans une fenêtre étroite où la liste est devant), Ctrl+Tab / Ctrl+Maj+Tab, Ctrl+Pg.Suiv / Ctrl+Pg.Préc (autre
  onglet : voir [desktop-ecran-principal.md](desktop-ecran-principal.md)). **Échap ne ferme jamais l'onglet** : il ferme la
  recherche ou la rangée des couleurs, sinon sort le clavier du champ (titre, texte, élément : le focus passe à l'éditeur
  lui-même, ce qui est tapé n'entre plus dans la note), sinon le laisse à la fenêtre (sélection, recherche de la colonne).
- **Flèches tapées** : `->`, `=>`, `<-`, `<->`, `<=>` tapés dans le titre, le texte (note, document) ou un élément d'une liste
  deviennent `→`, `⇒`, `←`, `↔`, `⇔` dès leur dernier caractère. Règles communes avec Android dans `:shared`
  (`shared/src/commonMain/.../text/TypedArrows.kt`, `TypedArrowsTest`) : alias le plus long d'abord, `←>` donne `↔` (`<-` est
  déjà `←` quand `>` arrive), `<=>` donne `⇔` et pas `<⇒`. Seulement un caractère tapé (`TypedArrows.typedAt`) : jamais une
  composition de la méthode de saisie en cours (`TextFieldValue.composition`), un collage, un texte posé par l'app (version
  reçue, annuler), ni du texte en chasse fixe ; les autres styles suivent (`afterEdit`). **Collage** : `EditorPane` donne aux
  champs un presse-papiers qui dit ce qu'ils y lisent (`PasteWatchingClipboard` → `NoteEditorState.pastes`, `EditorPastes`) ;
  la modification qui insère ce texte est un collage (les champs lisent aussi le presse-papiers à l'ouverture de leur menu
  contextuel : seule une modification qui insère ce texte-là compte). La flèche est un pas d'« Annuler » à elle
  (`FieldChange.Kind.OTHER`, `NoteEditorState.arrowChange`) : Ctrl+Z redonne l'alias tapé, le curseur après ; le Ctrl+Z
  suivant reprend la frappe comme d'habitude. Code : `editor/ArrowTyping.kt` ; tests `TypedArrowsStateTest`,
  `TypedArrowsScreenTest`.
- **Focus** : une note neuve commence au **titre** (une liste : son premier élément) ; un onglet **choisi** (clic sur l'onglet,
  Ctrl+Tab, note déjà ouverte rouverte : `EditorTab.takeTextFocusRequest`) donne le focus au **texte** de la note (une liste :
  l'éditeur lui-même) ; une note ouverte depuis une carte ou un lien n'a pas de curseur (l'éditeur a le focus pour ses
  raccourcis). Ctrl+clic sur un lien l'ouvre ; le curseur dans un lien montre sa bulle
  (ouvrir, copier, modifier, supprimer). Liens vers une note : `note://<identité>/<NOTE|LIST>`.
- **Tests** : `LocalClipboard` et `LocalLinkOpener` remplacés par des faux (`EditorTesting.kt`) : jamais le presse-papiers de la
  session ni le navigateur.
- Détails (choix, limites) : `archive/app-linux-synchro/10-desktop-editeur-texte.md` ; onglets :
  `archive/design/app-linux/implementation/03-modele-onglets.md` ; panneau : `archive/design/app-linux/implementation/06-panneau-editeur.md`.
