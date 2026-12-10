# 17f Listes : une tâche déplacée ne devient pas une sous-tâche par un écart du doigt

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (comme les 17c à 17e, même code de glisser). Dépend de : 17e. Statut : tableau de la spec.

## Objectif

L'utilisateur a validé la [17e](17e-android-liste-glisser-replie.md) sur le Pixel 7, sauf ce point (liste « Essai17d ») : quand il saisit
une **tâche** (niveau parent, par exemple « Banque ») par sa poignée pour la **déplacer** vers le haut ou le bas, il suffit que le doigt
dévie un peu **vers la droite** pour qu'elle soit insérée comme **sous-tâche** d'une autre tâche. Il demande de **désactiver** cela :
pendant le déplacement d'une tâche, un écart horizontal ne la transforme jamais en sous-tâche ; elle reste une tâche et se pose entre
deux tâches (jamais au milieu des sous-tâches d'une autre, comme le prévoient déjà les 17c à 17e).

Ce qui ne change pas :

- Faire d'une tâche une sous-tâche reste possible par le geste prévu pour cela **sans déplacement** (glisser vers la droite sur place,
  tel qu'il existe aujourd'hui), à vérifier et à garder.
- Les sous-tâches saisies gardent leur comportement actuel (y compris la sortie vers la gauche de la 17c et la 17d).
- Ce choix remplace le choix 4 de la 17d (« une tâche glissée vers la droite pendant le repli devient la dernière sous-tâche de la tâche
  au-dessus ») : le noter dans « Choix à vérifier ».

Sur le PC (`desktop/…/editor/list/`), où un décalage latéral pendant le glisser indente aussi (sous-étape 11) : appliquer la même règle
aux tâches déplacées à la souris, en gardant Tab et le geste latéral **sans déplacement** vertical s'il existe ; le noter.

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue**), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md), [17c](17c-android-liste-sortie-sous-tache.md),
   [17d](17d-android-liste-defilement-repli.md) et [17e](17e-android-liste-glisser-replie.md)

## Tâches

1. Test Robolectric avec de vrais gestes (comme `EditListDragTaskTest`) : saisir « Banque », la déplacer avec un léger écart à droite,
   la lâcher → aujourd'hui elle devient sous-tâche (le test doit **échouer** avant la correction) ; après, elle reste une tâche, entre
   deux tâches. Tests garde-fous : le geste d'indentation sur place marche toujours ; les comportements des 17c à 17e restent verts.
2. Corriger au plus simple ; même règle et mêmes tests côté PC.
3. Suite complète, installation sur le Pixel 7 seulement, liste « Essai17d » remise à son état de départ, courte liste numérotée pour
   l'utilisateur.

## Téléphones

**Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s $PIXEL7_SERIAL` et
`ANDROID_SERIAL=$PIXEL7_SERIAL`. Le garde-fou peut refuser `uiautomator dump` ou une capture : ne pas le contourner ; le récepteur de
debug (`dump`, `>` pour une sous-tâche) et logcat restent possibles.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Test rouge avant, vert après (Android et PC) ; garde-fous verts.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7.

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

<!-- rempli par le sous-agent -->

### Cause

- **Android** (`ListItemDragCallback.updateIndent`) : une tâche sans sous-tâche saisie par sa poignée était indentée dès que le doigt
  passait d'une demi-indentation (16 dp) à droite de l'endroit où elle avait été saisie, **quel que soit le déplacement vertical**.
  Au lâcher, `ListManager.finishMove(indented = true)` en faisait une sous-tâche de l'élément au-dessus de sa nouvelle place
  (« Poste » montée au-dessus de « Fromagerie » → sous-tâche de « Banque » ; « Banque » descendue sous « Fromagerie » → dernière
  sous-tâche de « Fromagerie ») ; ramenée à sa place, `changeIsChild` en faisait la dernière sous-tâche de « Marché ». La règle ne
  gardait à son niveau qu'une **sous-tâche** déplacée d'abord vers le haut ou le bas (`movedInTask`), pas une tâche.
- **PC** (`ListDrag.update`, portage) : même chose à la souris.

### Correction Android (`android/…/listitem/ListItemDragCallback.kt`)

1. **`movedTask`** : une tâche saisie est « déplacée » dès que le doigt est à plus de la moitié de sa hauteur de sa place (même seuil
   que `movedInTask` pour une sous-tâche) **ou** qu'elle a dépassé un autre élément (éléments écartés : utile pour une tâche sur
   plusieurs lignes, qui dépasse une tâche d'une ligne avant la moitié de sa propre hauteur). Dès lors, et jusqu'au lâcher, elle
   n'est plus indentée, même montrée indentée juste avant (elle revient au niveau des tâches, avec le petit retour haptique).
2. **`onDrop`** : une tâche lâchée ailleurs se pose en tâche (`indented = false`), même lâchée avant que la liste ait dessiné le
   mouvement qui lui a fait dépasser un élément.
3. **Décalage animé au changement d'indentation** (et non plus « tant que la vue n'y est pas ») : une indentation montrée puis
   retirée entre deux images laissait l'animation aller jusqu'à l'indentation (vu par le test du doigt en diagonale : la tâche
   restait montrée décalée alors qu'elle se posait en tâche).

Inchangés : glissement de la ligne vers la droite (`SwipeDrawer` → `changeIsChild`), poignée tirée vers la droite **sur place**
(`onDragEnd` → `changeIsChild`), sous-tâches (`movedInTask`, `leftTask`, sortie à gauche des 17c / 17d), `ListManager` (ses règles
servent encore à une sous-tâche sortie à gauche puis déplacée).

### Correction PC (`desktop/…/editor/list/ListEditor.kt`, `ListDrag`)

Même règle : `movedTask` (écart compté depuis la place de la tâche dans la liste refermée, `pointerY - grab - dragged.top` : pas
`pointerY - startY`, la note défilant au repli des sous-tâches) ou élément dépassé ; `drop` pose en tâche une tâche lâchée
ailleurs. Tab / Maj+Tab et la poignée tirée à droite sans déplacement vertical inchangés. L'image
`List_dragging_indented_dark.png` montrait une tâche descendue puis tirée à droite (elle resterait désormais une tâche) : le test
la tire maintenant à droite sur place (sous « Marché » replié), image réenregistrée et regardée.

### Tests (rouges avant, verts après)

Android `EditListDragTaskTest` (vrais gestes envoyés à la fenêtre, liste « Essai17d ») ; sur le code d'avant (3f625d98), échec
« montrée indentée » (88 px) puis, sans cette vérification, la tâche posée en sous-tâche (`>Banque`, `>Poste`) :

| Test | Avant |
| --- | --- |
| `a task moved down, the finger drifting right, stays a task between two tasks` | `>Banque` sous-tâche de « Fromagerie » |
| `a task moved up, the finger drifting right, stays a task between two tasks` (geste de l'utilisateur) | `>Poste` sous-tâche de « Banque » |
| `a task moved and brought back to its place, the finger drifting right, stays a task` | `>Banque` sous-tâche de « Marché » |
| `a task shown indented where it is, then moved, lands as a task` | `>Banque` sous-tâche de « Fromagerie » |
| `a task dragged right where it is becomes a subtask of the task above` | garde-fou (vert avant et après) |
| `a task swiped right becomes a subtask of the task above` | garde-fou (vert avant et après) |

PC `ListEditorScreenTest` (souris) : `aTaskMovedDownThePointerDriftingRightStaysATask`, `aTaskMovedUpThePointerDriftingRightStaysATask`,
`aTaskMovedAndBroughtBackThePointerDriftingRightStaysATask`, `aTaskIndentedWhereItIsThenMovedLandsAsATask` : 4 rouges avant (tâche
enregistrée en sous-tâche), verts après ; garde-fou existant `aTaskDraggedRightBecomesASubtaskOfTheTaskAbove` (sur place) vert.

**Chaque partie retirée seule** (le temps d'un essai) fait échouer son test, ajouté pour cela avec des éléments de hauteurs
différentes (une tâche sur plusieurs lignes) :

| Partie retirée | Test qui échoue (Android, PC) |
| --- | --- |
| seuil de la moitié de la hauteur | `a task moved by half its height toward a taller one…` ; `aTaskMovedByHalfItsHeightTowardATallerOne…` |
| élément dépassé | `a tall task moved past a shorter one and back…` ; `aTallTaskMovedPastAShorterOneAndBack…` |
| lâcher ailleurs = tâche | `a tall task let go as soon as it passed a shorter one…` ; PC : `ListDragTest` (sans l'écran) |
| animation au changement (Android) | `a task moved down, the finger drifting right…` et les deux tests des hauteurs différentes |

Côté PC, le test à l'écran du lâcher immédiat (`aTallTaskLetGoAsSoonAsItPassedAShorterOne…`) passe même sans la partie 3 : Compose
redonne la position du pointeur une fois les éléments écartés disposés (évènement de déplacement synthétique), ce qui rappelle
`update` avant le relâchement. La partie 3 est donc prouvée par `ListDragTest`, qui appelle `ListDrag` comme l'écran sans ce
second appel.

### Test d'avant changé

`EditListUnindentSubtaskTest.a task dropped among subtasks is shown as the subtask it becomes` (17c, geste changé par la 17e :
tâche descendue puis tirée à droite → sous-tâche) décrivait exactement ce que la 17f interdit. Remplacé par
`a subtask dropped out of its task is shown as the task it becomes` (sous-tâche tirée à gauche puis descendue par-dessus les
autres sous-tâches → tâche) : il garde le défaut de la 17c, vérifié : sans `rebindRowOf` dans `finishMove`, il échoue (« Milk »
montrée en sous-tâche).

### Problèmes rencontrés

- Robolectric ne dessine la liste que quand le test la dessine : la décision prise à une image (indentation retirée) ne se voit
  qu'après un nouveau dessin, puis des images pour l'animation (`draw()`, `frames()`, `draw()` dans les tests).

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew ktfmtFormat`, puis `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check
  :desktop:verifyRoborazziJvm --continue` → **BUILD SUCCESSFUL** (13 min) : Android **795 tests, 0 échec** (786 avant : +9, le
  test de la 17c remplacé), images Android vérifiées (aucune changée) ; `:desktop` **706 tests, 0 échec** (698 avant : +8),
  images du PC vérifiées (`List_dragging_indented_dark` réenregistrée), `checkArdoiseSources` et ktfmt verts.
