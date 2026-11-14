# 17d Listes : suivre l'élément sorti de ses sous-tâches, replier en déplaçant une tâche seule

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 17c. Statut : tableau de la spec.

## Objectif

Après la 17c (validée à la main par l'utilisateur sur le Pixel 7), deux demandes sur l'éditeur de listes d'Android :

1. **Suivre l'élément sorti** : quand une sous-tâche glissée à gauche devient une tâche et descend sous sa tâche parente et toutes ses
   sous-tâches (règle de la 17c), **l'écran doit défiler** pour la garder visible et **la mettre en évidence** comme on le fait déjà quand
   on déplace une tâche parente (même effet, même durée).
2. **Replier aussi en déplaçant une tâche sans sous-tâche** : aujourd'hui, saisir une tâche qui a des sous-tâches replie les sous-tâches
   pendant le glisser ; saisir une tâche **sans** sous-tâche ne replie pas les **autres** tâches qui en ont. Attendu : saisir n'importe
   quelle tâche (niveau parent) replie les sous-tâches de toutes les tâches pendant le glisser, et tout se déplie au lâcher, comme pour une
   tâche avec sous-tâches. (Une sous-tâche saisie garde le comportement actuel.)

Reporter sur le PC (`desktop/…/editor/list/`, portage de la 11) ce qui a un sens avec la souris : même règle de repli au glisser d'une
tâche, et défilement jusqu'à l'élément sorti (Maj+Tab ou glisser à gauche).

## À lire avant de commencer

1. `CLAUDE.md` (éditeur de listes, tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Environnement de test », section « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md) et [17c](17c-android-liste-sortie-sous-tache.md)

## Tâches

1. Trouver comment Android met en évidence et fait défiler vers une tâche déplacée aujourd'hui ; réutiliser le même mécanisme après la
   sortie d'une sous-tâche (`unindentAfterTask` de la 17c), y compris quand l'élément arrive hors de l'écran.
2. Étendre le repli pendant le glisser à toute tâche saisie ; garder intacts les garde-fous de la 17c (la tâche saisie n'est jamais
   repliée, ligne reliée de nouveau, pas de réentrée dans `fitRow`) et l'état de repli enregistré dans la note (rien ne doit changer après
   le lâcher).
3. Tests Robolectric (gestes réels, comme `EditListUnindentSubtaskTest`) qui échouent avant et passent après, images Roborazzi si
   l'affichage change ; mêmes règles côté PC avec leurs tests.
4. **Installer le build debug sur le Pixel 7** (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) et vérifier les deux
   comportements dessus ; préparer une courte liste numérotée pour l'utilisateur.

## Téléphones

