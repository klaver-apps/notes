# Écran principal (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/main/` (écran principal ; l'éditeur est dans `editor/`, voir
[desktop-editeur.md](desktop-editeur.md)). `NotesApp(darkTheme, storage, sync)` crée un `MainModel` (état et actions, comme les view models de l'écran
principal d'Android) ; `NotesWindow(darkTheme, model, thumbnails)` pour les tests.

```bash
# Fenêtre avec le jeu d'essai, thème forcé (sans --theme : celui des réglages)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --theme dark"
# Capture de l'écran principal avec le jeu d'essai (base de capture vide seulement : rm -r desktop/build/tmp/capture-data)
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light
# Tests de l'écran principal (comportement, modèle, images Main_* en français, clair et sombre)
./gradlew :desktop:test --tests '*main*'
```

- **Cadre** (nouveau design, sous-étape 04 ; `App.kt`, `FrameLayout`) : **menu à gauche** (`main/NavigationMenu.kt`, largeur
  `sideWidth`, fond `surfaceNav`), **colonne des notes** (`NotesScreen`) et, quand un onglet est ouvert, **éditeur** à sa droite
  (colonne de `listPaneWidth`, trait `line` entre les deux). Réglages, appareils et gestion des étiquettes s'ouvrent à la place de
  la colonne et de l'éditeur, le menu restant visible ; l'écran de verrouillage couvre toute la fenêtre. Fenêtre étroite : sous
  `sideWidth + 2 × listPaneWidth` (1 072 dp), le menu se replie en icônes (`COMPACT_MENU_WIDTH`, noms en infobulle) ; quand il ne
  reste pas `2 × listPaneWidth` pour la colonne et l'éditeur, l'éditeur prend la place de la colonne
  (`MainModel.listInFront` : une entrée du menu, « Retour » ou une recherche remettent la liste devant, une note ouverte
  l'éditeur). Dans ce cas, tant que des onglets sont ouverts, le menu replié a en tête une ligne « N onglets ouverts »
  (`NavigationTags.TABS`, pastille du nombre : `badge` d'`ArdoiseNavRow`) : `MainModel.showEditor` remet l'éditeur devant sur
  l'onglet affiché avant, depuis tout écran (un écran sans liste cède la place à la vue d'ensemble) ; c'est la ligne
  sélectionnée tant que l'éditeur est devant (`editorInFront`), aucune autre ne l'est alors. Pas de ligne quand liste et
  éditeur tiennent côte à côte (`tabsRow`). Tests : `MainFrameTest`, images `Main_narrow_tabs_light`,
  `Main_narrow_tabs_editor_dark`. Fenêtre de 1 280 × 680 dp à l'ouverture (`Main.kt`, et `WINDOW_WIDTH` des tests).
- **Menu** (`NavigationMenu`, composants `ArdoiseNavRow` / `ArdoiseDeviceRow` / `ArdoiseNavSectionHeader`, tags
  `NavigationTags`) : Notes, Listes, Documents (compteurs `OverviewSummary.counts` ; Documents depuis la sous-étape 17 de
  `archive/document-scanning`, voir [documents-scan](documents-scan.md), « Colonne, cartes et import sur le PC »), Rappels (`reminderCount`) ; « Libellés » avec trois
  boutons (« Nouveau libellé » : dialogue de `LabelDialogs`, partagé avec `LabelsScreen` ; « Modifier les libellés » :
  `Screen.Labels` ; replier / déplier : `AppSettings.LabelsFolded`, clé `desktopLabelsFolded` propre au PC, non exportée, la
  ligne de l'écran affiché reste visible) puis une ligne par étiquette (compteur `labelCounts` ; clic droit ou Maj+F10 / touche
  Menu : menu « Renommer », « Masquer de l'accueil », « Modifier les libellés », « Supprimer » avec confirmation) ; en bas Archivées,
  Corbeille, Notes masquées (mot de passe), Paramètres, puis une ligne par appareil appairé (état court, ouvre
  `Screen.Devices` ; « Appareils » tant qu'aucun ne l'est, avec « Indisponible » quand la liste des appareils ne se lit pas ;
  aucune sans synchro). La ligne de l'écran affiché est sélectionnée.
- **Mise à jour en direct** (sous-étape 08 ; `LiveUpdateModelTest`, `LiveUpdateScreenTest`, et dans `SyncSynchronisationTest`
  `theMenuFollowsWhatThePhoneDoesThroughARealSynchronisation`) : rien dans le cadre ne se rafraîchit à la main. Compteurs
  (`OverviewSummary`, dont les rappels) et liste des étiquettes (`MainModel.labels`) lisent les flux de la base : une écriture
  d'origine synchro les change aussitôt. Une étiquette **renommée** par le téléphone (même identité, autre texte) : l'écran de
  l'étiquette affichée la suit et le réglage « masquée de l'accueil » aussi ; **supprimée** : l'écran revient à Notes
  (`MainModel.followLabelsOfTheDatabase`, qui suit les identités, pas les textes). État d'un appareil (`deviceShortStatus` :
  « À jour », « Synchronisation… », le pourcentage du fichier en cours, « À vérifier » pour un problème que l'écran des appareils
  détaille ; **appareil non connecté** : l'heure de sa dernière synchro seule si c'était aujourd'hui (« 14:32 », horloge de la
  session), sinon la date courte sans l'année (« 10 déc. », `SystemFormats.shortDateFormat()` : le format MEDIUM de la session
  sans son année, `formatLastSyncShort`), « Non connecté » seulement s'il n'a jamais synchronisé ; le lecteur d'écran et la
  ligne repliée disent « Dernière synchronisation : 14:32 » (`ArdoiseDeviceRow(stateDescription)`). Le jour est relu chaque
  minute tant qu'une ligne dit une heure (`rememberToday`) : après minuit, l'heure devient la date sans rouvrir l'app. La
  barre système n'est pas touchée : `deviceStatusParts` y dit déjà « Non connecté · Dernière synchronisation : … » ;
  tests : `LastSyncShortTest`, `SystemFormatsTest`, `LiveUpdateScreenTest`). L'état se lit dans `SyncService.state`, la même
  source que l'écran des appareils et la barre système.
  Onglets et carte ouverte : `tab.note` et `editors.activeNoteId` (voir [desktop-editeur.md](desktop-editeur.md)). Une
  nouvelle donnée du cadre se lit par un flux de la base ou de `SyncService.state`, jamais par une lecture faite une fois.