- Relancés seuls ensuite (sensibles au temps, listes) : Android `EditListCheckedSubtasksTest`, `DevicesViewModelTest`,
  `EditList*` (50 tests) ; `:desktop` `MainModelTest`, `*transport*`, `*editor.list*` (202 tests) → verts.

### Pixel 7 (`$PIXEL7_SERIAL`)

- `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` → « Installed on 1 device » (« Pixel 7 - 17 » ; seul le Pixel 7 branché,
  vérifié par `adb devices -l` ; aucune commande vers le Pixel 9a).
- Liste « Essai17d » remise à son état de départ par `SyncDebugReceiver` (ancienne supprimée, recréée avec `>` pour les
  sous-tâches : « Marché » et « Article 1 » à « Article 18 », « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste »),
  structure vérifiée par `dump`. Pas de constat à l'écran par moi (ni capture ni vidage d'interface) : liste ci-dessous.

### Fichiers

Android : `listitem/ListItemDragCallback.kt` ; tests `EditListDragTaskTest.kt` (9 tests de plus), `EditListUnindentSubtaskTest.kt`
(un test remplacé). PC : `editor/list/ListEditor.kt` (`ListDrag`) ; tests `ListEditorScreenTest.kt` (7 de plus), `ListDragTest.kt`
(nouveau), `ListEditorScreenshotTest.kt` + image `List_dragging_indented_dark.png`. `CLAUDE.md` (éditeur de listes du PC : décalage
latéral sur place). Commons non modifié, aucun outil installé.

### Statut

`done` (code, tests, build installé sur le Pixel 7, liste d'essai prête) ; constat à l'écran à faire par l'utilisateur.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune question bloquante.

**Vérifications à faire par l'utilisateur sur le Pixel 7** (build de la 17f installé, liste « Essai17d » remise à son état de
départ : « Marché » et « Article 1 » à « Article 18 », « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste ») :