Deux téléphones peuvent être branchés. **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s
$PIXEL7_SERIAL` et `ANDROID_SERIAL=$PIXEL7_SERIAL` (`installDebug` sans série installerait sur les deux). Sur le Pixel 7, tout est permis
(captures, dumps, installations) ; il a des appuis fantômes de l'écran tactile ; la liste d'essai « Courses17c » y est encore.

## Hors périmètre

Toute autre amélioration des listes ; la synchro.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Les deux comportements couverts par des tests qui échouaient avant, côté Android et côté PC.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7 et les deux comportements constatés dessus.

## Actions de l'utilisateur

Vérifier sur le Pixel 7 avec la liste préparée.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications et résultats) ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Ce qui existait

- **Android, tâche déplacée** : au lâcher d'une tâche à sous-tâches, `ListItemDragCallback.settleIfDone` la met en évidence
  (`ListItemVH.highlightDrop` : fond `selection` 700 ms puis fondu 300 ms, 1 s en tout) et `fold(collapsed = false)` fait
  défiler la note de la hauteur dépliée au-dessus d'elle, pour qu'elle reste où elle est à l'écran. Rien de tel après
  `changeIsChild` : la sous-tâche sortie (17c, `unindentAfterTask`) partait sous la tâche et ses sous-tâches, souvent hors de
  l'écran, sans repère.
- **Repli au glisser** : seulement si la tâche saisie avait des sous-tâches (`draggedHasSubtasks`), Android comme PC
  (`ListDrag.start`).

### Corrections Android (`android/…/presentation/view/note/listitem/`)

1. **Suivre l'élément sorti** : `ListManager.unindentAfterTask` dit s'il a déplacé l'élément ; `changeIsChild` appelle alors
   `onItemMovedAway(id)` une fois la ligne reliée (`rebindRowOf`, après `submitList`). `ListItemAdapterBase.follow` attend que la
   liste soit disposée (`doOnPreDraw`) puis `ListItemVH.showMovedAway` : `requestRectangleOnScreen` sur la ligne (défilement doux
   de la `NestedScrollView` seulement si elle est hors de vue ; toute la liste est disposée, l'élément est trouvé même loin) et
   `highlightDrop` (même effet, même durée qu'une tâche lâchée). Glisser à gauche puis lâché sur place : attendu jusqu'à ce que
   l'élément soit reposé (`isDragging` faux), sinon la mise en évidence aurait été écrasée par le fond « soulevé » rendu à la fin
   du glisser. La dernière sous-tâche (qui reste sur place) n'est ni suivie ni mise en évidence. Annuler / rétablir : non suivi.
2. **Repli au glisser de toute tâche** : `onDragStart` replie toutes les sous-tâches dès que l'élément saisi est une tâche
   (`!item.isChild`). Garde-fous de la 17c intacts : la tâche saisie n'est jamais repliée (`holder !== viewHolder`), lignes
   reliées (`rebindRowOf`), garde de `fitRow`. Les replis enregistrés (`ListItem.collapsed`) ne changent pas : le repli du
   glisser ne touche que les vues (`collapsedIds`), une tâche repliée par l'utilisateur le reste au lâcher (testé). Au lâcher
   d'une tâche déplacée, mise en évidence aussi quand des sous-tâches se déplient autour d'elle.
3. **Défaut révélé par le point 2, corrigé** (`fold`, `NestedScrollViewItemTouchHelper.onScrolledWhileDragging`) : quand la
   note ne peut pas défiler d'autant que la hauteur repliée au-dessus de l'élément (note courte, ou en haut de la note),
   l'élément restait sous le doigt, sous sa place dans la liste refermée ; les éléments entre les deux comptaient comme
   « passés » et la tâche, lâchée sans bouger, atterrissait plus bas (vu en test : « Call the bank » lâchée sur place passait
   après « Post office »). Le défaut existait déjà pour une tâche à sous-tâches sous une autre tâche à sous-tâches dans une
   note courte ; la 17d le rendait courant. Désormais le départ du glisser est décalé de toute la hauteur repliée : l'élément
   est montré à sa place, sous le doigt si la note a pu défiler d'autant, un peu au-dessus sinon (comme on le voit dans
   `03_task_dragged.png`).
4. **Ombre restée sur une ligne lâchée** (vu par le test du glisser à gauche) : la fin de l'animation qui repose l'élément
   (`withEndAction { elevation = 0 }`) n'est pas jouée si l'animateur de la liste l'annule pour animer le déplacement de la
   ligne (sous-tâche lâchée sur place, partie après sa tâche) : la ligne gardait une élévation de 16,5 (ombre). Corrigé :
   `layingDown`, un écouteur qui remet l'élévation à 0 à la fin **ou** à l'annulation.

### Corrections PC (`desktop/…/editor/list/`)

1. **Défilement jusqu'à l'élément sorti** (Maj+Tab, glisser à gauche lâché sur place) : `ListEditorState.changeIsChild` publie
   `movedAway` (`ItemRevealRequest`) quand l'élément a changé de place ; `ItemRow` le ramène à la vue (`bringIntoView`, comme la
   recherche). Pas de mise en évidence : le PC n'en a pas au lâcher d'une tâche non plus (voir « Choix »).
2. **Repli au glisser de toute tâche** : `ListDrag.start` replie dès que l'élément est une tâche.
3. **Même défaut que le point 3 d'Android, en pire** (le PC ne défilait pas du tout) : l'élément restait sous le pointeur,
   sous sa place, et passait les éléments entre les deux. `ListDrag` le montre à sa place (`foldedHeightAbove`, `grab`) et
   demande à la note de défiler d'autant (`scrollRequest`, cible de défilement, `onListMoved` qui suit aussi le défilement que
   la note fait d'elle-même en raccourcissant) ; au lâcher, défilement de la hauteur dépliée au-dessus de l'élément, comme
   Android.

### Tests (ont échoué avant, passent après)

| Test | Avant (code d'avant, tests nouveaux) |
| --- | --- |
| Android `EditListUnindentSubtaskTest.a subtask swiped left out of sight is followed and highlighted` (20 sous-tâches, glissement réel par `SwipeDrawer`) | « scrolled » : la note ne défilait pas |
| — `a subtask dragged left and dropped in place is followed and highlighted once it settles` (vrais `MotionEvent`, vers la gauche, lâché sur place ; plus d'ombre) | « scrolled » |
| — `a task without subtasks dragged folds all the subtasks, unfolded once dropped` (+ image `03_task_dragged.png`, replis enregistrés inchangés) | « Milk folded » |
| — `a task without subtasks dragged up passes over a task with its subtasks, not among them` | posée en sous-tâche entre « Eggs » et « Butter » |
| — `the subtask swiped left and picked up stays shown…` (17c, attente changée : les sous-tâches de « Market » se replient ; image `01` réenregistrée) | « Milk folded » |
| — `a task without subtasks picked up and let go stays where it is, between two tasks` (garde-fou du point 3) | vert avant (rien ne se repliait) ; rouge avec le seul point 2 |
| — `a task folded by the user stays folded…`, `the last subtask swiped left stays where it is, without being highlighted` | garde-fous (verts avant) |
| PC `ListEditorScreenTest.aSubtaskUnindentedWithShiftTabOutOfViewIsBroughtIntoView` (24 sous-tâches, focus gardé) | rouge |
| — `aSubtaskDraggedLeftAndDroppedInPlaceOutOfViewIsBroughtIntoView` (souris) | rouge |
| — `aTaskWithoutSubtasksDraggedFoldsAllTheSubtasksUnfoldedOnceDropped` (pastilles, lâché sur place sans changement, replis enregistrés inchangés ; couvre aussi le point 3 du PC) | rouge |
| — `aTaskWithoutSubtasksDraggedUpPassesOverATaskWithItsSubtasks` | posée en sous-tâche de « Marché » |

Images : Android `EditListUnindentSubtaskTest/01_unindented_dragged.png` (réenregistrée : « Market » replié, « 3 subtasks »),
`02_unindented_followed.png` (nouvelle : note défilée jusqu'à « Item 2 » sous « Item 20 » et « + Subtask »),
`03_task_dragged.png` (nouvelle) ; PC `List_dragging_indented_dark.png` (réenregistrée : « Appeler la banque » glissée, sous-tâches
de « Marché » et « Fromage » repliées avec leurs pastilles). Regardées.

Robolectric : une animation (`ObjectAnimator`) va à son terme en un seul `idleFor` (le Choreographer avance l'horloge à chaque
image) ; la mise en évidence est donc vérifiée à chaque image (`OnPreDrawListener`), pas après coup.

### Vérifications (JBR)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm --continue`
  → **BUILD SUCCESSFUL** : Android **776 tests, 0 échec** (769 avant : +7), `:desktop` **693 tests, 0 échec** (689 avant : +4),
  images des deux côtés vérifiées, `checkArdoiseSources` et ktfmt verts.
