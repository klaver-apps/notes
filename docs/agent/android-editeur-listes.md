# Éditeur de listes (Android)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`android/src/main/java/com/klaver/notes/presentation/activity/note/EditListActivity.kt` (base `EditActivity`, partagée avec
l'éditeur de notes texte) et `presentation/view/note/listitem/` (`ListManager`, `ListItemDragCallback`, `adapter/`). Les règles
des listes (`ListManager`) sont portées sur le PC (`desktop-editeur-listes`) : un changement de comportement se fait des deux
côtés, test compris.

```bash
# L'éditeur (ouverture, recyclage, glisser, replis, en cours, collage, synchro), puis la logique de ListManager
./gradlew :android:testDebugUnitTest --tests '*EditList*' --tests '*ListPaste*' --tests '*EditorFollowsSync*' \
  --tests '*EditorSearch*'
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
- **Marges** : celles des anciennes listes (8 dp à gauche des items, 4 dp à droite, 4 dp au-dessus des items et des cochés,
  `actionBarSize` à la fin de la note) sont la décoration `EditListActivity.rowsDecoration`, avec la place que le glisser
  ajoute autour des items.
- **Taille fixe** : la liste remplit l'espace entre les barres (`setHasFixedSize`) ; un changement de ses lignes ne remet
  pas en page le reste de la fenêtre. Le curseur garde 40 dp de marge (`requestChildRectangleOnScreen`, comme
  `EditorScrollView`). Le défilement rapide suit la liste par `EditorListScrollHelper` (estimation de la liste, saut par
  position).
- **`EditActivity`** passe par `contentScroller` (la vue défilante ou la liste), `contentParts` (vues teintes à la couleur de
  la note) et `noteHeaderTop` (titre et progression dans la barre du haut une fois sortis de l'écran).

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

## Mesurer

Builds de debug : sondes `NotesProbe` (logcat, `utils/Probe.kt`) : compteurs `create`, `bind`, `measure list` dans les
messages lents du thread principal, durées `list onMeasure` / `list onLayout` (avec le nombre de lignes mises en page),
cadres lents, réaction après un toucher. `Probe.totals` cumule les compteurs pour les tests (`EditListRecyclingTest` : une
liste de 300 items n'a que les lignes d'un écran, à l'ouverture et après chaque action).

```bash
adb -s $PIXEL7_SERIAL logcat -c && adb -s $PIXEL7_SERIAL logcat -v time -s NotesProbe:D
```
