# 07 Boutons et raccourcis

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 05, 06. Statut : tableau de la spec.

## Objectif

Chaque bouton du nouveau cadre fait ce qu'il annonce, les raccourcis suivent les onglets, et ce qui ouvre une note depuis l'extérieur de
la fenêtre l'ouvre dans un onglet.

## À lire avant de commencer

1. `CLAUDE.md` : « Écran principal (desktop) » (raccourcis, souris), « Éditeur (desktop) » (raccourcis), « Bureau et paquet » (barre
   système, second lancement, `AppRequest`), « Rappels » (clic sur une notification) ; `AGENTS.md`.
2. Ce fichier, `archive/design/app-linux/implementation.md`, notes de 03 à 06.
3. Code : `desktop/…/desktop/App.kt` (`handleShortcut`), `Main.kt` (`AppRequest`, `--new-note`, `--open-note`), `integration/AppWindows.kt`,
   `integration/DesktopTray.kt`, `reminders/ReminderService.kt`, `main/LabelsScreen.kt` (créer, renommer, supprimer une étiquette),
   `main/MainModel.kt`, `settings/AppSettings.kt`, `LaunchOptions.kt`.
4. Tests : `desktop/src/test/…/main/MainScreenTest.kt`, `editor/NoteEditorScreenTest.kt`, `integration/AppWindowsTest.kt`,
   `integration/DesktopTrayTest.kt`, `main/MainModelSettingsTest.kt`.

## Contexte utile

- Menu : « + » de l'en-tête « Étiquettes » crée une étiquette (dialogue de `LabelsScreen` réutilisé) ; repli des étiquettes gardé dans
  les réglages (clé propre au PC, préfixe `desktop`, ajoutée aux `keys` d'une section si elle doit s'exporter, à juger) ; menu contextuel
  d'une étiquette (clic droit : renommer, supprimer avec confirmation, cacher de la navigation, gérer les étiquettes) ; ligne d'un
  appareil → écran « Appareils ».
