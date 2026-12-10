# 17c Android : sortir une sous-tâche de sa tâche (mauvais placement, éléments disparus, plantage)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (comme la 11, éditeur de listes). Dépend de : 11. Statut : tableau de la spec.

## Objectif

Bug signalé par l'utilisateur sur son **Pixel 9a** (téléphone personnel, version installée : `7.11.4-DEBUG`, **antérieure** aux
changements du chantier : ni la restructuration, ni la synchro), dans l'éditeur de listes d'Android :

1. Dans une liste, une tâche a plusieurs sous-tâches. L'utilisateur glisse **vers la gauche** une sous-tâche placée **au milieu** de ces
   sous-tâches, pour en faire une tâche normale.
2. **Premier bug** : elle devient une tâche, mais reste au milieu, coupe la tâche parente en deux et **récupère toutes les sous-tâches
   qui étaient en dessous d'elle**. Attendu : elle va **sous la tâche parente et toutes ses sous-tâches** (après le bloc), **sans aucune
   sous-tâche**.
3. **Deuxième bug** : quand il la sélectionne, **tous les autres éléments et sous-éléments disparaissent** de l'écran.
4. **Plantage** : pensant qu'ils étaient cachés, il glisse vers le haut, et l'app plante.

Corriger les trois sur **Android** (le code actuel, pas la version du 9a) et **sur le PC**, dont l'éditeur de listes est un portage
fonction par fonction de `ListManager` d'Android (sous-étape 11 : une correction des listes se fait des deux côtés, voir `CLAUDE.md`).

## À lire avant de commencer

1. `CLAUDE.md` (sections éditeur de listes, tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Environnement de test »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md) et [16b](16b-android-tests-instrumentes-worker.md)
4. L'historique récent des listes : `git log --oneline -- android/src/main/java/com/klaver/notes/presentation/view/note/listitem`
   (commits sur les sous-tâches, le repli, les tâches cochées), et leurs tests Robolectric et Roborazzi.

## Tâches

1. **Lire le plantage sur le Pixel 9a, en lecture seule** (voir « Règles du Pixel 9a ») : pile d'appel du plantage, et contexte juste
   avant.
2. **Reproduire sur le code actuel** : test Robolectric ou unitaire de `ListManager` qui rejoue la séquence (sous-tâche du milieu
   glissée à gauche, puis sélection, puis glisser vers le haut), puis sur le **Pixel 7** de test (build debug actuel) si le téléphone est
   libre (voir plus bas). Vérifier si le défaut existe encore dans le code actuel ou s'il a été corrigé depuis la version du 9a ; le dire.
3. **Corriger** les trois défauts côté Android, avec un test qui échoue avant et passe après pour chacun (et une image Roborazzi si
   l'affichage est en cause).
4. **Reporter la correction sur le PC** (`desktop/…/editor/list/`, portage de la 11) avec les mêmes tests portés ; vérifier que le
   glisser à gauche d'une sous-tâche au milieu de ses sœurs se comporte pareil.
5. Préparer une courte liste numérotée pour que l'utilisateur vérifie sur le Pixel 7 (et plus tard sur le 9a, **s'il décide** d'y
   installer la nouvelle version).

## Règles du Pixel 9a (`$PIXEL9A_SERIAL`, téléphone personnel avec ses vraies notes)

- **Lecture seule, et seulement pour ce plantage.** Permis : `adb -s $PIXEL9A_SERIAL logcat -d -b crash` et
  `adb -s $PIXEL9A_SERIAL logcat -d` **filtré** sur le paquet `com.klaver.notes` et autour de l'heure du plantage (avec `grep`, `tail`,
  `--pid` ; les journaux sont **très longs** : ne jamais les afficher en entier, filtrer d'abord, écrire dans un fichier temporaire et
  n'en lire que les extraits utiles) ; si la pile n'y est pas, le journal de l'app (`notallyx-logs`, nom hérité de NotallyX, à ne pas
  renommer, voir `AGENTS.md`) par `adb -s $PIXEL9A_SERIAL exec-out run-as com.klaver.notes …` en lecture, filtré de la même façon.