- Relancés seuls ensuite (tests sensibles au temps et listes) : Android `EditListCheckedSubtasksTest`, `DevicesViewModelTest`,
  `EditList*` (31 tests), `:desktop` `MainModelTest`, `*transport*`, `*editor.list*` (189 tests) → verts ; `ktfmtCheck` vert
  après la dernière retouche (KDoc).
- Preuve « rouge avant » : tests nouveaux lancés sur le code de production d'avant (seul `ListItemVH.highlighted` ajouté pour
  compiler côté Android) : 5 rouges Android, 4 rouges PC (tableau ci-dessus).

### Pixel 7 (`$PIXEL7_SERIAL`)

- `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` → « Installed on 1 device » (seul le Pixel 7 était branché, vérifié par
  `adb devices -l`). Aucune commande vers le Pixel 9a.
- **Vérification à l'écran non faite par moi** : le vidage de l'interface (`uiautomator dump`) a été refusé par le contrôle des
  permissions de la session ; je ne l'ai pas contourné (ni capture, ni pilotage à l'aveugle). Les deux comportements sont donc à
  constater par l'utilisateur (liste ci-dessous). Les tests Robolectric jouent les vrais gestes dans la vraie activité.
- Préparé : la liste « **Essai17d** » sur le Pixel 7 (« Marché » et 18 sous-tâches « Article 1 » à « Article 18 », « Banque »,
  « Fromagerie » avec « Comté » et « Brie », « Poste »), créée par `SyncDebugReceiver` (build debug seulement), structure
  vérifiée par sa commande `dump`. Pour cela, `create` accepte désormais `>` en tête d'une ligne pour une sous-tâche
  (`android/src/debug/…/SyncDebugReceiver.kt`). L'ancienne liste « Courses17c » n'est pas touchée.

### Fichiers

Android : `ListManager.kt`, `ListItemDragCallback.kt`, `adapter/ListItemAdapterBase.kt`, `adapter/ListItemVH.kt`,
`androidx/recyclerview/widget/NestedScrollViewItemTouchHelper.kt` (doc), `src/debug/…/SyncDebugReceiver.kt`, test
`EditListUnindentSubtaskTest.kt`, 3 images. PC : `editor/list/ListEditor.kt`, `editor/list/ListEditorState.kt`, test
`ListEditorScreenTest.kt`, 1 image. Commons non modifié, aucun outil installé, `ListManager` du PC inchangé (la règle de
sortie de la 17c ne bouge pas, seul l'écran suit l'élément).

