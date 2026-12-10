# 02b Tests Roborazzi Android rouges

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-11 (choix de l'utilisateur).
> Modèle : `opus` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Cinq tests Roborazzi Android étaient déjà rouges avant la 01 (reproduits sur `ea36f9b6`) : `ScreenshotTests.hiddenNotes`,
`ScreenshotTests.redesignEditorLight`, `ScreenshotTests.redesignEditorDark` et deux tests de `EditListCheckedSubtasksTest`. Comprendre
chaque écart et remettre `testDebugUnitTest` et `verifyRoborazziDebug` au vert, pour que les sous-étapes suivantes disposent d'un garde-fou
fiable.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Règles communes à tous les sous-agents », « Environnement de test »
3. Ce fichier, puis les « Notes du sous-agent » de [01](01-restructuration-depot.md) et [02](02-squelettes-shared-desktop.md)
4. `.agents/skills/write-ui-tests/SKILL.md` (conventions des tests d'interface)

## Contexte utile

- Le module Android est `:android` (dossier `android/`). Compiler avec `export JAVA_HOME=~/android-studio/jbr`.
- Les tâches sans préfixe s'appliquent à tous les modules ; préférer `:android:testDebugUnitTest`, `:android:verifyRoborazziDebug`,
  `:android:recordRoborazziDebug` (on peut filtrer un test avec `--tests`).
- Rapport de comparaison : `android/build/outputs/screenshots_comparison/`. Lire les images de comparaison est permis (rendus de tests,
  pas de données personnelles).
- Les derniers commits touchent justement les listes et sous-tâches (`af88870c` texte d'un élément de liste décalé de 2dp, `ab419bc4`
  sous-tâches et tâches cochées) et la refonte de l'éditeur : un écart peut venir d'un changement voulu dont les références n'ont pas été
  réenregistrées, ou d'une vraie régression.

## Tâches

1. Lancer les 5 tests, lire les images de comparaison et l'historique git du code et des références concernés (`git log` sur les fichiers
   de test, les images de référence, les layouts et le code d'affichage touchés).
2. Pour chaque test, classer l'écart : **changement voulu** (un commit récent explique l'écart, le rendu actuel correspond à l'intention du
   commit) → réenregistrer seulement cette référence ; **régression** → corriger le code de l'app, au plus simple ; **test instable ou
   cassé** (dépendance à l'heure, à l'ordre, au moteur de rendu) → corriger le test. Ne jamais réenregistrer pour masquer un bug.
3. Si un écart reste ambigu (impossible de savoir si le nouveau rendu est voulu), ne pas trancher : le décrire dans « Questions pour
   l'utilisateur » avec le chemin des images (référence, actuelle, comparaison), traiter les autres, et le dire dans le rapport.
4. Noter dans « Notes du sous-agent », pour chaque test : cause, décision, commit qui l'explique.

## Hors périmètre

Toute autre amélioration de l'app ou des tests ; `:shared` et `:desktop` ; le téléphone (inutile ici).

## Conditions de succès

- `./gradlew :android:testDebugUnitTest :android:verifyRoborazziDebug ktfmtCheck` verts (sauf écart laissé en question).
- Aucune référence réenregistrée en dehors des tests concernés (`git status` ne montre que leurs images).
- Chaque décision justifiée dans les notes.

## Actions de l'utilisateur

Aucune, sauf écart ambigu (voir tâche 3).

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

- **Méthode** : `:android:verifyRoborazziDebug --tests '*ScreenshotTests' --tests '*EditListCheckedSubtasksTest'` (5 échecs sur 13,
  comme en 01), lecture des images de comparaison, mesures au pixel (Python/PIL) entre référence et rendu, `git log` des références,
  des tests et des layouts. Attention : `redesignEditorLight` et `redesignEditorDark` écrivent le même fichier
  `12_editor_more_options_compare.png` (le second écrase le premier) ; et un test s'arrête à sa première capture différente, donc les
  captures suivantes du même test n'étaient pas vérifiées.
- **`ScreenshotTests.hiddenNotes` : test cassé (dépendance à l'ordre des tests), test corrigé.** Le rendu montre les notes masquées en
  grille au lieu de la liste de la référence. Le test passe seul : `redesignHome()` enregistre `notesView = GRID` et les préférences
  ne sont pas remises à zéro entre les tests de la classe ; dans l'ordre JUnit, `redesignHomeDark` passe avant `hiddenNotes`. La
  référence (commit `ce7d1c6b`, qui a ajouté le test) avait donc été enregistrée en lançant ce test seul. Correction : `hiddenNotes`
  enregistre lui-même `NotesView.LIST` (vue par défaut), avec un commentaire. Aucune référence changée.
- **`ScreenshotTests.redesignEditorLight` / `redesignEditorDark` : changements voulus, références réenregistrées.** Les références de
  l'éditeur datent de `9e7a2352` (2026-11-03) ; les commits suivants ont changé l'éditeur sans les réenregistrer :
  - `12_editor_more_options` (l'image qui échouait) : entrée « Hide » ajoutée à « Plus d'options » par `ce7d1c6b` (notes masquées,
    `MoreNoteBottomSheet.actionGroups`).
  - `10_editor_note`, `13_editor_colors`, `14_editor_format_panel`, `16_editor_format_panel_compact` (sous le seuil de 5 %, donc
    vertes, mais périmées) : trait au-dessus de la barre du bas toujours visible (`e7273a31`) et plus d'espace sous les libellés
    (`9965ddc2` « plus de marge entre les labels et le premier élément », puis `0240e174` : `paddingBottom` 40 dp pour le bouton
    « Retirer » d'un libellé, commenté dans `activity_edit.xml`).
  - `11_editor_list`, `11_editor_list_focused`, `11_editor_list_dragging` (jamais vérifiées : après la capture en échec) : mêmes
    changements, plus le chevron de repli des tâches et le décalage des cases de 16 dp (`31f9d87a`), « + Subtask » sous une tâche
    (`7351f57a`), cases plus près de la poignée (`9965ddc2`), texte d'un élément descendu de 2 dp (`af88870c`).
  Toutes les images de ces deux tests ont été réenregistrées (thèmes clair et sombre) et regardées une à une.
- **`EditListCheckedSubtasksTest` (deux tests) : changement voulu, références réenregistrées.** `00_folded`, `01_unfolded`,
  `02_task_folded` : seul le texte des éléments descend de 6 px (2 dp à 2,75), les cases ne bougent pas (écart d'un pixel
  d'anticrénelage), « + Subtask » et l'en-tête des cochées ne bougent pas : c'est exactement `af88870c` (« le texte d'un élément de
  liste descend de 2 dp pour s'aligner sur sa case » : `paddingTop` 8 → 10 dp et `translationY -2dp` sur la case alignée sur la ligne
  de base), commité après l'enregistrement des références (`31f9d87a`, 2026-11-10). `ab419bc4` ne touche que le glisser (invisible ici).
- **Aucune régression trouvée** ; aucun code de l'app modifié.
- **Fichiers changés** : `ScreenshotTests.kt` (3 lignes) ; références `ScreenshotTests/redesign_{light,dark}/{10,11×3,12,13,14,16}_*.png`
  et `EditListCheckedSubtasksTest/{00,01,02}_*.png`. Aucune autre référence touchée.
- **Vérifications** (JBR) : `./gradlew ktfmtFormat`, puis `./gradlew :android:testDebugUnitTest :android:verifyRoborazziDebug ktfmtCheck
  --continue` : **BUILD SUCCESSFUL** (10 min 56 s), 668 tests, 0 échec, `ktfmtCheck` vert sur les trois modules. La sortie contient 5 lignes
  `java.lang.instrument ASSERTION FAILED ... JPLISAgent.c` (agent d'instrumentation des tests, sans effet sur les résultats). Aucun
  téléphone utilisé, aucun outil installé.
- **Statut** : `done`, commit « test: tests Roborazzi Android au vert (ordre des tests, références de l'éditeur et des sous-tâches) »
  (celui qui contient ce fichier), non poussé.
- **Pour la suite** : d'autres tests de `ScreenshotTests` dépendent sans doute du même partage de préférences (par exemple la référence
  `filterChips/00_overview.png` est en grille, vue laissée par `redesignHomeDark`) ; ils passent dans l'ordre de la classe complète,
  mais pourraient échouer lancés seuls avec `--tests`. Non corrigé (hors périmètre : ils ne sont pas rouges).

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

- `hiddenNotes` corrigé en fixant la vue liste dans le test, plutôt qu'en remettant les préférences à zéro entre tous les tests de
  la classe (ce qui aurait changé le rendu d'autres tests, dont les références ont été enregistrées avec la grille laissée par
  `redesignHome`).
- Les images de `redesignEditor*` qui passaient encore sous le seuil (10, 13, 14, 16) ont aussi été réenregistrées, pour que les
  références reflètent l'éditeur actuel (changements voulus, listés ci-dessus).
- Observation sur `11_editor_list_dragging` : pendant un glisser, la tâche soulevée « Fromage » affiche le badge « 1 subtask » (sous-
  tâches repliées pour le glisser, `4f234bc6`) mais son chevron reste vers le bas (« déplié », `31f9d87a`), car le repli du glisser ne
  tourne pas le chevron. C'est le comportement actuel de l'app (le test appelle les mêmes méthodes que `ListItemDragCallback`) ; à
  confirmer si le chevron devrait passer à « replié » pendant un glisser.
