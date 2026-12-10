# 17e Listes : la tâche saisie reste sous le doigt quand tout se replie, chevron juste, « Annuler » sans clavier

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (choix de l'utilisateur). Dépend de : 17d. Statut : tableau de la spec.

## Objectif

L'utilisateur a fait la liste de vérification de la [17d](17d-android-liste-defilement-repli.md) sur le Pixel 7 (liste « Essai17d » :
« Marché » avec « Article 1 » à « Article 18 », « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste »). Points 1 à 4 et 6
bons. Défauts à corriger dans l'éditeur de listes d'Android :

1. **La tâche saisie quitte le doigt quand les sous-tâches se replient** (points 5 et 7). En saisissant « Banque » (ou « Poste ») par sa
   poignée, les sous-tâches de toutes les tâches se replient bien, mais « Banque » n'est plus sous le doigt : elle part **tout en haut de
   l'écran**, et bouger le doigt **n'a plus d'effet**. Il faut lâcher (elle se pose alors en haut de la liste) puis recommencer pour la
   mettre où on voulait. Attendu : après le repli, la tâche saisie reste **sous le doigt** (la liste défile ou se recale pour cela) et
   le glisser continue sans interruption, du premier coup.
2. **Chevron faux après un glisser** (point 7) : après avoir monté « Poste » au-dessus de « Fromagerie », « Fromagerie » montre le
   chevron « déplié » mais **n'affiche pas ses sous-tâches** ; il faut toucher deux fois le chevron pour les revoir. Attendu : au lâcher,
   chaque tâche retrouve exactement son état d'avant le glisser (dépliée : sous-tâches visibles et chevron « déplié » ; repliée : l'inverse),
   et un seul appui sur le chevron suffit toujours.
3. **« Annuler » ouvre le clavier à chaque fois** (point 9). Attendu : annuler et rétablir ne font **pas** apparaître le clavier (pas de
   demande de focus avec clavier sur l'élément touché ; le clavier ne s'ouvre que si l'utilisateur touche un élément pour l'écrire). S'il
   était déjà ouvert, il peut le rester.

Le point 8 (« Fromagerie » repliée reste repliée après le glisser de « Banque ») est bon, au défaut 1 près.

Vérifier aussi le PC (`desktop/…/editor/list/`, portage de la 11 ; 17c et 17d y ont reporté leurs règles) : même état de repli
retrouvé au lâcher, même comportement d'« Annuler » vis-à-vis du focus si cela a un sens ; la tâche saisie à la souris doit rester sous
le pointeur après le repli (la 17d a fait défiler la note au repli et au dépli : vérifier que c'est juste).

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue** ; éditeur de listes ; tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md), [17c](17c-android-liste-sortie-sous-tache.md)
   et [17d](17d-android-liste-defilement-repli.md) (en particulier le repli au glisser, le recalage de la tâche lâchée sur place et les
   garde-fous : tâche saisie jamais repliée, ligne reliée de nouveau, pas de réentrée dans `fitRow`)

## Tâches

1. Pour chaque défaut, un test Robolectric avec de vrais gestes (comme `EditListUnindentSubtaskTest`) qui **échoue** sur le code actuel,
   avec une liste assez longue pour que le repli déplace la tâche saisie (par exemple celle d'« Essai17d ») ; constater l'échec avant
   de corriger.
2. Corriger, au plus simple, sans casser les règles de la 17c et de la 17d ; retirer chaque partie de la correction le temps d'un essai
   pour voir son test échouer.
3. Même travail côté PC si le défaut y existe.
4. Si `ItemTouchHelper` ne permet pas de garder la vue saisie sous le doigt quand des éléments au-dessus disparaissent, l'expliquer dans
   les notes et choisir la solution la plus sûre (par exemple replier seulement les éléments **sous** la tâche saisie avant de la
   soulever, ou recaler le défilement dans la même image), en le notant dans « Choix à vérifier ».
5. Installer le build debug sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), remettre la liste « Essai17d » dans
   son état de départ (par le récepteur de debug, `>` en tête de ligne pour une sous-tâche), et préparer une courte liste numérotée pour
   l'utilisateur reprenant les points 5, 7, 8 et 9.

## Téléphones