- **Navigation** (`Screen`, pile dans `MainModel.backStack`) : `navigate(screen)` (une entrée du menu : pile `[Overview,
  écran]`), `showType(type)` (Notes / Listes / Documents), `open(screen)` (au-dessus de l'écran affiché : appareils et pages ouverts depuis
  les réglages), `back()` (Alt+←, Échap en dernier recours ; ne touche jamais aux onglets). Écrans de notes
  (`Screen.hasNoteList`) : racines (vue d'ensemble Notes / Listes, une étiquette, rappels `Screen.Reminders`), archives, corbeille,
  notes masquées (`Screen.HiddenNotes`), toutes avec le même en-tête de colonne (voir « Colonne des notes »). Pas
  de « Retour » sur les écrans qui ont leur ligne dans le menu ; il reste sur la gestion des étiquettes, les appareils et les
  pages des réglages. L'éditeur n'est pas un écran : les notes ouvertes sont les onglets de `MainModel.editors` (`EditorTabs`,
  voir [desktop-editeur.md](desktop-editeur.md)) ; `openNote` et `newNote` ouvrent ou activent un onglet.
- **Colonne des notes** (nouveau design, sous-étape 05 ; `MainScreen.kt` `NotesScreen` / `NotesList`, `ColumnHeader.kt`,
  `NoteCard.kt`, `SelectionBar.kt`). **En-tête fixe** (`ColumnHeader`, plus de grand titre repliable) : ligne 1 = nom de
  l'écran (`screenTitle` : Notes, Listes, l'étiquette, Rappels, Archivées, Corbeille, Notes masquées) et le bouton de l'écran
  (`NEW_NOTE_TAG` : « Nouvelle note » / « Nouvelle liste » selon `MainModel.fabType()`, donc une note qui a l'étiquette sur un
  écran d'étiquette, « Importer… » `IMPORT_DOCUMENTS_TAG` sur les documents, et « Vider la corbeille… » `EMPTY_BIN_TAG` dans la corbeille, aucun dans les archives) ; ligne 2 = champ de
  recherche (`ArdoiseSearchBox`, `SEARCH_FIELD_TAG`), bascule grille / liste (`ArdoiseIconSegmented`, `VIEW_SWITCH_TAG`, écrit
  `DisplayOptions.view`) et tri (`VIEW_MENU_TAG`, menu de tri seul : critère puis sens). Archivées et Corbeille n'ont pas de
  recherche propre : taper dans leur champ lance la recherche de leur dossier dans la vue d'ensemble (`startSearch`, focus
  rendu au champ). La barre de sélection (`SelectionBar`, boutons de 32 dp, mêmes actions) prend la place de la ligne 2 ; le
  bouton de la ligne 1 disparaît pendant la sélection. **Cartes** (`NoteCard`, `.card` de la maquette) : rayon 20, fond de la
  couleur de la note, contour `lineStrong` au survol, contour d'accent de 2 dp pour la carte sélectionnée et pour celle de la
  note de l'onglet affiché (`open`, `editors.activeNoteId`, sémantique `OpenNoteKey`) ; miniatures en haut sur toute la largeur
  (2 en grille, 3 en liste, `cardImageHeight`, « N » sur la dernière s'il y en a plus), titre, texte ou éléments de liste
  (cases de 16 dp, « +N éléments », progression), pastilles `ArdoisePill` (rappel avec sa date, barré une fois passé, répétition ;
  enregistrements avec leur durée ; fichiers), date du tri, étiquettes `ArdoiseTag` (2 puis « +N »). **Colonnes** (`gridColumns`) :
  une en liste (640 dp au plus, centrée), deux quand l'éditeur est à côté (`beside`), sinon autant que `cardColumnMinWidth`
  (200 dp) en laisse place, jusqu'à 4 ; placement en maçonnerie (`LazyVerticalStaggeredGrid`). **Défilement** : l'état de la
  grille est gardé par la fenêtre (`NotesListScroll`, par écran, onglet Notes / Listes et recherche) ; dans une fenêtre étroite,
  la liste remise devant l'éditeur revient où elle était, un autre écran, onglet ou recherche part du haut. **Barre de
  défilement** au bord droit de la colonne (`ArdoiseVerticalScrollbar`, tag `NOTES_SCROLLBAR_TAG`) quand elle dépasse ;
  Compose n'en a pas pour la maçonnerie : `rememberArdoiseScrollbarAdapter(LazyStaggeredGridState)` estime la hauteur des
  éléments non composés par la moyenne de ceux affichés (`NotesListScrollTest`). Titres de section `.cap`
  (`ArdoiseSectionCaption`, capitales : « ÉPINGLÉ », « AUTRES · PAR DATE DE CRÉATION »), aussi pour les périodes des rappels.
- **Titre de la fenêtre** (barre des tâches, Alt+Tab) : « titre de la note — Notes » pour la note de l'éditeur affiché (nom de
  son onglet, `tabTitle`), « Notes » sans éditeur à l'écran, app verrouillée ou note masquée (`WindowTitle` dans `App.kt`,
  `LocalWindowTitle` fourni par `Main.kt` à la fenêtre AWT ; `NotesListScrollTest`).
