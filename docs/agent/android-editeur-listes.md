# Éditeur de listes (Android)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`android/src/main/java/com/klaver/notes/presentation/activity/note/EditListActivity.kt` (base `EditActivity`, partagée avec
l'éditeur de notes texte) et `presentation/view/note/listitem/` (`ListManager`, `ListItemDragCallback`, `adapter/`). Les règles
des listes (`ListManager`) sont portées sur le PC (`desktop-editeur-listes`) : un changement de comportement se fait des deux
côtés, test compris.

```bash
# L'éditeur (ouverture, recyclage, glisser, replis, en cours, collage, synchro), puis la logique de ListManager
./gradlew :android:testDebugUnitTest --tests '*EditList*' --tests '*ListPaste*' --tests '*EditorFollowsSync*' \
  --tests '*EditorSearch*'   # EditListScrollbarTest : barre de défilement
./gradlew :android:testDebugUnitTest --tests '*listmanager*'
```

## Une seule liste qui recycle ses lignes

Toute la note défile dans **une seule `RecyclerView`** (`R.id.MainListView`, `view/misc/EditorListView`), qui ne crée, ne
lie et ne met en page que les lignes à l'écran. Avant, la liste des items et celle des cochés étaient dans la vue défilante
de la note (`EditorScrollView`) : mesurées sans limite, elles créaient et mettaient en page **toutes** leurs lignes, à
l'ouverture (environ 15 ms par ligne) et à chaque action (une à deux mises en page complètes), deux à trois fois plus lentes
avec un service d'accessibilité ou d'autofill.

- **Les parties de la note sont des lignes** (`ConcatAdapter` de `EditListActivity.rows`, dans l'ordre) : l'en-tête
  (`R.id.NoteHeader` : images, titre, rappel, fichiers, progression, étiquettes), les items (`ListItemAdapter`), le pied
  (`R.id.ListFooter` : « Ajouter un élément », en-tête et actions de la section des cochés), les items cochés
  (`CheckedListItemAdapter`, **seulement quand la section est dépliée** : `showCheckedRows`), les enregistrements
  (`R.id.AudioLayout`). Ces trois vues sont celles d'`activity_edit.xml` (dans la vue défilante pour une note texte),
  montrées chacune par un `ViewRowAdapter`. Jamais `onFailedToRecycleView = true` sur un adaptateur de ces lignes : le
  `ConcatAdapter` oublie alors la ligne que la liste garde de côté, et plante quand il la remontre.
- **Positions** : celles des items (`ListManager`, `bindingAdapterPosition` des lignes) ne sont pas celles de la liste (l'en-tête
  vient avant). Passer par `ListRows.kt` (`positionInList`, `rowOf`, `rowsOf`), jamais `absoluteAdapterPosition` ni
  `findViewHolderForAdapterPosition(positionDeL'item)`.
- **Une ligne peut ne pas être mise en page** (hors de l'écran) : `ListManager.withRow` fait défiler la liste jusqu'à
  l'item puis agit (focus après « Entrée », « Annuler », collage, restauration), `ListItemAdapterBase.follow` de même
  (item désindenté parti plus bas), la recherche fait `scrollToItem` après `reveal` (déplie la tâche, les sous-tâches
  cochées ou la section des cochés qui cachent le résultat). La recherche (`EditActivity`, partagée avec les notes texte)
  va au premier résultat à chaque lettre tapée et à chaque flèche, même à la même position (« 1/1 ») :
  `goToSearchResult`, jamais d'après `Search.resultPos`, qui n'émet pas deux fois la même valeur. Le clavier s'ouvre
  une fois la fenêtre revenue au premier plan (`doOnWindowFocus`) : lancée du menu « Plus d'options », la recherche le
  demandait pendant que la feuille avait encore le focus, et il l'ignorait (`EditorSearchTest`). Ne pas décider d'après l'absence d'une ligne
  (`moveFocusToNext` regarde les items).
- **Items repliés jamais mis en page** : `androidx/recyclerview/widget/EditorLayoutManager.java` (en Java : `layoutChunk` est
  package-private, avec un type package-private) saute les positions cachées (`ListItemAdapterBase.isHidden` : sous-tâches
  d'une tâche repliée, sous-tâches cochées repliées, sous-tâches repliées pendant le glisser d'une tâche). Avant une
  animation, la « pré-mise en page » reprend ce que la dernière mise en page a sauté (`hiddenBefore`).
- **Badge d'une tâche repliée** (`ListItemVH.updateSubtaskBadge`) : le nombre de ses sous-tâches non cochées (à faire et
  en cours), aucun si toutes sont cochées (11/12/2026) ; pendant le glisser (`dragFolded`), le total, toutes bougent avec
  elle. Une sous-tâche cochée ou décochée sous sa tâche repliée (annuler, synchro, widget) ne fait pas re-lier la ligne de
  la tâche (le diff ne compare que texte, niveau et case) : le compte arrive par `decorate` (`showFoldSubtasks`), relancé
  à chaque changement de la liste (`refreshAddSubtask`). Tests : `EditListCheckedSubtasksTest`,
  `EditListDragTaskTest.while a task is dragged…`.
- **« En cours depuis » d'une sous-tâche** (`ListItemVH.updateInProgressSince`) : seulement quand son texte a le focus
  (11/12/2026 ; une tâche le montre toujours) ; caché, la case le dit aux lecteurs d'écran (`stateDescription` « In progress
  since 9:40 », sinon « In progress »). La ligne change de hauteur au focus : la barre de défilement suit (la mise en page
  relance `EditorScrollMetrics`), test `EditListInProgressTest`.
