# Éditeur de listes (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/editor/list/`. Les règles sont un **portage du `ListManager` d'Android**
(`ListManager.kt`, `ListItem.kt` : mêmes fonctions, mêmes positions, mêmes `order`, sans les vues) ; ses tests sont ceux d'Android,
portés (`ListManager*Test`, `ClosingCheckedSubtasksTest`). Un changement de comportement des listes se fait des deux côtés, test
compris. `ListEditorState` (ce que l'écran montre et demande, focus, replis, recherche) et `ListEditor.kt` (l'écran,
glisser-déposer `ListDrag`) ; `NoteEditorState.list` les relie à la note (historique `ListStep`, enregistrement, fusion).

```bash
# Logique (tests d'Android portés, dont la cohérence aléatoire), écran (souris, clavier), images List_* (clair, sombre)
./gradlew :desktop:test --tests '*editor.list*' --tests '*NoteEditorListTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*ListEditorScreenshotTest*'
```

- **Élément vide** (sous-étape 28) : un élément sans texte n'est pas un élément de la note, des deux côtés : il n'est jamais
  enregistré ni envoyé (`ListEditorState.noteItems`, comme `NoteModel.getBaseNote` d'Android ; sauf une tâche vide qui a des
  sous-tâches), et celui qu'on est en train d'écrire reste à l'écran, avec le curseur, quand une version de l'autre appareil
  est montrée (`ListEditorState.load`, `ListManager.load` d'Android). Après une telle version, le curseur reste dans son
  élément (retrouvé par son texte, son niveau et son rang), pas à sa place d'avant.
- **Note.items** reste dans l'ordre de la liste : `openList` le met comme Android l'enregistre (`storedLayout`, puis `init`
  et `splitByChecked`), `toNoteItems` le remet dans l'ordre (comme `toNote()`). Une liste ouverte puis fermée sans changement
  n'est pas réécrite.
- **Tri des éléments cochés** : `ListItemSort` (trois valeurs d'Android) ; fixe à la valeur par défaut d'Android
  (`ListItemSort.DEFAULT`, passé à `NoteEditorState(listSorting = …)`), comme sur Android où ce n'est plus un réglage.
- **Clavier** (dans un élément) : Entrée (élément après), Retour arrière dans un élément vide (supprimé), Tab / Maj+Tab
  (indenter, désindenter), Alt+↑ / Alt+↓ (déplacer), Ctrl+Entrée (cocher), ↑ / ↓ (élément précédent, suivant). Souris : poignée
  (survol) pour glisser, décalage latéral pour indenter (une tâche seulement sur place : déplacée, elle reste une tâche, comme sur
  Android, sous-étape 17f).
- **État « en cours »** (`design/listes-en-cours-plan.md`) : `NoteItem.startedTimestamp` (en cours ⇔ non nul et non coché),
  `ListManager.cycleInProgress` des deux côtés. Clic droit sur la case (`LIST_BOX_TAG`, l'appui long d'Android), aussi sur un
  item coché ; **pas de raccourci clavier**. Cocher garde l'heure de début ; décocher, par la case comme par le clic
  droit ou « Tout décocher », remet à faire (décision du 11/12/2026 ; avant, la case remettait en cours), la tâche décochée
  à cause de sa sous-tâche aussi. Avec le tri automatique, une sous-tâche en cours remonte en tête de sa tâche
  (`sortChildrenByState` : en cours, à faire, cochées). Une tâche s'**affiche** en cours tant qu'une de ses sous-tâches l'est (`shownInProgressSince`,
  calculé, rien d'enregistré). « En cours depuis » d'une **sous-tâche** : seulement quand le pointeur est sur sa ligne ou
  qu'elle a le curseur (11/12/2026 ; une tâche le montre toujours), pas sur les lignes que survole un glisser (leur hauteur
  changerait sous lui ; la ligne glissée le garde) ; la case dit « En cours » dans tous les cas. Hauteurs des lignes pour le
  glisser : mesurées à chaque changement (`onSizeChanged`). Test `ListEditorScreenTest.theLineInProgressSince…`. Case : `ArdoiseIcons.CheckBoxInProgress` (drawable `ardoise_ic_check_box_in_progress` d'Android) ;
  « En cours depuis » par `SystemFormats`, sur l'horloge de l'éditeur. Tests : `ListManagerInProgressTest`,
  `ListEditorScreenTest.aRightClick…`, images `List_in_progress_*`.
- **Badge d'une tâche repliée** : le nombre de ses sous-tâches non cochées (à faire et en cours, `ListRow.openSubtaskCount`),
  aucun badge si toutes sont cochées (11/12/2026) ; pendant le glisser d'une tâche, le nombre de toutes ses sous-tâches
  (`subtaskCount`), qui bougent avec elle. Le chevron décrit toujours le repli avec le total. Tests :
  `ListEditorStateTest.theBadgeOfAFoldedTask…`, `ListEditorScreenTest.theBadgeOfAFoldedTask…`, image `List_task_folded_light`.
- **Flèches tapées** dans un élément (`->` donne `→`… ; règles et limites : [desktop-editeur](desktop-editeur.md), « Flèches
  tapées ») : `ListEditorState.onTextChange` pousse la frappe, puis `replaceArrow` un `ListStep` à part (`textKind` OTHER, jamais
  fusionné avec la frappe) : Ctrl+Z redonne l'alias, le curseur après. Le collage est reconnu par `EditorPastes` (celui de
  `NoteEditorState`, passé à `ListEditorState`). Android de même (`createListTextWatcherWithHistory(typedArrows = true)`,
  `ListManager.changeText(cursorBefore)`). Tests : `TypedArrowsStateTest.anAliasTypedInAnItem…`,
  `TypedArrowsScreenTest.anAliasTypedInAnItem…`, `aPasteKeepsItsAliases`.
- Détails (choix, limites) : `archive/app-linux-synchro/11-desktop-editeur-listes.md` ; corrections des listes faites des deux côtés :
  `17c` à `17f`.