- **Entrées du menu, comme Android** (`MainActivity.rootFilters`) : « Rappels » seulement quand une note du dossier Notes (non
  masquée) a un rappel, ou que l'écran des rappels est affiché (`OverviewSummary.hasReminders`) ; les étiquettes masquées de
  l'accueil (`labelsHiddenInNavigation`) n'y sont pas. Pas d'entrée ni d'écran « Sans libellé » : Android n'y mène plus (tiroir
  retiré, écran de départ fixe depuis le schéma 4 de ses préférences) ; `startView` d'un `settings.json` d'Android
  (`START_VIEW_UNLABELED`) est ignoré, l'app s'ouvre sur l'accueil.
- **Options d'affichage** (`DisplayOptions` : grille ou liste, tri ; onglets) : gardées dans les réglages (`AppSettings`), aux
  valeurs par défaut d'Android (grille sur le PC) ; `CardOptions` des cartes fixes, comme sur Android.
- **Raccourcis** (`App.kt`, `handleShortcut` ; l'éditeur et les champs gardent ceux qu'ils utilisent) : Ctrl+F, Ctrl+N
  (Ctrl+Maj+N : l'autre type ; `MainModel.newNoteFromShortcut`), **Ctrl+W** (ferme l'onglet affiché ; sans effet quand la liste est devant l'éditeur dans une fenêtre étroite, `editorShown`), **Ctrl+Tab / Ctrl+Maj+Tab**
  ou **Ctrl+Pg.Suiv / Ctrl+Pg.Préc** (onglet suivant / précédent, en faisant le tour : `MainModel.showTab`) sur un écran de
  notes qui a un onglet, Ctrl+A, Suppr, Ctrl+Z (« Annuler » du snackbar), Ctrl+1 / Ctrl+2 / Ctrl+3 (Notes / Listes / Documents, depuis tout écran ;
  dans les notes masquées, les leurs ; Ctrl+N sur les documents : « Importer… »), Échap (sélection, puis recherche, puis `back()` ; **jamais un onglet**), Alt+←,
  Ctrl+Q (quitter, `Main.kt`). Souris : clic droit ou Ctrl+clic sélectionne, Maj+clic sélectionne une plage, clic du milieu sur
  un onglet le ferme. Les infobulles disent le raccourci (« Nouvelle note (Ctrl+N) », « Fermer « titre » (Ctrl+W) » sur
  l'onglet affiché).
- **Ouvertures depuis l'extérieur** (`Main.kt` : barre système, second lancement `--new-note`, `--open-note`, clic sur la
  notification d'un rappel) : sans `back()`, directement sur le modèle (`MainModel.newNoteFromOutside`, `openReminderNote`) ;
  un écran sans liste de notes (réglages, appareils, étiquettes) cède la place à la vue d'ensemble (`showNotes`, les onglets
  ouverts restent), un écran racine (une étiquette) est gardé ; la note d'un rappel masquée demande le mot de passe puis
  s'ouvre sur l'écran des notes masquées.
- **Documents** (sous-étape 17 de `archive/document-scanning`) : carte A en grille (haut de la page 1, pages, « PDF », texte
  reconnu en gris), lignes C en liste, mêlés aux notes ailleurs ; glisser-déposer de fichiers à deux zones
  (`DocumentDropZones`, posé par `NotesAndEditor`). Détail : [documents-scan](documents-scan.md).
- Notes masquées jamais affichées (requêtes sans `hidden = true`) ; images des cartes déchiffrées et réduites hors du fil de
  l'interface (`Thumbnails`) ; celles d'une note masquée ne sont jamais gardées en mémoire (oubliées dès que la note est masquée,
  `NotesDatabase.hiddenImages`). Détails : `archive/app-linux-synchro/09-desktop-ecran-principal.md`.