- **Marges** : celles des anciennes listes (8 dp à gauche des items, 4 dp à droite, 4 dp au-dessus des items et des cochés,
  `actionBarSize` à la fin de la note) sont la décoration `EditListActivity.rowsDecoration`, avec la place que le glisser
  ajoute autour des items.
- **Taille fixe** : la liste remplit l'espace entre les barres (`setHasFixedSize`) ; un changement de ses lignes ne remet
  pas en page le reste de la fenêtre. Le curseur garde 40 dp de marge (`requestChildRectangleOnScreen`, comme
  `EditorScrollView`). Barre de défilement : section suivante.
- **`EditActivity`** passe par `contentScroller` (la vue défilante ou la liste), `contentParts` (vues teintes à la couleur de
  la note) et `noteHeaderTop` (titre et progression dans la barre du haut dès que le titre est sorti de l'écran, sans
  attendre la progression comme avant A1 de 21f ; une liste sans titre attend sa progression ; `updateCompactHeader`,
  test `EditListScrollingTest`). Le PC n'a pas l'équivalent pour le titre (il est dans l'onglet), seulement la progression.

## Barre de défilement

La liste ne met en page que les lignes à l'écran : la hauteur de la note n'est pas connue d'avance. Les estimations de
`LinearLayoutManager` (lignes à l'écran supposées aussi hautes que leur moyenne, items repliés comptés comme des lignes)
changeaient avec les lignes à l'écran : le pouce sautait en arrière quand l'en-tête de la note ou une ligne longue entrait ou
sortait, n'arrivait pas en bas avec une tâche repliée, et tiré, emmenait la liste par sauts de position.

- **Hauteur de la note** (`view/misc/EditorScrollMetrics`, appelé par `computeVerticalScrollOffset/Range/Extent` d'
  `EditorLayoutManager`) : chaque ligne mise en page garde sa hauteur, par identité (`EditListActivity.rowKey` : sorte de
  ligne et `id` de l'item ; elle suit l'item déplacé, coché, replié) ; une ligne jamais vue vaut la moyenne des lignes vues de
  sa sorte (items, cochés, en-tête...) ; un item replié vaut 0. Juste en haut, en bas, et partout une fois toutes les lignes
  vues ; mémoire perdue si la largeur change. `canScrollVertically` en dépend aussi.
- **Pouce** (`view/misc/EditorListScrollHelper`, `FastScroller.ViewHelper` de `me.zhanghai.android.fastscroll`) : quand la
  liste défile (`EditorLayoutManager.getScrolled`), le pouce avance de sa part du chemin restant jusqu'au bout (ou jusqu'en
  haut) selon l'estimation du moment : il avance toujours dans le sens du défilement, sans saut, et arrive au bout avec la note,
  même quand l'estimation se corrige en route. Sans défilement (repli, item coché, ajout), il bouge d'autant que l'estimation.
  Sa taille est fixe (48 dp, `ScrollThumbDrawable`).
- **Pouce tiré** (`scrollTo`) : à moins de deux écrans, la liste défile de la part du chemin restant que le doigt a parcourue
  (`scrollBy` : lignes intermédiaires mises en page, mouvement continu) ; plus loin, saut à la ligne que l'estimation place là
  (`EditorLayoutManager.scrollToOffset`). Le pouce reste sous le doigt (`jumpedAtLayout` après un saut).
- **Limite connue** : tant que des lignes n'ont pas été vues, la position du pouce est une estimation (le saut lointain peut
  tomber à quelques pour cent de la place réelle, la hauteur estimée se corrige en début de défilement d'une liste aux lignes
  très inégales) ; le pouce reste continu.

