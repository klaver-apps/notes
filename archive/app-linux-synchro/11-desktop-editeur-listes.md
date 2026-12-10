# 11 Éditeur de listes desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `xhigh`. Dépend de : 10. Statut : tableau de la spec.

## Objectif

L'app PC édite une liste de tâches avec exactement le comportement de Notes Android : tâches et sous-tâches, cocher et décocher, tâches
cochées regroupées en bas, sous-tâches repliées, glisser-déposer (une sous-tâche déplacée reste dans sa tâche, une tâche emporte ses
sous-tâches), ajout d'éléments, progression, annuler et rétablir, à la souris et au clavier.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Objectif », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [10](10-desktop-editeur-texte.md) (cadre de l'éditeur)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `presentation/view/note/listitem/ListManager.kt` et le dossier
   `listitem/` (adaptateur, `ListItemVH.kt`, glisser-déposer), `utils/changehistory/List*Change.kt`, `data/model/ListItem.kt`,
   `ListItemExtensions.kt`, `EditListActivity.kt` ; les tests Android de ces classes
5. `git log --oneline -15` : les derniers commits règlent des comportements fins des sous-tâches, à reproduire

## Contexte utile

- La logique de liste d'Android (`ListManager`, environ 900 lignes) est la référence. La faire passer dans `:shared` pour l'utiliser des
  deux côtés est souhaitable si c'est possible sans changer le comportement Android (tous les tests Android restent verts) ; sinon,
  reproduire et tester les mêmes règles.
- Le Pixel 7 sert de référence (captures permises ; créer des listes avec sous-tâches).

## Tâches

1. Affichage et édition d'une liste dans le cadre de la 10.
2. Règles des tâches et sous-tâches identiques à Android (ordre, cochées en bas, repli, indentation, ajout).
3. Glisser-déposer à la souris, et déplacement au clavier.
4. Annuler et rétablir.
5. Tests de comportement (mêmes scénarios que les tests Android) et images de référence.

## Hors périmètre

Pièces jointes (12), rappels (17), toute modification du comportement des listes sur Android.

## Conditions de succès

- Tests de `:desktop` (et `:shared` si la logique y passe) verts ; `ktfmtCheck` vert ; Android vert (`./gradlew assembleDebug
  testDebugUnitTest verifyRoborazziDebug`).
- Captures de la fenêtre de l'app avec une liste à sous-tâches (repliées, cochées, en cours de glisser) jointes au rapport.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, préparer une liste numérotée de vérifications des listes (action et résultat attendu).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Ce qui a été fait (2026-11-12)

L'app PC édite une liste comme Notes Android : tâches et sous-tâches, cocher et décocher, tâches cochées dans leur section en
bas (repliée, « Tout décocher », « Supprimer… »), sous-tâches cochées en bas de leur tâche et repliées sous « N sous-tâches
cochées » avec « Sous-tâche » au-dessus, repli d'une tâche sur ses sous-tâches (gardé avec la note, pastille « N sous-tâches »),
« Sous-tâche » sous la dernière sous-tâche, « Ajouter un élément », progression sous le titre (et dans la barre du haut une fois
défilée), glisser-déposer à la souris (poignée, décalage latéral pour indenter), déplacement au clavier, annuler / rétablir,
recherche dans la liste, collage de lignes, « Cocher tous les éléments », « Convertir en note simple / en liste ».
L'édition provisoire de la 10 (`ListItemsDraft.kt`) est supprimée.

**Choix principal : la logique d'Android est portée, pas partagée.** Le `ListManager` d'Android est lié aux vues
(`RecyclerView`, adaptateurs, `SortedList`, `ChangeHistory` avec `Log`) : le faire passer dans `:shared` voulait dire réécrire
l'éditeur des listes d'Android (risque sur ses tests Robolectric et Roborazzi, hors périmètre « toute modification du
comportement des listes sur Android »). Il est donc **porté fonction par fonction** dans `:desktop` (mêmes positions, mêmes
`order`, même section cochée triée, mêmes règles fines des derniers commits), sans les vues, et **ses tests sont portés
presque mot pour mot** : les scénarios d'Android tournent sur le portage. Un changement de comportement des listes se fait
donc des deux côtés (noté dans `CLAUDE.md` et `AGENTS.md`).