1. Ouvrir Notes, onglet « Lists », ouvrir « Essai17d », faire défiler jusqu'à voir « Banque », « Fromagerie » et « Poste ».
2. Saisir « Poste » par sa poignée et la monter au-dessus de « Fromagerie » en laissant le doigt partir nettement vers la droite
   (en diagonale) → pendant le déplacement, « Poste » reste alignée sur les tâches, sans décalage à droite ; la lâcher → « Poste »
   est une tâche entre « Banque » et « Fromagerie », pas une sous-tâche de « Banque ».
3. Saisir « Banque » et la descendre sous « Fromagerie » et ses sous-tâches, le doigt partant vers la droite → lâchée, « Banque »
   est une tâche (alignée à gauche, sans trait), pas une sous-tâche de « Fromagerie ».
4. Saisir « Poste », la descendre d'une ligne puis la ramener à sa place, le doigt décalé vers la droite, et la lâcher → elle
   reste une tâche, à sa place.
5. Geste sur place, gardé : saisir « Poste » par sa poignée et, **sans la monter ni la descendre**, la tirer vers la droite → elle
   se décale ; la lâcher → elle devient la dernière sous-tâche de « Marché », sous « Article 18 » (décalée, reliée par le trait).
6. Glisser la ligne de « Banque » (sur son texte, pas sur la poignée) vers la droite → elle devient une sous-tâche de
   « Fromagerie », sous « Brie », comme avant.
7. Sous-tâches, inchangées : saisir « Article 3 » et la descendre de deux lignes → elle reste une sous-tâche de « Marché » ;
   saisir « Article 5 » et la tirer d'abord vers la gauche puis la lâcher → elle sort de « Marché » et passe sous toutes ses
   sous-tâches (sous « Poste »), en tâche, comme avant.
8. Toucher « Annuler » plusieurs fois → chaque changement est défait, le clavier ne s'ouvre pas.
9. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

Côté PC (au moment de la revue, fenêtre d'essai) : glisser une tâche sans sous-tâche vers le haut ou le bas en déviant à droite →
elle se pose en tâche ; tirer sa poignée à droite sans la déplacer → sous-tâche de la tâche au-dessus.

**Résultat (ajouté par l'orchestrateur, 2026-11-13)** : l'utilisateur a fait la liste sur le Pixel 7 : « c'est tout bon ».

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->

1. **Ce qui compte comme « déplacée »** : le doigt à plus de la moitié de la hauteur de la tâche de sa place, ou un autre élément
   dépassé (les éléments s'écartent). Avant cela, la tâche est encore « sur place » et un écart à droite l'indente (le geste prévu).
   Même seuil que pour une sous-tâche, qui reste sous-tâche une fois déplacée. Où : `ListItemDragCallback.movedTask`,
   `ListDrag.movedTask`.
2. **Pour tout le glisser** : une tâche déplacée puis ramenée à sa place reste une tâche même si le doigt part à droite ; pour en
   faire une sous-tâche, la lâcher puis refaire le geste sur place (ou glisser la ligne vers la droite).
3. **Indentée sur place, puis déplacée** : elle redevient une tâche pendant le glisser (décalage retiré, petit retour haptique) et se
   pose en tâche.
4. **Remplace le choix 4 de la 17d** (« une tâche sans sous-tâche glissée vers la droite pendant le repli devient la dernière
   sous-tâche de la tâche au-dessus ») et le choix 5 de la 17c : une tâche déplacée ne devient jamais sous-tâche par le glisser.
   Restent pour en faire une sous-tâche : glisser la ligne vers la droite (Android), tirer la poignée à droite sans monter ni
   descendre (Android et PC), Tab (PC).
5. **Sous-tâches inchangées** (comme demandé) : une sous-tâche déplacée reste dans sa tâche ; tirée d'abord à gauche, elle en sort et
   passe par-dessus les tâches entières ; sortie ainsi, un écart à droite peut encore la reposer en sous-tâche là où elle est lâchée
   (règle d'avant, non touchée).
6. **PC** : même règle à la souris ; l'image `List_dragging_indented_dark.png` montre désormais une tâche tirée à droite sur place.
