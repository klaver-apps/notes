# 06 Panneau de l'éditeur

> Sous-étape de [implementation](../implementation.md). Modèle : `opus` / `high`. Dépend de : 03, 04. Statut : tableau de la spec.

## Objectif

Le panneau de droite suit la maquette : **barre d'onglets** (une note par onglet, du modèle de 03), **barre d'outils en haut** à la place
de la barre du bas de l'éditeur, et **document** centré (ligne des dates, titre, étiquettes, texte ou liste, pièces jointes). Toutes les
fonctions de l'éditeur actuel restent atteignables.

## À lire avant de commencer

1. `CLAUDE.md` : « Éditeur (desktop) », « Éditeur de listes (desktop) », « Pièces jointes (desktop) », « Rappels (desktop) » ;
   `AGENTS.md`.
2. Ce fichier, `archive/design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 02, 03 et 04.
3. `archive/design/app-linux/maquette.html` (`.pane`, `.tabs`, `.tab`, `.edbar`, `.doc`, `.chip`, `.edbody`).
4. Code : `desktop/…/desktop/editor/NoteEditor.kt` (`NoteEditorScreen`, `editorMenu`, `EditorTopBar`, `EditorBottomBar`, `EditorPanel`
   `FORMATTING` et `COLORS`, `EditorSearchBar`, `TitleField`), `EditorContent.kt`, `EditorPanels.kt`, `EditorDialogs.kt`,
   `EditorAttachments.kt`, `ImageViewer.kt`, `RecordAudioDialog.kt`, `list/ListEditor.kt`, `RichText.kt`, `App.kt` (place du snackbar
   au-dessus de la barre du bas).
5. Tests : `desktop/src/test/…/editor/NoteEditorScreenTest.kt`, `EditorScreenshotTest.kt`, `EditorAttachmentsScreenTest.kt`,
   `AttachmentsScreenshotTest.kt`, `list/` (écran et images `List_*`), `EditorTesting.kt`.

## Contexte utile

- Décisions de l'utilisateur : **fond du panneau à la couleur de la note** (comme aujourd'hui : `noteColor`, `noteInk`, couleurs du thème
  lisibles sur la couleur), contrairement à la maquette ; **aucun indicateur « non enregistré »** dans les onglets (ni disquette ni
  italique) : icône du type de note.
- Barre d'outils de la maquette : annuler, rétablir | gras, italique, barré, chasse fixe, lien | (à droite) épingler (actif quand
  épinglée), rappel…, couleur…, joindre…, plus d'options (⋮). Les boutons de mise en forme agissent comme les raccourcis (Ctrl+B, Ctrl+I,
  Ctrl+Maj+X, Ctrl+E, Ctrl+K) ; pour une liste, ils n'ont pas de sens (cachés ou inactifs, à juger).
- Ce que contient aujourd'hui le panneau « Aa » (`FORMATTING`) et la barre du bas (couleurs, « + » : images, fichier, enregistrement,
  « Lier une note ») doit avoir une place : barre d'outils, menu de « Joindre… », panneau des couleurs, ou ⋮. « Effacer la mise en forme »
  (Ctrl+M) aussi.
- Document : ligne des dates (« Modifiée … · créée … », aujourd'hui dans le menu ⋮ ; formats de date de l'app, textes de Notes), titre,
  puces des étiquettes (clic : dialogue des étiquettes) et puce « Étiquette » en pointillés (même dialogue), pastille du rappel, texte ou
  liste, images au-dessus du titre, fichiers sous le titre, enregistrements à la fin (placements d'aujourd'hui, à garder sauf raison).
- Plus de barre du haut avec « Retour » et titre compact : fermer = fermer l'onglet. La recherche dans la note (Ctrl+F) et la bulle des
  liens gardent leur comportement.
- Le snackbar ne se place plus au-dessus d'une barre du bas (`EDITOR_BOTTOM_BAR_HEIGHT`).
- Les tests ne touchent ni au presse-papiers, ni au navigateur, ni aux dialogues de fichiers, ni au micro (faux de `EditorTesting.kt`,
  `AttachmentTesting.kt`, `TestAudioDevices`).

## Tâches

1. Barre d'onglets (composants de 02) branchée sur le modèle de 03 : onglet actif, activer, fermer (bouton « × »).
2. Barre d'outils du haut ; retrait de la barre du bas et du panneau « Aa », chaque fonction replacée (liste dans les notes).
3. Document centré (640 px au plus) : dates, titre, étiquettes, texte ou liste, pièces jointes ; couleur de la note sur tout le panneau.
4. Éditeur de listes, recherche dans la note, visionneuse d'images, dialogues (rappel, étiquettes, export, suppression) dans le panneau.
5. Tests d'écran adaptés (souris, clavier), images `Editor_*`, `List_*`, `Attachments_*` refaites (clair, sombre) et regardées.

## Hors périmètre

Raccourcis des onglets et ouvertures externes (07), mise à jour en direct des onglets et des dates (08), règles du modèle des onglets (03).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`) ; en particulier `./gradlew :desktop:test --tests '*editor*'`.
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=5a3b1e00000000000000000000000001 -Pcapture.theme=dark` (base de
  capture vide) regardée : panneau fidèle à la maquette, à la couleur de la note.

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

- **Panneau** (`editor/EditorPane.kt`, nouveau) : `EditorPane(model, shown, attachments)` = barre des onglets puis l'éditeur de
  l'onglet affiché (`key(shown.key) { NoteEditor(...) }`) ; `App.kt` (`NotesAndEditor`) l'appelle à la place de `NoteEditor`.
  Barre : `ArdoiseTabBar` / `ArdoiseTab` de 02, un onglet par `model.editors.tabs`, icône du type (`NotesIcons.Notebook` ou
  `ArdoiseIcons.Checklist`), titre (`tabTitle` : titre, sinon première ligne ou premier élément, sinon « Nouvelle note / liste » pour
  une note pas encore créée, « Note / Liste vide »), clic → `editors.activate`, « × » → `editors.close`, onglet affiché à la couleur
  de sa note. Tags `EDITOR_TAB_BAR_TAG`, `EDITOR_TAB_TAG`, `EDITOR_ACTIVE_TAB_TAG`.
- **Barre d'outils** (`EditorToolbar` dans `NoteEditor.kt`, composants `ArdoiseToolbar`, `ArdoiseToolButton`,
  `ArdoiseToolbarSeparator`) à la place de `EditorTopBar` (retour, titre compact, épingle, ⋮ avec les dates) et de
  `EditorBottomBar` (« + », « Aa », couleurs, annuler, rétablir), tous deux **retirés**, comme `FormattingPanel` (« Aa »),
  `CompactTitle`, `BarButton`, `EDITOR_BOTTOM_BAR_HEIGHT`, `EDITOR_COMPACT_TITLE_TAG`, `EDITOR_FORMAT_PANEL_TAG`,
  `AddAttachmentButton` (remplacé par `attachmentItems`). Ordre de la maquette : annuler, rétablir | gras, italique, barré,
  chasse fixe, lien (note seulement) — épingler (à deux états, `Keep` / `KeepFill`), « Rappel… », « Modifier la couleur » (rangée
  des couleurs sous la barre, `ColorRow`, trait en bas), « Joindre… » (`EDITOR_ADD_TAG`), ⋮. La barre lit les couleurs « lisibles
  sur la note » (`LocalArdoiseColors provides noteColors`), ses menus gardent celles de la fenêtre. La recherche dans la note
  (Ctrl+F) prend la place de la barre (`EditorSearchBar` refait sur `ArdoiseToolbar`, 50 dp, boutons de 32 dp).
- **Où va chaque fonction d'avant** :

  | Avant | Maintenant |
  | ----- | ---------- |
  | « Retour » (barre du haut) | « × » de l'onglet (et Échap, inchangé) |
  | titre compact quand le titre défile | retiré : l'onglet porte le titre |
  | épingler (barre du haut) | bouton épingle de la barre d'outils (actif quand épinglée) |
  | dates (en-tête du menu ⋮) | ligne des dates en haut du document (`EDITOR_DATES_TAG`) |
  | ⋮ « Rappel… » | bouton « Rappel… » de la barre (pas dans la corbeille, inactif pour une note neuve vide) |
  | ⋮ rechercher, libellés, convertir, exporter, archiver, masquer, supprimer, actions des listes, restaurer, supprimer définitivement | ⋮ de la barre, inchangés |
  | « Aa » : gras, italique, barré, chasse fixe | boutons de style de la barre (actifs quand la sélection a le style) |
  | « Aa » : « Lien… » | bouton lien de la barre (Ctrl+K) |
  | « Aa » : « Lier une note » | menu « Joindre… » (comme avant dans « + ») |
  | « Aa » : « Effacer la mise en forme » | ⋮ « Effacer la mise en forme (Ctrl+M) » (note seulement) |
  | « Aa » : « Sélectionner le mot » | fondu dans les boutons de style : sans sélection, ils s'appliquent au mot du curseur |
  | barre du bas : couleurs | bouton « Modifier la couleur » (rangée sous la barre, Échap la ferme) |
  | barre du bas : « + » (images, fichier, enregistrement, « Lier une note ») | « Joindre… » (même menu) |
  | barre du bas : annuler, rétablir | à gauche de la barre d'outils |
  | clic sur une étiquette : « Retirer » avec « Annuler » | clic : dialogue des étiquettes (demandé par ce fichier) |

- **Document** : colonne centrée de `readingMaxWidth` (640 dp, marges comprises, comme `.doc` en `border-box`), marge du document
  `space10` (36 → 40) obtenue par `DOC_MARGIN` (`space4`) + la marge `space6` de chaque champ, `space8` en haut. Ordre : images
  (pager, en haut, comme avant au-dessus du titre), dates (`subtext`, `inkSecondary` ou encre de la note à 72 %, absente pour une note
  pas encore créée), titre (`titleStyle()` gardé, marge basse `space4`), fichiers, progression d'une liste, rappel puis étiquettes
  (`ArdoiseLabelChip`, `ArdoiseAddChip` « + Libellé » ; clic : dialogue ; marge basse `space8`), texte ou liste, enregistrements.
  Fond : couleur de la note sur tout le panneau ; **sans couleur, `colors.surface`** (avant `colors.bg`).
- **Design commun** : `ArdoiseLabelChip` reçoit `containerColor` / `contentColor` (défauts inchangés : galerie identique) pour les
  étiquettes sur une note de couleur (lavis de l'encre, comme avant).
- **Chaînes** (`values`, `values-fr`, bloc « Éditeur de l'app PC ») : `desktop_close_tab` (« Fermer « %1$s » » / “Close “%1$s””),
  `desktop_attach` (« Joindre… » / “Attach…”). « Modifier la couleur », « Rappel… », « Plus d'options », « Épingler » /
  « Désépingler » : chaînes existantes.
- **Snackbar** : plus de décalage au-dessus d'une barre du bas (`App.kt`, toujours `space4`).
- **Tests** : helper `closeShownTab()` (`EditorTesting.kt`, le « × » de l'onglet affiché) à la place de « Retour » dans
  `NoteEditorScreenTest`, `EditorTabsScreenTest`, `EditorAttachmentsScreenTest`, `ListEditorScreenTest`, `MainScreenTest`.
  `NoteEditorScreenTest` : `theToolbarFormatsTheWordOfTheCursorOrTheSelectionAndMakesALink` (remplace le test du panneau),
  `aListHasNoButtonOfTheStyles`, `pinAndLabelsFromTheirChips` (remplace `pinLabelsAndUndoOfALabelTakenAway`),
  `theDatesOfTheNoteAreAtTheTopOfItsDocument`, `escapeClosesTheColoursThenTheEditor` (remplace le test du panneau « Aa »),
  `linkNoteMakesALinkToTheNoteChosen` par « Joindre… », `aClickInALongNoteDoesNotMoveIt` sans le titre compact (défilement de 20
  au lieu de 10 : le document commence plus bas). `RemindersScreenTest` : « Rappel… » de la barre. Un premier essai a montré une
  régression vraie, corrigée : le pager d'images composé seulement avec des images ne montrait plus les images ajoutées (« 2/2 »,
  `imagesChosenJoinTheNote`) ; il est de nouveau composé sans images.
- **Images** : `Editor_*`, `List_*`, `Attachments_*`, `Reminders_*` (éditeur) refaites et regardées une à une ou par planches ;
  nouvelles : `Editor_tabs_{light,dark}` (trois onglets), `Editor_menu_dark` (⋮ ouvert sur une note de couleur),
  `Editor_attach_light` ; retirée : `Editor_formatting_dark` (le panneau « Aa » n'existe plus) ; `Editor_formatting_light` montre
  maintenant le bouton gras actif.
- **Documentation** : `docs/agent/desktop-editeur.md` (panneau, barre, document, Échap, tests), `desktop-pieces-jointes.md`
  (« Joindre… »), `desktop-rappels.md` (bouton « Rappel… »).

### Vérifications

Avec `export JAVA_HOME=~/android-studio/jbr`, le 16/11/2026 : `./gradlew :desktop:test :desktop:verifyRoborazziJvm
:desktop:check ktfmtCheck --continue` vert (**810 tests, 0 échec**). `captureWindow -Pcapture.sampleData -Pcapture.note=…01
-Pcapture.theme=dark` (base de capture vide) regardée : onglet, barre d'outils, dates, titre, étiquettes et texte comme la maquette,
panneau à la couleur de la note. Non essayé dans la vraie fenêtre au clavier et à la souris (couvert par les tests hors écran).

**Statut** : `done`, commit indiqué par le rapport (message « feat: panneau de l'éditeur de l'app PC (sous-étape 06 du nouveau
design) »).

### Pour la suite

- **07** : raccourcis des onglets (Ctrl+Tab, Ctrl+W…) à brancher sur `editors.activateNext/Previous/closeActive` ; les boutons de la
  barre sont tous branchés. Un menu contextuel sur une étiquette (« Retirer » avec « Annuler », `NoteEditorState.removeLabel`, qui
  n'est plus appelé par l'interface) serait le moyen de retrouver le retrait direct, si l'utilisateur le veut.
- **08** : la ligne des dates lit `model.clock()` à la composition (« Modifié à 08:00 ») ; elle suit `note.modifiedTimestamp` mais pas
  le passage du temps (« à l'instant » reste tant que rien ne recompose). Les titres des onglets suivent déjà `tab.note`.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Fond d'une note sans couleur : `surface`** (comme `.pane` de la maquette et la carte de la note) au lieu de `bg` d'avant. Où :
   `background` de `NoteEditorScreen` (`NoteEditor.kt`) et `containerColor` de l'onglet (`EditorPane.kt`).
2. **Boutons de style sans sélection** : ils s'appliquent au mot du curseur (l'ancien « Sélectionner le mot » du panneau « Aa », puis
   le style, en un clic) quand le texte a le focus ; sinon ils ne font que lui rendre le focus. Les raccourcis (Ctrl+B…) restent
   sans effet sans sélection, comme avant. Les boutons sont toujours actifs (la maquette ne les grise pas), et « allumés » quand la
   sélection a le style. Où : `onSelection` (`NoteEditor.kt`).
3. **« Effacer la mise en forme »** dans le menu ⋮ (avec le même repli sur le mot) et non en 6ᵉ bouton : la maquette en a 5 et la
   barre déborde déjà à 420 dp. Où : `editorMenu`.
4. **« Lier une note »** dans le menu « Joindre… » (comme dans l'ancien « + »), présent même sans pièces jointes possibles pour une
   note. Où : `AttachButton`.
5. **Pour une liste**, les boutons de style et leur séparateur sont **cachés** (pas grisés). Où : `EditorToolbar`.
6. **« Rappel… »** quitte le menu ⋮ pour la barre ; absent dans la corbeille ; inactif pour une note neuve vide (comme l'entrée du
   menu d'avant). « Libellés… » reste dans le ⋮ en plus de la puce « + Libellé ».
7. **Couleurs** : le bouton ouvre la rangée des couleurs **sous la barre d'outils** (l'ancienne rangée, déplacée), pas un menu
   flottant ; Échap la ferme, puis l'onglet. Où : `colorsOpen`, `ColorRow`.
8. **Clic sur une étiquette du document : dialogue des étiquettes** (ce fichier le demande) ; le « Retirer » direct avec « Annuler »
   disparaît (le retrait se fait dans le dialogue, sans « Annuler »). Voir « Pour la suite » (07) pour le retrouver en menu
   contextuel.
9. **Dates** : en haut du document, sous les images, en `subtext` gris (encre de la note à 72 % sur une couleur) ; aucune ligne pour
   une note pas encore créée.
10. **Panneau étroit** (420 dp) : les boutons de gauche (annuler… lien) défilent sous ceux de la note, qui restent visibles ; un
    bouton peut être à moitié caché (`Editor_narrow_light`). Autre option : passer les styles dans un menu sous une largeur donnée.
11. **Titre compact retiré** (l'onglet porte le titre), et avec lui la progression d'une liste dans la barre quand on fait défiler.
12. **Titre d'un onglet sans titre** : première ligne du texte (premier élément d'une liste), sinon « Nouvelle note » / « Nouvelle
    liste » tant qu'elle n'est pas créée, sinon « Note vide » / « Liste vide ». Nom de fermeture « Fermer « titre » »
    (`desktop_close_tab`). Où : `tabTitle`.
13. **Focus** : annuler, rétablir, les styles et « Modifier la couleur » ne prennent pas le focus (la sélection du texte reste,
    comme avant) ; épingler, « Rappel… », « Joindre… » et ⋮ se prennent au clavier (Tab).
14. **Recherche dans la note** à la place de la barre d'outils (comme avant à la place de la barre du haut).
15. **Taille du titre** : 20 sp gardés (`titleStyle()`, choix de 01) au lieu des 30 de la maquette. **Changé en 11** : 30 sp (style `documentTitle`).