| Fichier (`desktop/src/main/kotlin/com/klaver/notes/desktop/editor/`) | Contenu |
| --- | --- |
| `list/ListItem.kt` | `ListItem` (celui d'Android, mutable, `order`, `children`, `id` local), `ListItemSort` (les trois valeurs du réglage d'Android, défaut `AUTO_SORT_BY_CHECKED`), `SortedItems` (la section cochée triée comme la `SortedList` d'Android : par `order`, ou dernière cochée d'abord), aides de `ListItemCollectionExtensions` / `ListItemExtensions` (`init`, `splitByChecked`, `refreshParent`, `sortCheckedChildrenLast`, `closingCheckedSubtasks`, `isValidStructure`…) |
| `list/ListManager.kt` | Portage de `ListManager` : `add`, `addTask`, `addAfterSubtasks`, `delete`, `move` + `finishMove`, `changeText`, `changeChecked`, `changeCheckedForAll`, `changeIsChild`, `deleteCheckedItems`, `getState` / `setState` (les replis gardés), lots (collage) ; `ListFocus` remplace la `RecyclerView` (élément qui a le focus, donner le focus) ; chaque changement est dit à `onChange(kind, avant, après)` (l'historique) |
| `list/ListText.kt` | `openList` (les éléments de `Note.items` comme Android les enregistre puis les ouvre : `storedLayout`, `init`, `splitByChecked`), `toNoteItems` (retour à l'ordre de la liste, comme `toNote()`), syntaxe de liste d'Android (`findListSyntaxRegex`, `extractListItems`), `listItemsOfText` (« Convertir en liste ») |
| `list/ListEditorState.kt` | Ce que l'écran montre (`ListRow` : ce que `ListItemAdapterBase` / `ListItemVH` calculent, replis, en-tête des sous-tâches cochées, « Sous-tâche », glissable, indentable), progression, champs de texte et focus des éléments, actions de l'écran (Entrée, Retour arrière, Tab, Alt+↑↓, Ctrl+Entrée, ↑↓, glisser-déposer `drop`, repli, section cochée), collage de lignes (`checkListPasted`), recherche (`matches`, `reveal`) |
| `list/ListEditor.kt` | L'écran : `ListEditor` (éléments, « Ajouter un élément », section cochée), `ItemRow` / `ItemLine` (poignée, chevron, case, texte, pastille, supprimer ; ligne d'indentation), en-tête des sous-tâches cochées, `ListProgress` / `CompactProgress`, `ListDrag` (glisser-déposer, portage de `ListItemDragCallback`), `ListDimens` (dimensions de `recycler_list_item` / `activity_edit`) |
| `EditHistory.kt` | `EditStep` (étape d'annulation : `FieldChange` du titre ou du texte, ou `ListStep` des éléments), `ListStep` (listes avant / après ; frappe dans un élément regroupée par mot comme les champs), `EditorField.ITEMS` |
| `NoteEditorState.kt` | `list` (`ListEditorState` d'une liste), `listSorting`, éléments de la note tenus à jour, annuler / rétablir des éléments, fusion d'une liste changée en base (`load`), `convert()`, recherche dans une liste (`listMatches`, `searchCount`) ; une liste vide reçoit un élément avec le focus (Android) |
| `NoteEditor.kt` | La liste à la place du texte, progression sous le titre et dans le titre compact, Entrée du titre vers le premier élément, menu ⋮ (Rechercher pour les listes, « Convertir… », « Cocher tous les éléments », sans section cochée aussi « Décocher tous les éléments » et « Supprimer les éléments cochés… »), question avant de supprimer les éléments cochés, nombre d'occurrences de la recherche |
| `main/MainModel.kt` | `Note.isEmpty()` : une liste dont tous les éléments sont vides est vide (`NoteModel.isEmpty` d'Android) |

Tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/editor/`) :

| Classe | Ce qui est vérifié |
| --- | --- |
| `list/ListManagerAddDeleteTest`, `…CheckedTest`, `…IsChildTest`, `…MoveTest`, `…FoldTest`, `…WithChangeHistoryTest`, `ClosingCheckedSubtasksTest` (125) | **Les tests d'Android portés** (mêmes noms, mêmes listes A à F, mêmes attentes) ; seul celui des rappels de l'adaptateur (`drop sorted back… is still told when the list shows it`) n'a pas d'objet sans vues. Base : `ListManagerTestBase` (historique et glisser de test, comme `ChangeHistory` et `simulateDrag`) |
| `list/ListManagerConsistencyTest` (4) | Porté d'Android (structure valide après 3 × 100 suites aléatoires de 30 pas), plus, à chaque pas, la liste enregistrée puis rouverte identique et le pas annulé puis refait |
| `list/ListEditorStateTest` (12) | Lignes comme Android (en-tête des sous-tâches cochées, « Sous-tâche », replis, glissable, indentable, progression), aller-retour `Note.items` dans les trois réglages, Entrée (après les sous-tâches d'une tâche repliée), Retour arrière, Tab / Maj+Tab, Alt+↑↓, lâcher indenté, collage de lignes (une étape), Ctrl+Entrée, ↑↓, repli hors historique, section cochée et ses actions |
| `NoteEditorListTest` (10, base réelle) | Liste ouverte non réécrite, liste neuve créée quand un élément a du texte, liste vidée supprimée, ordre et dates enregistrés (cocher, décocher), repli gardé sans dater, annuler / rétablir (mot par mot), liste changée en base pendant l'édition fusionnée, conversion note ↔ liste, recherche et dépliage, sans tri automatique |
| `list/ListEditorScreenTest` (11, souris et clavier) | Cocher → section cochée → décocher, Entrée / Tab / Retour arrière et focus, **glisser une tâche avec ses sous-tâches**, glisser à droite (sous-tâche), glisser une sous-tâche à gauche (tâche) et vers le bas (reste dans sa tâche), replis, supprimer les cochés (question) + annuler / rétablir, Alt+↑ + Ctrl+Z / Ctrl+Y, « Convertir en note simple », liste neuve (focus dans le premier élément) |
| `list/ListEditorScreenshotTest` (10 images `List_*`) | Liste (clair), note colorée (sombre), sous-tâches cochées et section dépliées (clair, sombre), tâche repliée, élément en cours d'écriture, **glisser d'une tâche** (sous-tâches repliées, pastilles, éléments écartés), **glisser vers la droite** (sombre), recherche, fenêtre étroite |

`Editor_list_dark.png` (la liste du jeu d'essai) est réenregistrée : elle montrait l'édition provisoire.

### Comme Android

- **Ouverture** : `Note.items` (ordre de la liste, 04) est mis comme Android l'enregistre avec son réglage (`storedLayout`),
  puis ouvert comme `EditListActivity` (`init` : identités, `order` valides, tâches et sous-tâches, tâche cochée avec une
  sous-tâche non cochée décochée ; `splitByChecked`). L'enregistrement fait l'inverse (`toNoteItems` = `toNote()`) : une liste
  ouverte puis fermée sans changement n'est pas réécrite (testé, et à chaque pas de la cohérence aléatoire).
- **Règles** : toutes celles du `ListManager` (sous-tâche ajoutée avant les sous-tâches cochées, tâche cochée qui reçoit une
  sous-tâche non cochée décochée, tâche dont toutes les sous-tâches sont cochées laissée non cochée, sous-tâche cochée sortie de
  sa tâche → tâche cochée dans la section, désindenter laisse les sous-tâches cochées à leur tâche, « Ajouter un élément »
  toujours une tâche, Entrée sur une tâche repliée → tâche après ses sous-tâches, repli défait quand une sous-tâche y est
  ajoutée ou indentée, « Tout décocher » ne décoche que les tâches…).
- **Glisser-déposer** (`ListDrag`, portage de `ListItemDragCallback`) : la liste ne bouge pas pendant le glisser, les autres
  éléments s'écartent ; lâché, l'élément est déplacé une fois (`move` + `finishMove`). Une tâche avec sous-tâches replie toutes
  les sous-tâches pendant le glisser (pastille « N sous-tâches » sur chaque tâche) et reste une tâche ; une sous-tâche reste
  parmi les sous-tâches non cochées de sa tâche, sauf déplacée d'abord vers la gauche (elle passe alors par-dessus les tâches
  entières) ; décalée de plus d'une demi-indentation, l'élément sera indenté ou désindenté. « Ajouter un élément » et
  « Sous-tâche » s'effacent pendant le glisser. La note défile quand l'élément approche du haut ou du bas de la vue.
- **Annuler** : chaque changement des éléments est une étape (listes avant / après, comme les `ListBatchChange`), replis
  exclus (un repli n'est pas annulé et garde la date, `datedForSave`). Un collage de lignes est une étape.
- **Section cochée** : repliée par défaut, son état gardé par note tant que l'app tourne ; « Tout décocher », « Supprimer… »
  (question « Supprimer N éléments cochés ? »). Sans tri automatique, ces deux actions sont dans le menu ⋮.
- **Éléments cochés** : barrés, atténués, non modifiables (Android : non focalisables), bouton supprimer toujours visible ;
  cases à la couleur d'accent sur une note sans couleur, à l'encre de la note sinon (comme « Ajouter un élément », la
  progression).
- **Recherche** : dans les éléments (non cochés puis section cochée) ; l'occurrence montrée déplie sa tâche (gardé avec la
  note, comme Android), ses sous-tâches cochées, la section cochée.
- **Collage** de plusieurs lignes dans un élément : des éléments (syntaxe de liste ôtée, indentation → sous-tâche, `[x]` →
  coché), le texte avant et après le collage gardé (`checkListPasted`).
- **Convertir** : liste → note (les éléments, une ligne chacun, dans l'ordre affiché), note → liste (lignes, syntaxe ôtée) ;
  l'historique repart de zéro (Android rouvre l'éditeur).

### Clavier et souris (propre au PC)

Dans un élément : **Entrée** (élément après), **Retour arrière** dans un élément vide (supprimé, focus au-dessus ; le premier
reste), **Tab** / **Maj+Tab** (indenter / désindenter : le glissement latéral d'Android), **Alt+↑** / **Alt+↓** (déplacer :
une sous-tâche parmi celles de sa tâche, une tâche avec ses sous-tâches par-dessus la tâche voisine avec les siennes),
**Ctrl+Entrée** (cocher ; le focus va à l'élément qui prend sa place), **↑** sur la première ligne / **↓** sur la dernière
(élément précédent / suivant qui peut s'écrire). Ctrl+Z / Ctrl+Maj+Z / Ctrl+Y, Ctrl+F, Ctrl+S, Échap comme la 10. Entrée dans
le titre va au premier élément. La poignée et le bouton supprimer apparaissent au survol (et sur l'élément en cours
d'écriture) ; le glisser part de la poignée (zone jusqu'à 12dp après elle, comme Android), le pointeur y devient une main.

### Problèmes rencontrés

- **Les tests d'images attendaient sans fin pendant un glisser** : la boucle de défilement automatique demandait une image à
  chaque trame tant qu'un élément était tenu, `waitForIdle` ne rendait jamais la main. Corrigé : la boucle ne tourne que quand
  l'élément est près d'un bord (`ListDrag.nearEdge`).
- Les nœuds hors de la fenêtre ne reçoivent pas de clic dans les tests : `performScrollTo()` avant (section cochée).
- `ListItem.equals` d'Android compare le contenu : la section cochée trie par identité d'objet (`IdentityHashMap`), comme le
  fait `removeWithChildren`.

### Pour la suite

- **12 (pièces jointes)** : le bouton « + » de la barre du bas sert aussi aux listes (Android) ; `ListEditor` est placé dans
  la colonne de `NoteEditor` comme `BodyField`, les pièces jointes viendront dessous.
- **14 (réglages)** : « Tri des éléments des listes » = `ListItemSort` → `NoteEditorState(listSorting = …)` (aujourd'hui la
  valeur par défaut d'Android, `ListItemSort.DEFAULT`) ; la taille du texte de l'éditeur vaut aussi pour les éléments
  (`ArdoiseTheme.textStyles.body` dans `ItemLine`).
- **18 (bout en bout)** : scénarios à ajouter : liste modifiée sur le PC (cocher, sous-tâche, glisser) puis ouverte sur le
  téléphone dans les deux réglages de tri, et l'inverse ; les éléments n'ont pas d'identité (04), un élément glissé sur un
  appareil et réécrit sur l'autre est reconnu par son texte.
- Le portage suit le `ListManager` d'Android au commit `cf50fc90` : une correction future d'un côté se reporte de l'autre, avec
  le test porté.

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- Passage complet : `./gradlew ktfmtCheck :desktop:check :desktop:verifyRoborazziJvm assembleDebug testDebugUnitTest
  verifyRoborazziDebug --continue` → **BUILD SUCCESSFUL** : `:desktop` **442 tests, 0 échec** (270 avant : +172 = 125 tests
  d'Android portés, 4 de cohérence, 12 `ListEditorStateTest`, 10 `NoteEditorListTest`, 11 `ListEditorScreenTest`, 10 images),
  images du PC vérifiées (`List_*` nouvelles, `Editor_list_dark` réenregistrée), `checkArdoiseSources` vert, `ktfmtCheck` vert
  sur les trois modules. Android : `assembleDebug`, `testDebugUnitTest` (753 tests, 0 échec) et `verifyRoborazziDebug` **à jour**
  (aucune entrée d'Android ni de `:shared` n'a changé depuis leur dernier passage vert : le code Android et `:shared` ne sont pas
  touchés par cette sous-étape).
- `ktfmt` n'est pas stable sur deux fonctions à corps d'expression (`findInsertIdx`, `findParentsByChecked`) : écrites avec un
  bloc pour que `ktfmtFormat` et `ktfmtCheck` s'accordent.
- **Fenêtre réellement lancée** (`desktop/build/launcher/notes-desktop --no-sync --data-dir <dossier d'essai> --sample-data`, puis
  `--open-note 5a3b1e00000000000000000000000002 --theme light|dark --capture …`, clé dans un fichier, fenêtre refermée par l'app,
  journal sans erreur) : « Courses de la semaine » en clair et en sombre (sous-tâches et leur trait, sous-tâche cochée barrée avec
  sa croix, « Épicerie » repliée avec sa pastille, progression « 2 of 10 » ; langue de la session : anglais). Fichiers :
  `desktop/build/captures/window-list-light.png`, `window-list-dark.png`. Le glisser (impossible à faire dans une capture de la
  vraie fenêtre) et les sous-tâches cochées repliées sont dans les images des tests : `desktop/src/screenshots/List_dragging_light.png`,
  `List_dragging_indented_dark.png`, `List_light.png`, `List_unfolded_light.png`, `List_task_folded_light.png`.
- Images regardées une à une et comparées à celles d'Android (`redesign_light/11_editor_list*.png`,
  `EditListCheckedSubtasksTest/00_folded`, `01_unfolded`, `02_task_folded`, `redesign_dark/11_editor_list.png`).
- Aucun téléphone ni adb utilisé, port 47231 jamais ouvert (`--no-sync` à chaque lancement), aucun outil installé, Commons non
  modifié, worktree de la 07b et `Notes-essai` non touchés.

### Statut

`done`, commit « feat: éditeur de listes de l'app desktop (sous-tâches, cochées en bas, replis, glisser-déposer, clavier, annuler) », non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications à faire par l'utilisateur au moment de la revue** (fenêtre de l'app avec le jeu d'essai, dossier de données
d'essai, sans synchro) :

0. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-11 --sample-data --no-sync"`
   (à la fin : fermer la fenêtre, puis `rm -r /tmp/notes-revue-11`).
1. Onglet « Listes », ouvrir « Courses de la semaine » → sous le titre, une barre de progression « 2 sur 10 » ; les tâches avec
   leurs sous-tâches décalées (trait vertical), « Épicerie » repliée avec une pastille « 2 sous-tâches », « Carottes » cochée et
   barrée, « + Sous-tâche » sous « Poireaux », « + Ajouter un élément », puis « 1 élément coché » replié → comme sur le téléphone.
2. Survoler un élément → la poignée (six points) à gauche et la croix à droite apparaissent ; cliquer dans « Pain complet » →
   le curseur s'y place, la poignée et la croix restent.
3. Cocher « Pommes » → elle passe en bas de « Fruits et légumes », sous « 2 sous-tâches cochées » replié, avec « + Sous-tâche »
   au-dessus ; cliquer « 2 sous-tâches cochées » → elles se déplient (la dernière cochée d'abord) ; la progression passe à 3.
4. Cocher « Café en grains » → il disparaît de la liste ; « 2 éléments cochés » en bas ; cliquer dessus → la section se déplie
   avec « Tout décocher » et « Supprimer… » ; décocher « Café en grains » dans la section → il revient à sa place.
5. Dans « Pain complet », placer le curseur à la fin, Entrée → un élément vide sous lui, avec le curseur ; taper « Beurre »,
   Tab → il devient sous-tâche de « Pain complet » ; Maj+Tab → de nouveau une tâche ; Entrée puis Retour arrière dans l'élément
   vide → il disparaît, le curseur revient à la fin de « Beurre ».
6. Ctrl+Z plusieurs fois → les changements des éléments s'annulent un par un (un mot tapé à la fois) ; Ctrl+Maj+Z les refait ;
   les flèches du bas suivent.
7. Glisser « Fruits et légumes » par sa poignée vers le bas → ses sous-tâches et celles d'« Épicerie » se replient pendant le
   glisser (pastilles « N sous-tâches »), les autres éléments s'écartent ; lâcher sous « Café en grains » → la tâche s'y
   place avec ses sous-tâches, dépliées.
8. Glisser « Pain complet » un peu vers le bas et vers la droite → il se décale (indentation) ; lâcher → il devient
   sous-tâche de la tâche au-dessus. Glisser une sous-tâche vers le bas → elle reste parmi les sous-tâches de sa tâche ;
   la glisser d'abord vers la gauche → elle sort de sa tâche (une tâche).
9. Cliquer dans une tâche, Alt+↓ et Alt+↑ → la tâche (avec ses sous-tâches) passe sous / au-dessus de la tâche voisine ;
   dans une sous-tâche → elle se déplace parmi les sous-tâches de sa tâche seulement.
10. Cliquer le chevron à gauche de « Fruits et légumes » → ses sous-tâches se replient (pastille) ; fermer la note (←) et la
    rouvrir → toujours repliée ; la carte de l'écran principal n'a pas changé de date (menu ⋮ de l'éditeur : « Modifié … »).
11. Ctrl+Entrée dans un élément → il se coche ; ↑ / ↓ au début ou à la fin d'un élément → l'élément au-dessus / au-dessous.
12. Copier dans un autre programme trois lignes « - lait », « - [x] pain », « - sel » et les coller dans un élément vide → trois
    éléments (« pain » coché) ; Ctrl+Z → le collage disparaît d'un coup.
13. Menu ⋮ → « Rechercher » (ou Ctrl+F) → taper « o » → les occurrences sont surlignées, « 1/N », Entrée passe à la suivante ;
    une occurrence dans « Épicerie » repliée ou dans la section cochée la déplie.
14. Menu ⋮ → « Cocher tous les éléments » → tout passe dans la section cochée ; « Supprimer… » de la section → question →
    « Supprimer » → les éléments cochés disparaissent ; Ctrl+Z → ils reviennent.
15. Menu ⋮ → « Convertir en note simple » → la liste devient un texte (une ligne par élément) ; menu ⋮ → « Convertir en
    liste » → de nouveau une liste.
16. Sur l'onglet « Listes », Ctrl+N → une liste neuve, le curseur dans son premier élément ; Échap sans rien écrire →
    aucune liste créée ; avec du texte → la carte apparaît.
17. Relancer avec `--theme dark`, ouvrir une liste colorée → cases, « Ajouter un élément », progression lisibles sur la couleur.
18. Plus tard, avec le téléphone appairé (facultatif) : modifier une liste sur le PC (cocher, sous-tâche, glisser) puis
    l'ouvrir sur le téléphone → même ordre, mêmes sous-tâches, mêmes coches ; et l'inverse.
19. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **Logique des listes portée d'Android, pas partagée** (`:shared`) : un portage fonction par fonction du `ListManager`,
   testé par les tests d'Android portés (125) et une cohérence aléatoire. Le partager voulait dire réécrire l'éditeur des
   listes d'Android (hors périmètre). Conséquence : une correction des listes se fait des deux côtés. Où :
   `desktop/…/editor/list/ListManager.kt`.
2. **Réglage « Tri des éléments des listes »** : les trois valeurs d'Android sont gérées, le PC prend celle par défaut
   d'Android (« éléments cochés à la fin ») tant que la 14 n'a pas ajouté le réglage. Où : `ListItemSort.DEFAULT`,
   `NoteEditorState(listSorting = …)`.
3. **Poignée et croix au survol de la souris** (Android : seulement sur l'élément en cours d'écriture, la croix aussi sur les
   éléments cochés). Où : `ItemLine` (`hovered`).
4. **Clavier propre au PC** : Tab / Maj+Tab (indenter, le glissement latéral d'Android), Alt+↑ / Alt+↓ (déplacer : une tâche
   passe par-dessus la tâche voisine entière et reste une tâche ; une sous-tâche reste dans sa tâche ; pour la sortir :
   Maj+Tab), Ctrl+Entrée (cocher), ↑ / ↓ entre les éléments. Où : `onItemKey`, `ListEditorState.moveWithKeyboard`.

Mineurs :

5. **Annuler mot par mot** dans le texte d'un élément (Android : caractère par caractère), comme le titre et le texte de la 10.
   Où : `ListStep.followedBy`.
6. **Pas d'animation de l'élément lâché** (Android : il glisse jusqu'à sa place, une tâche avec sous-tâches est brièvement
   surlignée) : il prend sa place aussitôt. Les autres éléments s'écartent pendant le glisser comme sur Android.
7. **Défilement automatique** quand l'élément glissé approche du haut ou du bas de la vue (48dp). Où : `ListDimens.scrollEdge`.
8. **« Convertir en liste / en note simple »** ajouté au menu ⋮ (prévu par la 10) : le PC convertit sur place (Android
   enregistre et rouvre l'éditeur) ; l'historique repart de zéro.
9. **Recherche dans une liste** (prévue par la 10) : déplier une tâche pour montrer une occurrence est gardé avec la note,
   comme Android.
10. **`Note.isEmpty`** : une liste dont tous les éléments sont vides est vide (Android) : une liste neuve n'est créée qu'une fois
    un élément écrit, une liste vidée puis fermée est supprimée. Où : `main/MainModel.kt`.
11. **Captures de la vraie fenêtre** faites sur la liste du jeu d'essai (« Courses de la semaine » : sous-tâches, sous-tâche
    cochée, tâche repliée, tâche cochée) : avec `--no-sync`, le canal de commandes n'existe pas, une liste créée exprès
    (`--control note create`) n'était pas possible. La liste à sous-tâches cochées en bas, la section dépliée et le glisser
    sont dans les images `List_*` des tests. Le jeu d'essai n'est pas modifié (« Carottes » cochée reste entre deux sous-tâches,
    comme une liste d'une ancienne version : Android la laisse ainsi jusqu'au prochain changement).