### Statut

`done` (code, tests, build installé sur le Pixel 7) ; constat à l'écran à faire par l'utilisateur.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications à faire par l'utilisateur sur le Pixel 7** (build de la 17d installé, liste « Essai17d » prête) :

1. Ouvrir Notes, onglet « Lists », ouvrir « Essai17d » → « Marché » et ses sous-tâches « Article 1 » à « Article 18 »
   (décalées), puis « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste » (plus bas, hors de l'écran).
2. En haut de la liste, glisser « Article 2 » vers la gauche → l'écran défile tout seul jusqu'à « Article 2 », maintenant
   **sous « Article 18 » et « + Subtask »**, au niveau de « Marché » ; sa ligne est mise en évidence (fond coloré environ
   1 s, puis fondu), comme une tâche déplacée.
3. Remonter en haut, saisir « Article 3 » par sa poignée, le déplacer un peu vers la gauche **sans le monter ni le
   descendre**, le lâcher → même chose qu'au point 2 : l'écran le suit sous « Article 18 », mis en évidence, et la ligne n'a
   plus d'ombre ensuite.
4. Glisser « Article 18 » (la dernière sous-tâche) vers la gauche → il reste à sa place, en tâche, sans défilement ni mise
   en évidence.
5. Saisir « Banque » (tâche sans sous-tâche) par sa poignée → pendant le glisser, les sous-tâches de **toutes** les tâches
   se replient (« Marché » et « Fromagerie » montrent « N subtasks »), « Banque » reste visible sous le doigt ou juste
   au-dessus.
6. La lâcher sans la déplacer → tout se déplie, rien n'a changé de place.
7. Saisir « Poste » et la monter au-dessus de « Fromagerie » puis la lâcher → « Poste » passe avant « Fromagerie » et ses
   sous-tâches (jamais au milieu de « Comté » / « Brie »), tout se déplie, « Poste » est mise en évidence.
8. Replier « Fromagerie » (chevron), puis glisser « Banque » et la lâcher → « Fromagerie » reste repliée.
9. Toucher « Annuler » plusieurs fois → chaque changement est défait, sans fermeture de l'app.
10. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

**Résultat (ajouté par l'orchestrateur, 2026-11-13)** : points 1 à 4 et 6 bons. Défauts relevés par l'utilisateur, confiés à la
[17e](17e-android-liste-glisser-replie.md) : au point 5 et au point 7, la tâche saisie quitte le doigt quand les sous-tâches se replient
(elle part en haut de l'écran, le glisser n'a plus d'effet, il faut lâcher et recommencer) ; au point 7, « Fromagerie » garde son chevron
« déplié » sans montrer ses sous-tâches (deux appuis sur le chevron pour les revoir) ; point 8 bon sauf le défaut du point 5 ; point 9 :
« Annuler » marche mais ouvre le clavier à chaque fois.

Côté PC (au moment de la revue, fenêtre d'essai) : Maj+Tab sur une sous-tâche en haut d'une longue liste → la note défile
jusqu'à elle ; glisser une tâche sans sous-tâche → toutes les sous-tâches se replient.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Défilement seulement si nécessaire** : la note ne défile que si l'élément sorti est (en partie) hors de vue, et juste
   assez pour le montrer (défilement doux) ; la mise en évidence a lieu dans tous les cas où l'élément a changé de place.
   Pas pour la dernière sous-tâche (elle reste sur place), ni pour annuler / rétablir.
2. **Mise en évidence au lâcher d'une tâche sans sous-tâche** : désormais aussi, quand des sous-tâches se déplient autour
   d'elle (avant : seulement une tâche à sous-tâches).
3. **Note qui ne peut pas défiler assez** (note courte, haut de la note) : la tâche saisie est montrée à sa place dans la
   liste refermée, donc un peu au-dessus du doigt, au lieu de rester sous le doigt en passant par-dessus les éléments du
   dessous (défaut d'avant, voir les notes, point 3). Même règle sur le PC.
4. **Repli et indentation** : une tâche sans sous-tâche glissée vers la droite pendant le repli ne peut plus se poser au
   milieu des sous-tâches d'une autre ; elle devient la dernière sous-tâche de la tâche au-dessus (après ses sous-tâches
   repliées). Remplace le choix 5 de la 17c.
5. **PC : défilement sans mise en évidence** (le PC ne met pas en évidence une tâche lâchée non plus) ; il défile aussi
   pour garder la tâche glissée sous le pointeur pendant le repli et au lâcher, comme Android.
6. **Outil de debug** : `SyncDebugReceiver create` accepte `>` en tête de ligne pour une sous-tâche (build debug seulement),
   pour préparer la liste d'essai sans 20 gestes à la main.