Deux téléphones peuvent être branchés. **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s
$PIXEL7_SERIAL` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Sur le Pixel 7, tout est permis par l'utilisateur, mais le garde-fou de la session
peut refuser `uiautomator dump` ou une capture : ne pas le contourner ; les commandes du récepteur de debug (`dump`) et logcat restent
possibles.

## Hors périmètre

Toute autre amélioration des listes ; la synchro.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Les trois défauts couverts par des tests qui échouaient avant et passent après (Android, et PC si concerné).
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7, liste d'essai prête.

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

### Causes (Android)

1. **Tâche saisie qui quitte le doigt** (points 5 et 7). Deux causes ensemble :
   - la 17d montrait la tâche « à sa place dans la liste refermée » quand la note ne pouvait pas défiler d'autant que la hauteur
     repliée au-dessus d'elle (haut de la note) : avec « Marché » et 18 sous-tâches au-dessus, la tâche partait de 10 à 15 lignes
     au-dessus du doigt ;
   - surtout, `NestedScrollViewItemTouchHelper.onScrolledWhileDragging` décalait le départ du glisser de toute la hauteur repliée,
     **en oubliant que la note avait défilé sous le doigt** : au mouvement suivant du doigt (dont la position dans la liste suit le
     défilement), la tâche sautait encore d'autant vers le haut, collée en haut de la liste par la borne du glisser ; le doigt
     n'avait plus d'effet tant qu'il ne revenait pas de toute cette hauteur, et la tâche lâchée se posait en tête. Les tests de la
     17d envoyaient les gestes à la liste elle-même, en coordonnées de la liste : le défilement ne déplaçait pas le doigt, le
     défaut n'y apparaissait pas. Les nouveaux tests envoient les gestes à la fenêtre, comme un doigt.
   - en plus, la note raccourcie par le repli peut être ramenée en arrière par la mise en page (vue défilante bornée) avant le
     défilement demandé : ce défilement n'était pas compté ; et le défilement automatique près des bords comparait le décalage du
     doigt aux bornes de la tâche alors que sa place dans la liste avait bougé (défilement automatique intempestif).
2. **Chevron « déplié » sans sous-tâches** (point 7). Une sous-tâche repliée pendant le glisser n'a plus de hauteur. Après le
   lâcher, quand elles terminent la liste (« Poste » montée au-dessus de « Fromagerie »), la liste (hauteur fixée par la mise en
   page, `LinearLayoutManager`) ne place plus ces lignes sans hauteur après la dernière ligne visible : elles sortent de la liste
   **avec leur état replié**, ne sont pas dépliées au lâcher, et reviennent ensuite, sans être reliées, toujours repliées. Un appui
   sur le chevron les relie (repliées), un second les déplie : les deux appuis vus par l'utilisateur.
3. **« Annuler » ouvre le clavier**. L'état d'avant un glisser retient l'élément glissé comme « focalisé » (`getState(selectedPos)`)
   et `setState` lui donnait le focus avec le clavier. De plus, un champ d'élément ouvre le clavier dès qu'il prend le focus
   (`EditTextWithWatcher.onFocusChanged`), et la liste rend elle-même le focus à la nouvelle ligne d'un élément changé.

### Corrections Android

- `ListItemDragCallback.fold` / `makeRoomAround` : au repli, **place ajoutée au-dessus des éléments** (marge haute de la liste,
  `roomAbove`) quand la note ne peut pas défiler en arrière de toute la hauteur repliée au-dessus de la tâche, et **au-dessous**
  (`roomBelow`) quand la note, raccourcie, ne pourrait plus rester défilée où elle est : la note défile alors de toute la hauteur
  repliée au-dessus, et la tâche reste sous le doigt. Au lâcher, la place est rendue (comptée dans le défilement qui garde la
  tâche lâchée en place). Le défilement est compté depuis avant la mise en page. La tâche glissée reste dans les éléments
  (`dragTranslationY`), pas dans la place ajoutée.
- `NestedScrollViewItemTouchHelper.onScrolledWhileDragging(dy, scrolled)` : seul ce que le défilement n'a pas absorbé décale le
  départ du glisser ; défilement automatique : bords sans la place ajoutée, décalage de la tâche compté depuis sa place.
- `ListItemAdapterBase.onViewAttachedToWindow` (et les deux adaptateurs) : une ligne remise dans la liste sans être reliée prend
  l'état de la liste (dépliée, sans pastille, curseur visible).
- `ListManager.setState` : focus rendu seulement si un élément est en cours d'écriture, sans ouvrir le clavier
  (`givingFocusBack`, lu par `EditTextWithWatcher.keyboardOnFocus` des éléments) ; sinon aucun focus.

### Corrections PC (`desktop/…/editor/list/`)

- Défauts 1 et 3 présents (2 non : Compose recalcule les lignes depuis l'état). `ListDrag.roomAbove` / `roomBelow` (espaces
  au-dessus et au-dessous des lignes, même calcul, `scrollLeft` donné par `NoteEditor`) ; `onListMoved` à chaque évènement du
  pointeur (un évènement arrivé entre le repli et le défilement oubliait que la liste avait bougé : la tâche partait en haut) ;
  `ListManager.setState` : focus rendu seulement si un élément a le focus (« Annuler » après un glisser ne met plus le curseur
  dans l'élément glissé).

### Tests (échouent avant, passent après)

Android `EditListDragTaskTest` (vrais gestes envoyés à la fenêtre, liste « Essai17d ») : 9 sur 10 rouges sur le code d'avant
(b5eaa3cf), 10 verts après ; le 10e (« Annuler » pendant l'écriture rend focus et curseur) est un garde-fou, vert avant et après.

| Test | Avant |
| --- | --- |
| `a task picked up far down a long list stays under the finger, which keeps moving it` (+ image `00_picked_up.png`) | tâche 860 px au-dessus du doigt |
| `… and let go stays where it is` | tâche partie en haut au premier mouvement |
| `… at the bottom of the note stays under the finger as the subtasks below it fold` | tâche 650 px sous le doigt (note ramenée) |
| `… dragged in a long list closed up scrolls the note only at the edges of the view` | tâche loin du doigt |
| `a task dropped above the last task leaves its subtasks unfolded, as its chevron says` | « Comté », « Brie » absents |
| `… at the bottom of a long list, leaves its subtasks unfolded` ; `… in a long list leaves them unfolded` (scénario du point 7) | tâche loin du doigt |
| `undo and redo of a drag don't open the keyboard` | clavier ouvert |
| `undo while an item is written, the keyboard closed, doesn't open it` | clavier ouvert |