- **Interdit** : installer, désinstaller, effacer, lancer ou arrêter l'app, `am`, `pm`, `input`, captures d'écran, dumps d'interface,
  lecture de la base ou des fichiers de notes, `pull` de quoi que ce soit d'autre que les extraits de journal.
- **Contenu des notes** : les journaux peuvent contenir du texte de notes de l'utilisateur. Ne jamais le citer ni le résumer dans les
  notes, le rapport ou un commit ; ne garder que les noms de classes, les piles d'appel et les messages techniques. Supprimer les
  fichiers temporaires de journaux à la fin.

## Pixel 7 de test (`$PIXEL7_SERIAL`)

Partagé avec la sous-étape 17b, qui peut s'en servir en ce moment. Avant toute commande qui installe, efface ou lance l'app sur le
Pixel 7, vérifier que le fichier
`<scratchpad>/pixel7-libre` existe
(l'orchestrateur le crée quand la 17b a fini). S'il n'existe pas : tout faire sans le téléphone (tests Robolectric), committer, puis
s'arrêter avec un rapport intermédiaire « en attente du téléphone ». Sur le Pixel 7, tout est permis (captures, dumps, installations).

## Hors périmètre

Toute autre amélioration des listes ; la synchro ; le Pixel 9a au-delà de la lecture du plantage.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` (et `-x installLocalGitHooks` dans le worktree) :

- Les trois défauts reproduits par des tests qui échouaient et passent maintenant, côté Android et côté PC.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Essai sur le Pixel 7 quand il est libre.

## Actions de l'utilisateur

Vérifier sur le Pixel 7 avec la liste préparée ; décider lui-même s'il installe la nouvelle version sur son Pixel 9a.

## Fin de la sous-étape

- Travail dans le **worktree `~/projects/android-apps/Notes-17c`** (branche `sous-etape-17c`) : la 17b travaille en même temps
  dans le dépôt principal. Committer sur la branche seulement, ne rien fusionner dans `main` (l'orchestrateur s'en charge).
- **Ne pas modifier `app-linux-synchro.md`** (l'orchestrateur tient le tableau) ; tout écrire ici.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications et résultats) ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Plantage du Pixel 9a (lecture seule, 2026-11-12)

- Lu : `adb -s $PIXEL9A_SERIAL logcat -d -b crash`, puis `logcat -d --pid` du processus planté, écrits dans des fichiers
  temporaires et filtrés (supprimés ensuite). Rien d'autre sur le 9a : ni `run-as`, ni `notallyx-logs` (la pile était dans
  logcat), ni installation, ni capture. Aucun texte de note lu ni cité.
- `java.lang.StackOverflowError` sur le fil principal, pendant le dessin de la liste. Pile (en boucle) : `View.draw → drawBackground → setBackgroundBounds →
  ListItemVH$rowDrawable$1.onBoundsChange (ListItemVH.kt:633) → fitRow (629) → Drawable.setBounds →
  MaterialShapeDrawable.invalidateSelf → DrawableWrapper.invalidateDrawable → View.invalidateDrawable → View.rebuildOutline →
  ViewOutlineProvider (fond) → rowDrawable.getOutline (642) → fitRow (629) → Drawable.setBounds → …`.
- **Les numéros de ligne du 9a sont ceux du code actuel** : `listitem/` n'a pas changé depuis `ab419bc4`, avant le chantier (seul
  le renommage `app/` → `android/`). Le code des listes du 9a est celui d'aujourd'hui : **les trois défauts existaient encore**.

### Reproduction (Pixel 7, build debug du code actuel, puis Robolectric)

Liste « Marche » avec 5 sous-tâches (Lait, Pain, Oeufs, Beurre, Fromage) puis Banque, Poste ; note fermée puis rouverte (les lignes
sont alors liées en sous-tâches) :

1. « Oeufs » glissée vers la gauche → une tâche **sur place**, avec Beurre et Fromage pour sous-tâches (défaut 1).
2. Saisie par sa poignée (début d'un glisser) → elle **et toutes les sous-tâches disparaissent** (défaut 2), et aussitôt le
   **même plantage** que le 9a, même pile (défaut 3). Sans fermer et rouvrir la note avant, les lignes ne disparaissent pas.

Causes :

1. `ListManager.changeIsChild(…, false)` laissait la sous-tâche à sa place et lui donnait les sous-tâches en dessous d'elle
   (règle héritée de NotallyX ; seules les sous-tâches cochées restaient à leur tâche, en tri automatique).
2. **Ligne pas reliée de nouveau** : indenté ou désindenté sur place (glissement latéral), l'élément change dans la liste mais sa
   ligne (`ListItemVH`) n'est pas reliée : `boundIsChild` garde l'ancienne valeur. Au début du glisser d'une tâche à sous-tâches,
   `ListItemDragCallback.onDragStart` replie (hauteur 0, transparentes) les lignes « sous-tâches » d'après ce champ : la tâche
   glissée elle-même, encore « sous-tâche » pour sa ligne, était repliée avec les vraies sous-tâches. Même cause, vue sur le Pixel 7
   pendant la vérification : une tâche lâchée parmi des sous-tâches devient une sous-tâche dans la liste mais reste affichée en
   tâche (`finishMove` notifiait la position avant que la liste montre le déplacement : c'est l'élément d'avant qui était relié).
3. `rowDrawable` (fond de la ligne soulevée pendant un glisser, ou surlignée au lâcher) : changer les bornes du dessin intérieur
   l'invalide **avant** que les bornes changent ; la ligne reconstruit alors son contour (son ombre), `getOutline` refait
   `fitRow`, qui trouve les mêmes bornes à poser, encore différentes… sans fin. Dès qu'une ligne soulevée change de taille ou de
   place : ici la ligne glissée repliée par (2).

### Corrections

Android (`android/…/presentation/view/note/listitem/`) :

- `ListManager.changeIsChild` → `unindentAfterTask` : la sous-tâche sort **après sa tâche et toutes ses sous-tâches** (cochées
  comprises), **sans sous-tâche** ; la dernière reste où elle est. Ordres donnés par `moveOrders`, comme un glisser. Annuler et
  rétablir inchangés (états complets). Sert au glissement latéral et au lâcher sur place après un glisser vers la gauche.
- `ListManager.rebindRowOf` : après un changement d'indentation (`changeIsChild`, `finishMove`), la ligne de l'élément est reliée
  **une fois la liste à jour** (rappel de `submitList`), avec la charge `INDENT_CHANGED` (`ListItemAdapterBase`) : la même ligne,
  donc le focus et le clavier restent ; `ListItemVH.keepingCursor` garde le curseur (relier remet le texte, et le curseur au
  début). Remplace les `notifyItemChanged` faits trop tôt (`finishMove`, `ListItemDragCallback.onDragEnd`).
- `ListItemDragCallback.onDragStart` : la tâche glissée n'est jamais repliée (garde-fou, même si sa ligne était en retard).
- `ListItemVH.rowDrawable.fitRow` : garde contre la réentrée ; un contour demandé pendant le changement est reconstruit après.

PC (`desktop/…/editor/list/ListManager.kt`) : même `unindentAfterTask` dans `changeIsChild` (Maj+Tab, glisser à gauche lâché sur
place). Les défauts 2 et 3 n'existent pas sur le PC : l'écran Compose recalcule ses lignes depuis l'état à chaque changement
(`ListRow`), `ListDrag.hides` ne cache que les lignes `isChild` de l'état et jamais la tâche glissée, et il n'y a pas de `Drawable`.

### Tests

| Test | Avant | Après |
| --- | --- | --- |
| `android/…/activity/note/EditListUnindentSubtaskTest` (Robolectric, vraie activité, glissement par `SwipeDrawer`, glisser par de vrais `MotionEvent` sur la liste, dessin de chaque ligne) | 5/5 rouges | verts |
| — `a subtask swiped left out of the middle of its task goes after it, without subtasks` (liste, lignes, enregistrement, curseur gardé) | défaut 1 | |
| — `the subtask swiped left and picked up stays shown, and the note can be drawn` (la séquence de l'utilisateur) | `StackOverflowError` (pile du 9a) | |
| — `a task unindented by a swipe isn't folded away with the subtasks when a task is dragged` | ligne en retard | |
| — `a task dropped among subtasks is shown as the subtask it becomes` | ligne en retard | |
| — `an item lifted or highlighted is drawn again once its row changes` | `StackOverflowError` | |
| `ListManagerIsChildTest` (Android et PC, mêmes tests) : sortie après la tâche, du milieu sans les sous-tâches du dessous, avec les cochées (tri auto), dernière sous-tâche sur place, annuler / rétablir | rouges (nouvelle règle) | verts |
| `ListManagerWithChangeHistoryTest.undo and redo changeIsChild` (Android et PC) : attente mise à la nouvelle règle | rouge | vert |
| PC `ListEditorStateTest.tabIndentsAndShiftTabUnindentsAfterTheTaskAndItsSubtasks` (Maj+Tab, focus qui suit) | rouge | vert |
| PC `ListEditorScreenTest.aSubtaskDraggedLeftOutOfTheMiddleOfItsTaskGoesAfterItWithoutSubtasks` (souris, enregistré) | rouge | vert |

Preuve de chaque correction Android séparément (retirée le temps d'un essai) : sans la garde de `fitRow`, seul le test du dessin
échoue (`StackOverflowError`) ; sans `rebindRowOf`, les tests 1 et 3 échouent (lignes en retard) ; sans `keepingCursor`, le
test 1 échoue (curseur au début). Côté PC, les 7 tests nouveaux ou changés échouent avec l'ancien `ListManager` et passent avec
le nouveau.

Images Roborazzi (nouvelles) : `android/src/screenshots/EditListUnindentSubtaskTest/00_unindented.png` (Bread après Market et ses
sous-tâches, curseur gardé), `01_unindented_dragged.png` (Bread soulevée, rien de replié). Regardées.

### Vérifications (JBR, worktree, `-x installLocalGitHooks`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm --continue`
  → **BUILD SUCCESSFUL** (11 min 50 s) : Android **769 tests, 0 échec** (images Roborazzi vérifiées, les deux nouvelles
  comprises), `:desktop` **689 tests, 0 échec** (`checkArdoiseSources`, images du PC inchangées et vérifiées), ktfmt vert. Aucun
  test sensible au temps n'a échoué : rien à relancer seul.
- Ensuite, seul changement : `unindentAfterTask` prend `lastOrNull()` (garde-fou si la tâche n'avait pas la sous-tâche dans ses
  enfants), et un KDoc sur le PC. Relancés : `ktfmtCheck`, Android `*listmanager*` et `*EditList*` (171 tests), `:desktop`
  `*editor.list*` et `*NoteEditorListTest*` (176 tests) → verts.
- Fichiers : `ListManager.kt`, `ListItemDragCallback.kt`, `adapter/ListItemAdapter.kt`, `adapter/ListItemAdapterBase.kt`,
  `adapter/ListItemVH.kt` (Android) ; `desktop/…/editor/list/ListManager.kt` ; tests cités plus haut. Aucun outil installé,
  Commons non modifié, dépôt principal (17b) non touché.

### Pixel 7 (`$PIXEL7_SERIAL`, libéré par l'orchestrateur)

- Avant correction (build du code actuel) : les trois défauts reproduits comme ci-dessus ; plantage
  `StackOverflowError` à la même pile que le 9a (crash buffer du Pixel 7).
- Après correction (`installDebug` avec `ANDROID_SERIAL=$PIXEL7_SERIAL`, Gradle n'a installé que sur « Pixel 7 - 17 ») : « Oeufs »
  glissée à gauche va sous Fromage, sans sous-tâche ; saisie et montée : soulevée, rien ne disparaît, aucun plantage ; lâchée parmi
  les sous-tâches de Marche : affichée en sous-tâche ; « Pain » en cours d'écriture glissée à gauche : clavier et curseur gardés ;
  dernière sous-tâche glissée à gauche puis Marche saisie : ses sous-tâches se replient, Fromage (tâche) reste ; annuler : sans
  plantage. Crash buffer vide.
- Liste d'essai « Courses17c » laissée sur le Pixel 7 (notes de test). Version finale de la branche installée sur le Pixel 7
  (22:41), prête pour la vérification de l'utilisateur.

### Statut

`done` sur la branche `sous-etape-17c` (commit « fix: une sous-tâche sortie de sa tâche passe après elle… », non poussé, non
fusionné).

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications à faire par l'utilisateur sur le Pixel 7** (Notes à jour de la branche, installée) :

1. Ouvrir Notes, onglet « Lists », toucher « New list », écrire un titre, puis six éléments (Entrée après chacun) : « Marché »,
   « Lait », « Pain », « Œufs », « Beurre », « Banque ».
2. Glisser « Lait », « Pain », « Œufs », « Beurre » vers la droite, un par un → ce sont des sous-tâches de « Marché » (décalées),
   « + Subtask » sous « Beurre ».
3. Revenir à l'écran principal (←), rouvrir la liste → même structure.
4. Glisser « Pain » (au milieu des sous-tâches) vers la gauche → « Pain » passe **sous « Beurre » et « + Subtask »**, au niveau
   de « Marché », sans sous-tâche ; « Lait », « Œufs », « Beurre » restent sous « Marché ».
5. Toucher « Pain », puis le saisir par sa poignée (les six points à gauche) et le faire monter lentement → il reste visible,
   soulevé, aucun autre élément ne disparaît, l'app ne se ferme pas ; le lâcher entre « Lait » et « Œufs » → il redevient une
   sous-tâche (décalé).
6. Glisser « Beurre » (la dernière sous-tâche) vers la gauche → il reste à sa place, en tâche ; saisir « Marché » par sa poignée et
   le déplacer → ses sous-tâches se replient pendant le glisser (« N subtasks »), « Beurre » et « Banque » restent visibles ; le
   lâcher → tout se déplie.
7. Toucher la flèche « Annuler » en bas plusieurs fois → chaque changement est défait, sans fermeture de l'app.
8. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

**Résultat (ajouté par l'orchestrateur, 2026-11-12, 22:55)** : l'utilisateur a fait la liste sur le Pixel 7 : « ça fonctionne ».
Suites demandées dans la sous-étape [17d](17d-android-liste-defilement-repli.md).

**Plus tard, sur le Pixel 9a, seulement si l'utilisateur décide d'y installer cette version** : refaire les points 4 et 5 dans une
liste à lui (glisser à gauche une sous-tâche du milieu, la saisir et la monter) ; la nouvelle version garde ses notes (même
paquet, installation par-dessus).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Règle de la sortie d'une sous-tâche** (demandée par l'utilisateur) : après sa tâche et toutes ses sous-tâches, sans
   sous-tâche. Elle vaut pour toute désindentation : glissement à gauche, glisser par la poignée vers la gauche lâché sur place,
   et **Maj+Tab sur le PC** (même fonction `changeIsChild`). La dernière sous-tâche reste à sa place. Avant : sur place, avec les
   sous-tâches du dessous (sauf les cochées en tri auto). Où : `ListManager.unindentAfterTask` (Android et PC).
2. **Sous-tâches cochées** (tri automatique) : la sous-tâche sortie passe aussi après elles (elles restent en bas de leur tâche).
3. **Correction en plus, même cause que le défaut 2** : une tâche lâchée parmi des sous-tâches était affichée en tâche alors
   qu'elle était devenue sous-tâche (vu sur le Pixel 7). Où : `ListManager.finishMove` → `rebindRowOf`.
4. **Curseur gardé** quand l'élément en cours d'écriture est indenté ou désindenté (sa ligne est reliée de nouveau, ce qui
   remettait le curseur au début). Où : `ListItemVH.keepingCursor`, charge `INDENT_CHANGED`.
5. **Non changé, à savoir** : une tâche sans sous-tâche glissée par-dessus les sous-tâches d'une autre peut s'y poser et devient
   alors sous-tâche (règle existante du glisser d'Android, portée sur le PC).
