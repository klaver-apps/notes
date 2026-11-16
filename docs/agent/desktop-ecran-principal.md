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

- **Navigation** (`Screen`, pile dans `MainModel.backStack`) : écrans racine (vue d'ensemble Notes / Listes, une étiquette,
  rappels `Screen.Reminders`) avec grand titre, barre de recherche et puces ; écrans secondaires (archives, corbeille,
  étiquettes, appareils, réglages `Screen.Settings`, notes masquées `Screen.HiddenNotes`) avec « Retour ». L'éditeur n'est pas
  un écran : les notes ouvertes sont les onglets de `MainModel.editors` (`EditorTabs`, voir
  [desktop-editeur.md](desktop-editeur.md)), quel que soit l'écran ; `openNote` et `newNote` ouvrent ou activent un onglet.
  Tant qu'un onglet est affiché, l'éditeur couvre l'écran (jusqu'aux sous-étapes 04 et 06 du nouveau design) : « Retour »,
  Échap et Alt+← ferment d'abord cet onglet, les raccourcis de l'écran du dessous attendent.
- **Puces de l'accueil, comme Android** (`MainActivity.rootFilters`) : les étiquettes de l'onglet ; « Rappels » seulement quand
  une note du dossier Notes (non masquée) a un rappel, ou que l'écran des rappels est affiché (`OverviewSummary.hasReminders`).
  Pas de puce ni d'écran « Sans libellé » : Android n'y mène plus (tiroir retiré, écran de départ fixe depuis le schéma 4 de
  ses préférences) ; `startView` d'un `settings.json` d'Android (`START_VIEW_UNLABELED`) est ignoré, l'app s'ouvre sur l'accueil.
  `DesktopFeatures` garde les drapeaux des écrans ajoutés au fil des sous-étapes (tous à `true`).
- **Options d'affichage** (`DisplayOptions` : grille ou liste, tri ; onglets) : gardées dans les réglages (`AppSettings`), aux
  valeurs par défaut d'Android (grille sur le PC) ; `CardOptions` des cartes fixes, comme sur Android.
- **Raccourcis** (`App.kt`, `handleShortcut`) : Ctrl+F, Ctrl+N (Ctrl+Maj+N : l'autre type), Ctrl+A, Suppr, Ctrl+Z (« Annuler » du
  snackbar), Ctrl+1 / Ctrl+2, Échap, Alt+←, Ctrl+Q (quitter, `Main.kt`). Souris : clic droit ou Ctrl+clic sélectionne, Maj+clic
  sélectionne une plage.
- Notes masquées jamais affichées (requêtes sans `hidden = true`) ; images des cartes déchiffrées et réduites hors du fil de
  l'interface (`Thumbnails`) ; celles d'une note masquée ne sont jamais gardées en mémoire (oubliées dès que la note est masquée,
  `NotesDatabase.hiddenImages`). Détails : `archive/app-linux-synchro/09-desktop-ecran-principal.md`.