Chaque partie retirée seule fait échouer au moins un test : place au-dessus ou au-dessous, formule de
`onScrolledWhileDragging`, défilement compté depuis avant la mise en page, décalage compté depuis la place (défilement
automatique), bords sans la place, borne du glisser, `onViewAttachedToWindow`, focus seulement en écriture, sans clavier au focus
rendu. Un `requestLayout` au lâcher, essayé, ne faisait échouer aucun test : retiré.

PC `ListEditorScreenTest` (souris) : 4 rouges avant (`aTaskPickedUpFarDownALongListStaysUnderThePointer`,
`aTaskPickedUpAtTheBottomOfTheNoteStaysUnderThePointer`, `aTaskDroppedAboveTheLastTaskLeavesItsSubtasksUnfolded` (au saisir),
`undoAndRedoOfADragDoNotPutTheCursorInAnItem`), verts après ; `undoWhileAnItemIsWrittenGivesItBackTheFocus` garde-fou. Chaque
partie retirée (place au-dessus, au-dessous, `onListMoved`, focus, borne) fait échouer un test.

### Tests d'avant changés

- `EditListUnindentSubtaskTest.a task dropped among subtasks is shown as the subtask it becomes` (17c) : le geste montait la tâche
  parmi les sous-tâches de « Market » sans laisser la liste se mettre en page après le repli (aucune image entre le saisir et les
  mouvements) ; avec la tâche gardée sous le doigt, elle ne peut plus les atteindre (repliées). Nouveau geste, réaliste : vers le
  bas par-dessus « Call the bank » puis vers la droite (sous-tâche de celle-ci). Il garde le défaut de la 17c : sans
  `rebindRowOf` dans `finishMove`, il échoue (« Bread » montrée en tâche).
- Images réenregistrées (regardées) : Android `EditListUnindentSubtaskTest/01_unindented_dragged.png`, `03_task_dragged.png`
  (place au-dessus des éléments, tâche sous le doigt) ; PC `List_dragging_light.png` (place sous les éléments, la note étant en
  bas), `List_dragging_indented_dark.png` (place au-dessus). Nouvelle : `EditListDragTaskTest/00_picked_up.png`.

