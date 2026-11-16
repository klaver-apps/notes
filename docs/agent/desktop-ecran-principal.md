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
  l'éditeur). Fenêtre de 1 280 × 680 dp à l'ouverture (`Main.kt`, et `WINDOW_WIDTH` des tests).
- **Menu** (`NavigationMenu`, composants `ArdoiseNavRow` / `ArdoiseDeviceRow` / `ArdoiseNavSectionHeader`, tags
  `NavigationTags`) : Notes, Listes (compteurs `OverviewSummary.counts`), Rappels (`reminderCount`) ; « Libellés » avec le bouton
  « Modifier les libellés » (`Screen.Labels`) puis une ligne par étiquette (compteur `labelCounts`) ; en bas Archivées,
  Corbeille, Notes masquées (mot de passe), Paramètres, puis une ligne par appareil appairé (état court, ouvre
  `Screen.Devices` ; « Appareils » tant qu'aucun ne l'est ; aucune sans synchro). La ligne de l'écran affiché est
  sélectionnée.
- **Navigation** (`Screen`, pile dans `MainModel.backStack`) : `navigate(screen)` (une entrée du menu : pile `[Overview,
  écran]`), `showType(type)` (Notes / Listes), `open(screen)` (au-dessus de l'écran affiché : appareils et pages ouverts depuis
  les réglages), `back()` (Alt+←, Échap en dernier recours ; ne touche jamais aux onglets). Écrans de notes
  (`Screen.hasNoteList`) : racines (vue d'ensemble Notes / Listes, une étiquette, rappels `Screen.Reminders`) avec grand titre
  (le nom de l'entrée) et barre de recherche ; archives, corbeille, notes masquées (`Screen.HiddenNotes`) avec leur barre. Pas
  de « Retour » sur les écrans qui ont leur ligne dans le menu ; il reste sur la gestion des étiquettes, les appareils et les
  pages des réglages. L'éditeur n'est pas un écran : les notes ouvertes sont les onglets de `MainModel.editors` (`EditorTabs`,
  voir [desktop-editeur.md](desktop-editeur.md)) ; `openNote` et `newNote` ouvrent ou activent un onglet.
- **Entrées du menu, comme Android** (`MainActivity.rootFilters`) : « Rappels » seulement quand une note du dossier Notes (non
  masquée) a un rappel, ou que l'écran des rappels est affiché (`OverviewSummary.hasReminders`) ; les étiquettes masquées de
  l'accueil (`labelsHiddenInNavigation`) n'y sont pas. Pas d'entrée ni d'écran « Sans libellé » : Android n'y mène plus (tiroir
  retiré, écran de départ fixe depuis le schéma 4 de ses préférences) ; `startView` d'un `settings.json` d'Android
  (`START_VIEW_UNLABELED`) est ignoré, l'app s'ouvre sur l'accueil.
- **Options d'affichage** (`DisplayOptions` : grille ou liste, tri ; onglets) : gardées dans les réglages (`AppSettings`), aux
  valeurs par défaut d'Android (grille sur le PC) ; `CardOptions` des cartes fixes, comme sur Android.
- **Raccourcis** (`App.kt`, `handleShortcut` ; l'éditeur et les champs gardent ceux qu'ils utilisent) : Ctrl+F, Ctrl+N
  (Ctrl+Maj+N : l'autre type), Ctrl+A, Suppr, Ctrl+Z (« Annuler » du snackbar), Ctrl+1 / Ctrl+2 (Notes / Listes, depuis tout
  écran ; dans les notes masquées, les leurs), Échap (sélection, puis onglet affiché, puis recherche, puis `back()`), Alt+←,
  Ctrl+Q (quitter, `Main.kt`). Souris : clic droit ou Ctrl+clic sélectionne, Maj+clic
  sélectionne une plage.
- Notes masquées jamais affichées (requêtes sans `hidden = true`) ; images des cartes déchiffrées et réduites hors du fil de
  l'interface (`Thumbnails`) ; celles d'une note masquée ne sont jamais gardées en mémoire (oubliées dès que la note est masquée,
  `NotesDatabase.hiddenImages`). Détails : `archive/app-linux-synchro/09-desktop-ecran-principal.md`.