- Colonne : « Nouvelle note » / « Nouvelle liste » (Ctrl+N ; Ctrl+Maj+N : l'autre type) ; tri ; grille / liste.
- Raccourcis d'aujourd'hui à garder ou à adapter : Ctrl+F (recherche de la colonne ; dans l'éditeur, recherche dans la note), Ctrl+N,
  Ctrl+A, Suppr, Ctrl+Z (« Annuler » du snackbar ; dans l'éditeur, annuler), Ctrl+1 / Ctrl+2 (Notes / Listes), Échap, Alt+←, Ctrl+Q,
  Ctrl+S. Nouveaux : fermer l'onglet (Ctrl+W), onglet suivant / précédent (Ctrl+Tab, Ctrl+Maj+Tab, Ctrl+Pg.Suiv / Ctrl+Pg.Préc), clic du
  milieu sur un onglet. Échap dans l'éditeur ne ferme plus l'éditeur (ferme la recherche ou le panneau, puis rend le clavier à la colonne :
  à juger) ; Alt+← revient d'un écran secondaire.
- Le focus va où l'on s'attend : nouvelle note → titre (ou premier élément d'une liste) ; onglet activé → son texte.
- Ouvertures externes dans un onglet : « Nouvelle note » de la barre système, second lancement avec `--new-note` ou `--open-note`, clic
  sur la notification d'un rappel (note masquée : mot de passe d'abord), `captureWindow -Pcapture.note`.
- Textes : `stringResource`, chaînes de Notes Android quand elles existent ; sinon clés `desktop_*` dans
  `android/src/main/res/values/strings.xml` et `values-fr/strings.xml` (blocs « app PC »).

## Tâches

1. Brancher les boutons du menu, de la colonne et du panneau qui ne le sont pas encore (liste complète dans les notes).
2. Raccourcis des onglets et adaptation de `handleShortcut` ; raccourcis listés dans l'infobulle ou le texte d'accessibilité des boutons
   (comme « Nouvelle note (Ctrl N) » de la maquette).
3. Ouvertures externes dans un onglet.
4. Tests (souris, clavier, réglage du repli, ouvertures externes).

## Hors périmètre

Mise à jour en direct (08), documentation (09).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Tableau, dans les notes, de chaque bouton et raccourci avec son test.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

Fait le 16/11/2026 (`desktop/`, 2 chaînes dans `android/`, pages de `docs/agent/`).

### Ce qui a été fait

- **Menu, en-tête « Libellés »** (`NavigationMenu.kt`) : trois boutons, « Nouveau libellé » (`NavigationTags.NEW_LABEL`, dialogue de
  création), « Modifier les libellés » (gardé, 04) et replier / déplier (`FOLD_LABELS`, `AppSettings.LabelsFolded`, clé
  `desktopLabelsFolded`, **non exportée**, hors de `AppSettings.all`). Replié, les lignes d'étiquettes disparaissent, sauf celle de
  l'écran affiché. Menu replié en icônes (fenêtre étroite) : seulement le crayon, les étiquettes restent toutes visibles. Chaînes
  `desktop_fold_labels` / `desktop_unfold_labels` (`values`, `values-fr`).
- **Menu contextuel d'une étiquette** (`LabelRow` : clic droit, ou Maj+F10 / touche Menu sur la ligne qui a le focus) : « Renommer »,
  « Masquer de l'accueil », « Modifier les libellés », « Supprimer » (confirmation). Les dialogues (création, renommage,
  suppression) sont ceux de `LabelsScreen`, sortis dans `LabelDialogs` / `LabelDialogsHost` (`LabelsScreen.kt`) et partagés avec le menu.
- **Étiquette du document** (`LabelTags`, `EditorContent.kt`) : clic droit → « Retirer » (`NoteEditorState.removeLabel`, avec
  « Annuler » dans le snackbar), le retrait direct que 06 avait perdu. Le clic gauche ouvre toujours le dialogue des étiquettes.
- **Raccourcis des onglets** (`App.kt`, `handleShortcut`) : Ctrl+W (ferme l'onglet affiché), Ctrl+Tab / Ctrl+Maj+Tab et Ctrl+Pg.Suiv /
  Ctrl+Pg.Préc (suivant / précédent, en faisant le tour : `MainModel.showTab`, qui met aussi l'éditeur devant la liste dans une
  fenêtre étroite) ; seulement sur un écran de notes qui a un onglet. Clic du milieu sur un onglet : le ferme (`ArdoiseTab`).
  Ctrl+N / Ctrl+Maj+N passent par `MainModel.newNoteFromShortcut` (même comportement qu'avant).
- **Échap** ne ferme plus jamais un onglet (voir les choix) : l'éditeur ferme la recherche ou la rangée des couleurs, sinon sort le
  clavier du champ (le focus passe à l'éditeur lui-même), sinon laisse la touche à la fenêtre (sélection, recherche, `back()`).
  `handleShortcut` n'a plus de paramètre `editorShown`.
- **Focus** : une note neuve commence au **titre** (avant : au texte ; une liste : son premier élément, inchangé) ; un onglet
  **choisi** (clic, Ctrl+Tab, note déjà ouverte rouverte) donne le focus au **texte** (`EditorTab.takeTextFocusRequest`, posé par
  `EditorTabs.activate`, pas pour une note qui vient de s'ouvrir) ; une note ouverte depuis une carte garde l'éditeur sans curseur.
- **Infobulles** : « Nouvelle note (Ctrl+N) » (nom accessible et infobulle du bouton de la colonne : paramètre `tooltip` de
  `ArdoiseButton`) et « Fermer « titre » (Ctrl+W) » sur l'onglet affiché (paramètre `tooltip` d'`ArdoiseMiniButton`, `closeTooltip`
  d'`ArdoiseTab`). Les boutons de la barre d'outils de l'éditeur disaient déjà leur raccourci (06).
- **Ouvertures externes** (`Main.kt`, `MainModel`) : plus de `back()` en boucle. `MainModel.newNoteFromOutside()` (barre système,
  second lancement `--new-note`) et `openReminderNote` (notification d'un rappel, `--open-note`) ouvrent l'onglet sur l'écran de
  notes affiché ; un écran sans liste (réglages, appareils, étiquettes) cède la place à la vue d'ensemble (`showNotes`, appelé aussi
  par `newNote` et `openNote`, les onglets ouverts restent) ; une note neuve demandée sur un écran qui n'est pas racine (archives,
  corbeille, notes masquées) passe par la vue d'ensemble ; la note masquée d'un rappel demande le mot de passe puis s'ouvre sur l'écran des notes masquées.
- **Tests** : `ButtonsAndShortcutsTest` (nouveau, 17). Adaptés : `MainFrameTest` (Échap → Ctrl+W, et Échap qui ne ferme pas),
  `MainScreenTest.shortcuts`, `NoteEditorScreenTest` (Échap ferme les couleurs puis sort du texte ; note neuve : le titre a le
  focus). **Images** : 61 refaites (`recordRoborazziJvm`) : tout ce qui montre le menu a les trois boutons de l'en-tête « Libellés »
  (regardées : `Main_notes_light`, `Editor_new_light` avec le curseur dans le titre, `Editor_tabs_light`, `Main_labels_dark`),
  2 nouvelles : `Main_labels_folded_light`, `Main_label_menu_dark`.
- **Documentation** : `docs/agent/desktop-ecran-principal.md` (menu, raccourcis, ouvertures externes), `desktop-editeur.md`
  (raccourcis, Échap, focus), `desktop-bureau-paquet.md`, `desktop-rappels.md`.

### Tableau : chaque bouton et raccourci avec son test

| Bouton ou raccourci | Test |
| ------------------- | ---- |
| Menu : « + » (nouveau libellé) | `ButtonsAndShortcutsTest.thePlusOfTheLabelsCreatesALabel` |
| Menu : replier / déplier, réglage gardé | `theLabelsFoldToTheirHeaderAndTheChoiceIsKept` (+ image `Main_labels_folded_light`) |
| Menu : crayon (gestion des étiquettes) | `MainFrameTest.eachRowOfTheMenuShowsItsScreenAndIsTheOneSelected` (04) |
| Menu : lignes Notes, Listes, Rappels, étiquettes, Archivées, Corbeille, Réglages ; ligne d'un appareil | `MainFrameTest.eachRowOfTheMenuShowsItsScreenAndIsTheOneSelected`, `NotesAppScreenshotTest` (04) |
| Menu : Notes masquées | `HiddenNotesScreenTest` (04) |
| Étiquette : menu contextuel (renommer, masquer, supprimer avec confirmation, gérer) | `theMenuOfALabelRenamesHidesDeletesAndLeadsToTheManagement` (+ image `Main_label_menu_dark`) |
| Étiquette : Maj+F10 | `theMenuKeyOpensTheMenuOfTheLabelWithTheFocus` |
| Colonne : « Nouvelle note / liste » | `theButtonNewNoteTellsItsShortcutAndOpensATab`, `MainScreenTest` (05) |
| Colonne : recherche, grille / liste, tri, sélection, « Vider la corbeille » | `MainScreenTest` (05) |
| Ctrl+N, Ctrl+Maj+N | `MainScreenTest.shortcuts`, `aNewNoteStartsAtItsTitleAndANewListAtItsFirstItem` |
| Ctrl+W | `ctrlWClosesTheTabShown`, `MainFrameTest.ctrlWClosesTheTabShownAndBackAndEscapeLeaveItOpen`, `theShortcutsOfTheTabsLeaveTheScreensWithoutNotesAlone` |
| Ctrl+Tab, Ctrl+Maj+Tab, Ctrl+Pg.Suiv, Ctrl+Pg.Préc | `theTabsAreShownOneAfterTheOtherByTheKeyboard` (focus dans le texte de la note) |
| Clic du milieu sur un onglet | `aMiddleClickOnATabClosesIt` |
| « × » d'un onglet | `closeShownTab()` dans la plupart des tests de l'éditeur (06) |
| Échap | `escapeInTheEditorNeverClosesTheTab`, `NoteEditorScreenTest.escapeClosesTheColoursThenTakesTheKeyboardOutOfTheTextAndNeverClosesTheTab`, `MainFrameTest` (Échap sans effet sur l'onglet), `MainScreenTest.shortcuts` (sélection), `SettingsScreenTest` (retour) |
| Focus : note neuve au titre, onglet choisi au texte | `aNewNoteStartsAtItsTitle…`, `theTabsAreShownOneAfterTheOtherByTheKeyboard`, `NoteEditorScreenTest.aNewNoteTypedIsCreatedAndItsTitleIsTrimmed` |
| Étiquette du document : « Retirer » et « Annuler » | `aLabelOfTheDocumentIsTakenAwayByItsMenuAndPutBackByUndo` |
| Barre d'outils de l'éditeur (annuler, styles, épingle, rappel, couleur, joindre, ⋮) | `NoteEditorScreenTest` (06) |
| Ctrl+1 / Ctrl+2, Ctrl+A, Suppr, Ctrl+Z (« Annuler »), Ctrl+F, Alt+←, Ctrl+S | inchangés : `MainScreenTest.shortcuts`, `MainFrameTest`, `NoteEditorScreenTest` |
| Ctrl+Q | inchangé (`Main.kt`), non testé (arrête l'app) |
| Barre système « Nouvelle note », `--new-note` | `aNewNoteFromOutsideOpensATabWhateverTheScreen`, `aNewNoteFromOutsideOnALabelHasTheLabel`, `theWindowOpenedOnTheSettingsShowsTheNoteAskedByItsLaunch` |
| Clic sur la notification d'un rappel, `--open-note` | `theNoteOfAReminderOpensInATabWhateverTheScreen`, `theNoteOfAReminderThatIsHiddenAsksForThePasswordFirst`, `theWindowOpenedOnTheSettingsShowsTheNoteAskedByItsLaunch` |

**Chaque règle retirée fait échouer son test** (essayé en une fois puis tout remis) : focus de l'onglet choisi (`EditorTabs.activate`) →
`theTabsAreShownOneAfterTheOtherByTheKeyboard` ; `showNotes()` de `newNote` et `openNote` → `theWindowOpenedOnTheSettingsShows…`,
`theNoteOfAReminderOpensInATabWhateverTheScreen` ; clic du milieu → `aMiddleClickOnATabClosesIt` ; repli → `theLabelsFold…` ; note
neuve au titre → `aNewNoteStartsAtItsTitle…`. Les autres tests ont été écrits avec leur fonction (pas de bug corrigé ici).

### Vérifications

Avec `export JAVA_HOME=~/android-studio/jbr`, le 16/11/2026, sur le code du commit :
`./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck :android:processDebugResources --continue` vert
(**829 tests, 0 échec**). **Non essayé dans la vraie fenêtre** (je ne pilote pas le bureau) : Ctrl+Tab (AWT garde Ctrl+Tab pour le
changement de focus quand `focusTraversalKeysEnabled` est vrai ; `ComposeSceneMediator` et `SkiaLayer` mentionnent cette option, sans
que j'aie pu vérifier qu'elle est coupée pour la fenêtre : c'est le premier point de la liste de 09), le clic du milieu et les menus
contextuels avec la vraie souris, Maj+F10.

### Pour la suite

- **08** : rien à ajouter ; les compteurs, l'état des appareils et la carte ouverte sont inchangés.
- **09** : le site (`documentation/docs/linux-app/using-the-app.mdx`, lignes 26 et 44) dit encore qu'Échap ferme l'éditeur ; il
  manque Ctrl+W, Ctrl+Tab…, le clic du milieu, le menu des étiquettes, le repli. Liste de vérifications sur le vrai bureau à
  inclure : Ctrl+Tab / Ctrl+Maj+Tab (point 1), Ctrl+Pg.Suiv / Pg.Préc, clic du milieu sur un onglet, clic droit sur une
  étiquette du menu et du document, Maj+F10, nouvelle note de la barre système sur l'écran des réglages.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Échap ne ferme plus l'onglet** (le fichier de la sous-étape disait « à juger ») : dans l'éditeur il ferme la recherche ou la
   rangée des couleurs, puis sort le clavier du champ ; sur la fenêtre il vide la sélection, la recherche, puis revient d'un écran.
   Fermer un onglet : « × », Ctrl+W, clic du milieu. Où : `NoteEditorScreen.onKey` (`NoteEditor.kt`), `handleShortcut` (`App.kt`).
2. **Focus** : une note neuve commence au **titre** (avant : au texte) ; un onglet choisi (clic, Ctrl+Tab) donne le focus au texte ;
   une note ouverte depuis une carte, un lien ou une notification garde l'éditeur sans curseur (comme avant : pas de frappe
   accidentelle). Où : le `LaunchedEffect` de `NoteEditorScreen`, `EditorTab.takeTextFocusRequest`.
3. **Raccourcis des onglets** : Ctrl+W, Ctrl+Tab / Ctrl+Maj+Tab et Ctrl+Pg.Suiv / Ctrl+Pg.Préc, seulement sur un écran de notes qui
   a un onglet (pas sur les réglages) ; Ctrl+Tab fait le tour dans l'ordre de la barre (pas l'ordre d'usage). Où : `handleShortcut`.
4. **En-tête « Libellés »** : « + », crayon (gardé : il mène à la gestion, que le menu contextuel offre aussi) et chevron ;
   dans le menu replié en icônes, le crayon seul. Où : `NavigationMenu.kt`.
5. **Repli des étiquettes** : réglage du PC `desktopLabelsFolded`, **non exporté** (un état de la fenêtre, Android ne l'a pas) ; replié,
   l'étiquette de l'écran affiché reste visible. Où : `AppSettings.LabelsFolded`, `NavigationMenu.kt`.
6. **Menu d'une étiquette** : Renommer, Masquer de l'accueil (le texte d'Android : l'étiquette quitte le menu **et** ses notes la
   vue d'ensemble, comme `labelsHiddenInNavigation`), Modifier les libellés, Supprimer avec confirmation. Maj+F10 / touche Menu
   l'ouvre au clavier. Où : `LabelRow` (`NavigationMenu.kt`).
7. **Étiquette du document** : clic droit → « Retirer » avec « Annuler » (le retrait direct de 06) ; le clic gauche ouvre le dialogue.
   Où : `LabelTags` (`EditorContent.kt`).
8. **Infobulles de raccourci** : le nom accessible du bouton de la colonne devient « Nouvelle note (Ctrl+N) » (comme la maquette) ;
   « Fermer « titre » (Ctrl+W) » seulement sur l'onglet affiché. Où : `ColumnHeader.kt`, `EditorPane.kt`.
9. **Ouvertures externes** : sur un écran sans liste, elles montrent la vue d'ensemble ; une note neuve demandée de la barre système
   quitte les archives, la corbeille et les notes masquées (celles-ci se reverrouillent), comme avant ; la note d'un rappel déjà
   ouverte l'active. Où : `MainModel.newNoteFromOutside`, `showNotes`, `openReminderNote`.
10. **Ctrl+Pg.Suiv / Pg.Préc dans le texte** : prises avant le champ de texte (il ne s'en sert pas avec Ctrl).