### Vérifications (JBR)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm
  --continue` : Android **786 tests**, 1 échec, `DevicesViewModelTest.forgettingADevice…` (sensible au temps), vert relancé seul ;
  images Android vérifiées ; `:desktop` **698 tests, 0 échec**, images du PC vérifiées, `checkArdoiseSources` et ktfmt verts.
- Relancés seuls : Android `DevicesViewModelTest`, `EditListCheckedSubtasksTest`, `EditList*` (41 tests) ; `:desktop`
  `MainModelTest`, `*transport*`, `*editor.list*` (194 tests) → verts.

### Pixel 7 (`$PIXEL7_SERIAL`)

- `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` → « Installed on 1 device » (seul le Pixel 7 branché, vérifié par
  `adb devices -l` ; aucune commande vers le Pixel 9a).
- Liste « Essai17d » remise à son état de départ par `SyncDebugReceiver` (ancienne supprimée, recréée avec `>` pour les
  sous-tâches), structure vérifiée par `dump`. Pas de constat à l'écran par moi (ni capture ni vidage) : liste de vérification
  ci-dessous.

### Fichiers

Android : `listitem/ListItemDragCallback.kt`, `listitem/ListManager.kt`, `listitem/adapter/ListItemAdapterBase.kt`,
`ListItemAdapter.kt`, `CheckedListItemAdapter.kt`, `ListItemVH.kt`, `view/misc/EditTextWithWatcher.kt`,
`androidx/recyclerview/widget/NestedScrollViewItemTouchHelper.kt` ; tests `EditListDragTaskTest.kt` (nouveau),
`EditListUnindentSubtaskTest.kt` ; 3 images. PC : `editor/list/ListEditor.kt`, `editor/list/ListManager.kt`,
`editor/NoteEditor.kt` ; test `ListEditorScreenTest.kt` ; 2 images. Commons non modifié, aucun outil installé.

### Statut

`done` (code, tests, build installé sur le Pixel 7, liste d'essai prête) ; constat à l'écran à faire par l'utilisateur.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications à faire par l'utilisateur sur le Pixel 7** (build de la 17e installé, liste « Essai17d » remise à son état de
départ : « Marché » et « Article 1 » à « Article 18 », « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste ») :

1. Ouvrir Notes, onglet « Lists », ouvrir « Essai17d », faire défiler jusqu'à voir « Banque » dans le bas de l'écran.
2. Saisir « Banque » par sa poignée (les six points à gauche, ou juste à côté) → toutes les sous-tâches se replient
   (« 18 subtasks » sur « Marché », « 2 subtasks » sur « Fromagerie ») et « Banque » **reste sous le doigt** ; « Marché » vient
   juste au-dessus, « Fromagerie » et « Poste » juste au-dessous, un espace vide se forme sous le titre de la note.
3. Sans lever le doigt, le déplacer un peu vers le bas puis vers le haut → « Banque » suit le doigt, du premier coup.
4. La lâcher sans la déplacer → tout se déplie, rien n'a changé de place, « Banque » est toujours au même endroit de l'écran.
5. Saisir « Poste », la monter au-dessus de « Fromagerie » et la lâcher → « Poste » passe avant « Fromagerie » ;
   « Fromagerie » montre ses sous-tâches « Comté » et « Brie », chevron vers le bas ; **un seul** appui sur le chevron les
   replie, un second les déplie.
6. Replier « Fromagerie » (chevron), puis glisser « Banque » et la lâcher → « Fromagerie » reste repliée, « Banque » est restée
   sous le doigt pendant le glisser.
7. Toucher « Annuler » (flèche en bas à droite) plusieurs fois, puis « Rétablir » → chaque changement est défait puis refait,
   **le clavier ne s'ouvre pas**.
8. Toucher le texte d'un élément pour l'écrire (le clavier s'ouvre), taper un mot, toucher « Annuler » → le mot disparaît, le
   curseur reste dans l'élément et le clavier reste ouvert.
9. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

**Résultat (ajouté par l'orchestrateur, 2026-11-13)** : l'utilisateur a fait la liste sur le Pixel 7 : tout fonctionne, sauf une
demande au point 2, confiée à la [17f](17f-android-liste-tache-pas-sous-tache-au-glisser.md) : une tâche déplacée ne doit pas devenir
une sous-tâche quand le doigt dévie un peu à droite.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Place laissée au-dessus des éléments pendant le glisser** (remplace le choix 3 de la 17d) : quand la note ne peut pas
   défiler en arrière de toute la hauteur des sous-tâches repliées au-dessus de la tâche saisie (haut de la note), les éléments
   restants se resserrent autour de la tâche, qui reste sous le doigt, et un espace vide apparaît entre l'en-tête de la note
   (titre, progression, étiquettes) et le premier élément, le temps du glisser (image `EditListDragTaskTest/00_picked_up.png`).
   Au lâcher, l'espace disparaît, la liste se déplie et la note défile pour garder la tâche lâchée en place ; si la note ne le
   peut pas (tâche posée en tête), la tâche glisse jusqu'à sa place. De même, en bas de la note, un espace sous les éléments
   empêche la note de se raccourcir sous le doigt. Autre solution écartée : ne replier que les sous-tâches sous la tâche saisie
   (la tâche aurait pu se poser au milieu des sous-tâches d'une autre, et le repli de toutes les sous-tâches était bon pour
   l'utilisateur). Même chose sur le PC sous le pointeur.
2. **La tâche glissée reste dans les éléments** : elle ne monte pas dans l'espace ajouté (au-dessus du premier élément, elle
   reste en tête de liste ; le doigt peut aller plus haut).
3. **« Annuler » / « Rétablir »** : si aucun élément n'est en cours d'écriture, aucun élément ne prend le focus (avant : l'élément
   glissé ou modifié, avec le clavier) ; si un élément est en cours d'écriture, le focus et le curseur reviennent comme avant,
   et le clavier reste comme il est, ouvert ou fermé. Même règle sur le PC (curseur).