```bash
./gradlew :android:testDebugUnitTest --tests '*EditListScrollbarTest*'
```

## Glisser

Les lignes ne bougent pas pendant le glisser : celles que l'item passe glissent de côté (translation), le déplacement est fait
au lâcher (`ListItemDragCallback`). Avec le recyclage :

- `EditorLayoutManager.keptView` garde la ligne de l'item glissé (et celles entre elle et l'écran) mise en page quand la liste
  défile loin d'elle : le `ItemTouchHelper` arrête un glisser dont la ligne est recyclée.
- Le glisser d'une tâche replie **toutes** les sous-tâches de la liste (pas seulement celles à l'écran) : la liste se resserre,
  la ligne glissée reste en place (`keepInPlace` : `scrollToPositionWithOffset`) ; si la liste ne peut pas défiler d'autant
  (près du début ou de la fin), la place manquante (`roomAbove`, `roomBelow`) est ajoutée par la décoration de l'en-tête ou du
  pied, puis la liste est remise en page avant d'être dessinée.
- `androidx/recyclerview/widget/ListItemTouchHelper` fait défiler la liste près de ses bords, d'après la place où l'item est
  montré (une sous-tâche reste parmi celles de sa tâche). Les bornes d'une sous-tâche (`siblingBounds`) ne viennent que de la
  première et de la dernière sous-tâche de sa tâche **si leur ligne est mise en page** : sinon elles sont hors de l'écran, pas
  de borne de ce côté (comme `itemsArea` pour une tâche). Bornée par les lignes mises en page, une sous-tâche glissée vers le
  haut ne dépassait pas la première ligne au-dessus de l'écran, et le défilement s'arrêtait (`EditListDragScrollTest`).

## Flèches tapées

`->`, `=>`, `<-`, `<->`, `<=>` tapés deviennent `→`, `⇒`, `←`, `↔`, `⇔` dès leur dernier caractère (règles communes avec le PC :
`TypedArrows` de `:shared`), dans les items (`createListTextWatcherWithHistory(typedArrows = true)` de `ListItemVH`) comme dans
le titre et le texte d'une note ou d'un document (`initHistory(typedArrows = typesArrows)` d'`EditActivity` et
`EditNoteActivity` ; pas l'éditeur de fichiers texte, `EditTextPlainActivity`). Les deux watchers de `UiExtensions.kt`
remplacent l'alias dans `afterTextChanged` (`view/misc/TypedArrowReplacement.kt`, `replaceTypedArrow`) sous leur propre garde
`replacingArrow` : jamais retirer puis remettre un `TextWatcher` dans son rappel (`TextView` parcourt sa liste sans la copier,
le watcher serait rappelé). Puis ils poussent une seconde modification : « Annuler » redonne l'alias tapé, le curseur après
(pour un item, `ListManager.changeText(cursorBefore = …)` : le champ montre déjà la flèche quand l'état d'avant est lu).

- Seulement un caractère tapé (`TypedArrows.typedAt`, d'après le texte et la sélection d'avant) : pas un texte reçu (collage,
  glisser, « Scan » : `EditTextWithWatcher.receivingContent`, levé pendant `onReceiveContent`), pas un texte posé par l'app
  (`setText`, `changeText` : sans watcher), ni en chasse fixe (`TypefaceSpan` « monospace ») ; les autres spans suivent
  (`SpannableStringBuilder.replace`).
- **Clavier** : un mot en composition (région de composition de Gboard) qui touche l'alias est terminé
  (`BaseInputConnection.removeComposingSpans`) et le clavier relancé (`restartInput`, posté après la modification du clavier) ;
  encore en composition, sa lettre suivante remettrait le mot qu'il a, alias compris. Les tests tapent par l'`InputConnection`
  (`commitText`, `setComposingText`), pas avec un vrai Gboard : le comportement avec Gboard se vérifie sur le Pixel 7.

```bash
./gradlew :android:testDebugUnitTest --tests '*TypedArrowsEditorTest*'
```

## Mesurer

Builds de debug : sondes `NotesProbe` (logcat, `utils/Probe.kt`) : compteurs `create`, `bind`, `measure list` dans les
messages lents du thread principal, durées `list onMeasure` / `list onLayout` (avec le nombre de lignes mises en page),
cadres lents, réaction après un toucher. `Probe.totals` cumule les compteurs pour les tests (`EditListRecyclingTest` : une
liste de 300 items n'a que les lignes d'un écran, à l'ouverture et après chaque action).

```bash
adb -s $PIXEL7_SERIAL logcat -c && adb -s $PIXEL7_SERIAL logcat -v time -s NotesProbe:D
```
